package retrivr.retrivrspring.application.service.admin.membership.pay.schedule;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.res.PaymentScheduleCancellationPreparation;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.res.PaymentSchedulePreparation;
import retrivr.retrivrspring.infrastructure.payment.portone.PortOneClient;
import retrivr.retrivrspring.infrastructure.payment.portone.PortOneException;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneCancelScheduledPaymentRequest;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneCancelScheduledPaymentResponse;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOnePaymentAmountRequest;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOnePaymentResponse;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneScheduleBillingPaymentRequest;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneScheduleBillingPaymentResponse;

@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class PaymentScheduleService {

  private static final String CURRENCY_KRW = "KRW";

  private final PaymentScheduleTransactionService transactionService;
  private final PortOneClient portOneClient;

  public void request(String subscriptionId) {
    requestPreparedSchedule(transactionService.prepareRequest(subscriptionId));
  }

  public void requestSafely(String subscriptionId) {
    try {
      request(subscriptionId);
    } catch (RuntimeException exception) {
      log.error("다음 결제 예약 요청 실패. subscriptionId={}", subscriptionId, exception);
    }
  }

  // 예약 생성/취소의 외부 API 호출을 담당한다. DB 변경은 transactionService가 커밋한다.
  public boolean cancel(PaymentScheduleCancellationPreparation preparation) {
    if (!preparation.cancellationRequired()) {
      return true;
    }
    if (preparation.scheduleId() == null || preparation.scheduleId().isBlank()) {
      transactionService.markCancellationUnknown(
          preparation.paymentId(), "취소할 PortOne scheduleId가 없습니다."
      );
      return false;
    }

    try {
      PortOneCancelScheduledPaymentResponse response = portOneClient.cancelScheduledPayment(
          PortOneCancelScheduledPaymentRequest.byScheduleId(preparation.scheduleId())
      );
      if (response == null
          || response.revokedScheduleIds() == null
          || !response.revokedScheduleIds().contains(preparation.scheduleId())) {
        transactionService.markCancellationUnknown(
            preparation.paymentId(), "PortOne 예약 취소 응답에서 요청한 scheduleId를 확인할 수 없습니다."
        );
        return false;
      }

      LocalDateTime canceledAt = response.revokedAt() != null
          ? response.revokedAt().toLocalDateTime()
          : LocalDateTime.now();
      return transactionService.completeCancellation(preparation.paymentId(), canceledAt);
    } catch (PortOneException exception) {
      return reconcileProcessedPayment(preparation, exception);
    }
  }

  // 일반 요청과 복구 전용 서비스가 공유한다. 준비 트랜잭션이 커밋된 뒤 호출한다.
  public void requestPreparedSchedule(PaymentSchedulePreparation preparation) {
    if (preparation.alreadyScheduled()) {
      return;
    }

    try {
      // 실제 PortOne 결제 예약 요청
      PortOneScheduleBillingPaymentResponse response = portOneClient.scheduleBillingPayment(
          createScheduleRequest(preparation),
          preparation.provider()
      );

      if (response == null || response.schedule() == null || response.schedule().id() == null) {
        transactionService.markRequestUnknown(
            preparation.paymentId(),
            "PortOne 결제 예약 응답이 비어 있습니다."
        );
        return;
      }

      transactionService.completeRequest(
          preparation.paymentId(),
          response.schedule().id(),
          preparation.billingAt()
      );

    } catch (PortOneException exception) {
      transactionService.markRequestUnknown(preparation.paymentId(), exception.getMessage());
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

  // 취소 요청 오류만으로 취소 실패를 확정하지 않고, 실제 결제 상태를 조회해 보상 여부를 결정한다.
  private boolean reconcileProcessedPayment(
      PaymentScheduleCancellationPreparation preparation,
      PortOneException cancellationException
  ) {
    PortOnePaymentResponse payment;
    try {
      payment = portOneClient.getPayment(preparation.paymentId());
    } catch (PortOneException verificationException) {
      transactionService.markCancellationUnknown(
          preparation.paymentId(),
          cancellationException.getMessage() + " / 결제 조회: " + verificationException.getMessage()
      );
      return false;
    }

    if (payment == null
        || !payment.hasPaymentId(preparation.paymentId())
        || preparation.amount() == null
        || !payment.hasTotalAmount(preparation.amount())) {
      transactionService.markCancellationUnknown(
          preparation.paymentId(), "예약 취소 실패 후 조회한 결제 정보가 요청과 일치하지 않습니다."
      );
      return false;
    }

    if (payment.isPaid()) {
      transactionService.requireCancellationCompensation(
          preparation.paymentId(),
          payment.transactionId(),
          payment.paidAt() != null ? payment.paidAt().toLocalDateTime() : LocalDateTime.now()
      );
      return false;
    }

    if (payment.isFailed()) {
      transactionService.completeCancellationPaymentFailure(
          preparation.paymentId(),
          payment.failure() != null && payment.failure().pgCode() != null
              ? payment.failure().pgCode() : "PORTONE_SCHEDULED_PAYMENT_FAILED",
          payment.failure() != null && payment.failure().reason() != null
              ? payment.failure().reason() : "예약 취소 처리 중 결제가 실패했습니다.",
          payment.failedAt() != null ? payment.failedAt().toLocalDateTime() : LocalDateTime.now()
      );
      return false;
    }

    transactionService.markCancellationUnknown(
        preparation.paymentId(),
        "예약 취소 결과와 결제 결과가 아직 확정되지 않았습니다. status=" + payment.status()
    );
    return false;
  }
}
