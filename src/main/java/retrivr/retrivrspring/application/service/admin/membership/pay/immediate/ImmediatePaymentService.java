package retrivr.retrivrspring.application.service.admin.membership.pay.immediate;

import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.application.service.admin.membership.pay.immediate.res.ImmediatePaymentPreparation;
import retrivr.retrivrspring.application.service.admin.membership.pay.portone.BillingKeyPaymentVerifier;
import retrivr.retrivrspring.application.service.admin.membership.pay.portone.BillingKeyFingerprint;
import retrivr.retrivrspring.domain.entity.membership.Payment;
import retrivr.retrivrspring.domain.entity.membership.enumerate.PaymentProvider;
import retrivr.retrivrspring.domain.entity.membership.enumerate.SubscriptionPlan;
import retrivr.retrivrspring.infrastructure.payment.portone.PortOneClient;
import retrivr.retrivrspring.infrastructure.payment.portone.PortOneException;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneBillingKeyPaymentRequest;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOnePaymentAmountRequest;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOnePaymentResponse;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class ImmediatePaymentService {

  private final PortOneClient portOneClient;
  private final ImmediatePaymentTransactionService transactionService;

  // 구독 시작 준비에서 호출하면 같은 트랜잭션에 참여해 구독과 PENDING 결제를 함께 저장한다.
  @Transactional
  public ImmediatePaymentPreparation prepare(String subscriptionId) {
    return transactionService.prepare(subscriptionId);
  }

  public boolean requireCompensation(String paymentId, String reason) {
    return transactionService.requireCompensation(paymentId, reason);
  }

  // 준비 트랜잭션 커밋 후 호출한다. 외부 청구 중에는 DB 트랜잭션을 열지 않는다.
  public Payment charge(
      ImmediatePaymentPreparation preparation
  ) {
    String paymentId = preparation.paymentId();
    String fingerprint = BillingKeyFingerprint.of(preparation.billingKey());

    if (!preparation.newlyCreated()) {
      try {
        // 기존 결제는 먼저 조회하고, 결제가 없다는 응답이 확정된 경우에만 동일 ID로 청구한다.
        return resolvePayment(paymentId, preparation.amount(), preparation.provider(), fingerprint,
            portOneClient.getPayment(paymentId), null);
      } catch (PortOneException exception) {
        if (!exception.isPaymentNotFound()) {
          return transactionService.markUnknown(paymentId, exception.getMessage(), LocalDateTime.now());
        }
      }
    }

    PortOneException requestError = null;

    try {
      portOneClient.chargeBillingKey(
          new PortOneBillingKeyPaymentRequest(
              paymentId,
              null,
              preparation.billingKey(),
              null,
              orderName(preparation.plan()),
              preparation.customer(),
              null,
              PortOnePaymentAmountRequest.total(preparation.amount()),
              BillingKeyPaymentVerifier.CURRENCY_KRW,
              null,
              null,
              1,
              false
          ),
          preparation.provider()
      );
    } catch (PortOneException e) {
      // 요청 오류만으로 결제 실패를 확정할 수 없다. 동일 paymentId를 조회해 최종 상태를 판단한다.
      requestError = e;
    }

    PortOnePaymentResponse portOnePayment;
    try {
      portOnePayment = portOneClient.getPayment(paymentId);
    } catch (PortOneException e) {
      LocalDateTime observedAt = LocalDateTime.now();
      // 이전 요청이 없고 명시적으로 청구를 거절했으며 실제 결제도 존재하지 않을 때만 실패를 확정한다.
      if (preparation.newlyCreated() && requestError != null
          && requestError.isDefinitiveChargeRejection() && e.isPaymentNotFound()) {
        return transactionService.completeFailure(
            paymentId,
            requestError.getErrorType(),
            resolveLookupErrorReason(requestError, e.getMessage()),
            observedAt
        );
      }
      return transactionService.markUnknown(
          paymentId,
          resolveLookupErrorReason(requestError, e.getMessage()),
          observedAt
      );
    }

    return resolvePayment(paymentId, preparation.amount(), preparation.provider(), fingerprint,
        portOnePayment, requestError);
  }

  // UNKNOWN 결제는 추가 청구 없이 기존 결제 결과만 확인한다.
  public Payment reconcile(Payment payment) {
    if (!payment.isUnknown()) {
      return payment;
    }
    PortOnePaymentResponse response;
    try {
      response = portOneClient.getPayment(payment.getId());
    } catch (PortOneException exception) {
      return transactionService.markUnknown(payment.getId(), exception.getMessage(), LocalDateTime.now());
    }
    return resolvePayment(payment.getId(), payment.getAmount(), payment.getProvider(),
        payment.getBillingKeyFingerprint(), response, null);
  }

  private Payment resolvePayment(
      String paymentId,
      long amount,
      PaymentProvider provider,
      String fingerprint,
      PortOnePaymentResponse portOnePayment,
      PortOneException requestError
  ) {
    LocalDateTime observedAt = LocalDateTime.now();
    if (!BillingKeyPaymentVerifier.matches(
        portOnePayment, paymentId, amount, provider, fingerprint
    )) {
      return transactionService.markUnknown(
          paymentId,
          resolveLookupErrorReason(requestError, "PortOne 결제 조회 결과가 요청 정보와 일치하지 않습니다."),
          observedAt
      );
    }

    if (portOnePayment.isPaid()) {
      if (!portOnePayment.hasConfirmedSuccessDetails()) {
        return transactionService.markUnknown(
            paymentId, "PortOne 결제 성공 정보에 거래 ID 또는 결제 시각이 없습니다.", observedAt
        );
      }
      return transactionService.completeSuccess(
          paymentId,
          portOnePayment.scheduleId(),
          portOnePayment.transactionId(),
          portOnePayment.pgTxId(),
          portOnePayment.paidAtLocal()
      );
    }

    if (portOnePayment.isFailed()) {
      return transactionService.completeFailure(
          paymentId,
          failureCode(portOnePayment),
          failureReason(portOnePayment),
          portOnePayment.failedAtLocalOrElse(observedAt)
      );
    }

    return transactionService.markUnknown(
        paymentId,
        "PortOne 결제 상태가 아직 확정되지 않았습니다. status=" + portOnePayment.status(),
        observedAt
    );
  }

  private String orderName(SubscriptionPlan plan) {
    return "Retrivr " + plan.getKorean() + " 구독";
  }

  private String failureCode(PortOnePaymentResponse payment) {
    if (payment.failure() == null || payment.failure().pgCode() == null) {
      return "PORTONE_PAYMENT_FAILED";
    }
    return payment.failure().pgCode();
  }

  private String failureReason(PortOnePaymentResponse payment) {
    if (payment.failure() == null) {
      return "PortOne에서 결제 실패 상태를 반환했습니다.";
    }
    if (payment.failure().reason() != null) {
      return payment.failure().reason();
    }
    return payment.failure().pgMessage();
  }

  private String resolveLookupErrorReason(PortOneException requestError, String verificationError) {
    if (requestError == null) {
      return verificationError;
    }
    return requestError.getMessage() + " / 결제 조회: " + verificationError;
  }

}
