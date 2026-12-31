package retrivr.retrivrspring.application.service.admin.membership.pay.schedule;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.application.service.admin.membership.pay.portone.BillingKeyPaymentVerifier;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.res.PaymentScheduleCancellationPreparation;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.res.PaymentScheduleCancellationResult;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.res.PaymentSchedulePreparation;
import retrivr.retrivrspring.infrastructure.payment.portone.PortOneClient;
import retrivr.retrivrspring.infrastructure.payment.portone.PortOneException;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneCancelScheduledPaymentRequest;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneCancelScheduledPaymentResponse;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOnePaymentAmountRequest;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOnePaymentResponse;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOnePaymentScheduleResponse;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneScheduleBillingPaymentRequest;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneScheduleBillingPaymentResponse;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class PaymentScheduleService {

  private static final String CURRENCY_KRW = "KRW";

  private final PaymentScheduleTransactionService transactionService;
  private final PortOneClient portOneClient;

  // Subscription 이 활성화되지 않은 상태일 경우 첫 예약을 위한 메소드
  @Transactional
  public PaymentSchedulePreparation prepareFirstBillingSchedule(String subscriptionId, LocalDateTime billingAt) {
    return transactionService.prepareFirstBillingSchedule(subscriptionId, billingAt);
  }

  // Subscription 이 ACTIVE 상태일 경우 재예약을 위한 메소드
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public PaymentSchedulePreparation prepareNextBillingSchedule(String subscriptionId) {
    return transactionService.prepareNextBillingSchedule(subscriptionId);
  }

  public void requestWithPreparedSchedule(PaymentSchedulePreparation preparation) {
    if (preparation.alreadyScheduled()) {
      return;
    }

    try {
      // 실제 PortOne 결제 예약 요청
      PortOneScheduleBillingPaymentResponse response = portOneClient.scheduleBillingPayment(
          createScheduleRequest(preparation),
          preparation.provider()
      );

      if (response == null || response.schedule() == null || response.schedule().id() == null
          || response.schedule().id().isBlank()) {
        transactionService.markRequestUnknown(
            preparation.paymentId(),
            "PortOne 결제 예약 응답이 비어 있습니다."
        );
        return;
      }

      transactionService.completeRequest(
          preparation.paymentId(),
          response.schedule().id()
      );

    } catch (PortOneException exception) {
      if (preparation.newlyCreated() && exception.isDefinitiveScheduleRejection()) {
        transactionService.failRequest(
            preparation.paymentId(), exception.getErrorType(), exception.getMessage()
        );
      } else {
        // 재시도 응답이 거절되어도 앞선 요청이 성공했을 가능성은 남아 있다.
        transactionService.markRequestUnknown(preparation.paymentId(), exception.getMessage());
      }
    }
  }

  private PortOneScheduleBillingPaymentRequest createScheduleRequest(
      PaymentSchedulePreparation preparation
  ) {
    OffsetDateTime timeToPay = preparation.billingAt()
        .atZone(ZoneId.systemDefault())
        .toOffsetDateTime();
    return new PortOneScheduleBillingPaymentRequest(
        preparation.paymentId(),
        null,
        preparation.billingKey(),
        null,
        "Retrivr " + preparation.plan().getKorean() + " 구독",
        preparation.customer(),
        null,
        PortOnePaymentAmountRequest.total(preparation.amount()),
        CURRENCY_KRW,
        null,
        null,
        1,
        timeToPay
    );
  }

  // 예약 생성/취소의 외부 API 호출을 담당한다. DB 변경은 transactionService가 커밋한다.
  public PaymentScheduleCancellationResult cancel(PaymentScheduleCancellationPreparation preparation) {
    if (!preparation.cancellationRequired()) {
      return PaymentScheduleCancellationResult.NOT_REQUIRED;
    }
    if (preparation.scheduleId() == null || preparation.scheduleId().isBlank()) {
      return transactionService.markCancellationUnknown(
          preparation.paymentId(), "취소할 PortOne scheduleId가 없습니다."
      );
    }

    try {
      PortOneCancelScheduledPaymentResponse response = portOneClient.cancelScheduledPayment(
          PortOneCancelScheduledPaymentRequest.byScheduleId(preparation.scheduleId())
      );
      if (response == null
          || response.revokedScheduleIds() == null
          || !response.revokedScheduleIds().contains(preparation.scheduleId())) {
        return reconcileCancellation(
            preparation, "PortOne 예약 취소 응답에서 요청한 scheduleId를 확인할 수 없습니다."
        );
      }

      LocalDateTime canceledAt = response.revokedAt() != null
          ? response.revokedAt().atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()
          : LocalDateTime.now();
      return transactionService.completeCancellation(preparation.paymentId(), canceledAt);
    } catch (PortOneException exception) {
      return reconcileCancellation(preparation, exception.getMessage());
    }
  }

  // 최초 요청과 재시도 모두 예약 단건 조회 결과로 이전 취소 성공 여부를 확인한다.
  private PaymentScheduleCancellationResult reconcileCancellation(
      PaymentScheduleCancellationPreparation preparation,
      String cancellationReason
  ) {
    PortOnePaymentScheduleResponse schedule;
    try {
      schedule = portOneClient.getPaymentSchedule(preparation.scheduleId());
    } catch (PortOneException exception) {
      return reconcileProcessedPayment(
          preparation, cancellationReason + " / 예약 조회: " + exception.getMessage()
      );
    }

    if (schedule == null || !preparation.scheduleId().equals(schedule.id())
        || !preparation.paymentId().equals(schedule.paymentId())) {
      return reconcileProcessedPayment(
          preparation, cancellationReason + " / 조회한 예약 정보가 요청과 일치하지 않습니다."
      );
    }

    if (schedule.isRevoked()) {
      LocalDateTime canceledAt = schedule.revokedAt() != null
          ? schedule.revokedAt().atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()
          : LocalDateTime.now();
      return transactionService.completeCancellation(preparation.paymentId(), canceledAt);
    }

    return reconcileProcessedPayment(
        preparation, cancellationReason + " / 예약 상태=" + schedule.status()
    );
  }

  // 취소 요청 오류만으로 취소 실패를 확정하지 않고, 실제 결제 상태를 조회해 보상 여부를 결정한다.
  private PaymentScheduleCancellationResult reconcileProcessedPayment(
      PaymentScheduleCancellationPreparation preparation,
      String cancellationReason
  ) {
    PortOnePaymentResponse payment;
    try {
      payment = portOneClient.getPayment(preparation.paymentId());
    } catch (PortOneException verificationException) {
      return transactionService.markCancellationUnknown(
          preparation.paymentId(),
          cancellationReason + " / 결제 조회: " + verificationException.getMessage()
      );
    }

    if (preparation.amount() == null || !BillingKeyPaymentVerifier.matchesSchedule(
        payment, preparation.paymentId(), preparation.amount(), preparation.provider(),
        preparation.billingKeyFingerprint(), preparation.scheduleId()
    )) {
      return transactionService.markCancellationUnknown(
          preparation.paymentId(), cancellationReason + " / 조회한 결제 정보가 요청과 일치하지 않습니다."
      );
    }

    if (payment.isPaid()) {
      if (!payment.hasConfirmedSuccessDetails()) {
        return transactionService.markCancellationUnknown(
            preparation.paymentId(), "PortOne 결제 성공 정보에 거래 ID 또는 결제 시각이 없습니다."
        );
      }
      return transactionService.completeCancellationPaidPayment(
          preparation.paymentId(),
          payment.transactionId(),
          payment.pgTxId(),
          payment.paidAtLocal()
      );
    }

    if (payment.isFailed()) {
      return transactionService.completeCancellationPaymentFailure(
          preparation.paymentId(),
          payment.failure() != null && payment.failure().pgCode() != null
              ? payment.failure().pgCode() : "PORTONE_SCHEDULED_PAYMENT_FAILED",
          payment.failure() != null && payment.failure().reason() != null
              ? payment.failure().reason() : "예약 취소 처리 중 결제가 실패했습니다.",
          payment.failedAtLocalOrElse(LocalDateTime.now())
      );
    }

    return transactionService.markCancellationUnknown(
        preparation.paymentId(),
        cancellationReason + " / 결제 상태=" + payment.status()
    );
  }
}
