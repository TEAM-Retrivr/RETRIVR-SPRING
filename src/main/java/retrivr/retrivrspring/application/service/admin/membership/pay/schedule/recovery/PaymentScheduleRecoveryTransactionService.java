package retrivr.retrivrspring.application.service.admin.membership.pay.schedule.recovery;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.res.PaymentScheduleCancellationPreparation;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.res.PaymentSchedulePreparation;
import retrivr.retrivrspring.domain.entity.membership.Payment;
import retrivr.retrivrspring.domain.entity.membership.Subscription;
import retrivr.retrivrspring.domain.repository.membership.payment.PaymentRepository;
import retrivr.retrivrspring.domain.repository.membership.subscription.SubscriptionRepository;
import retrivr.retrivrspring.global.error.ApplicationException;
import retrivr.retrivrspring.global.error.ErrorCode;

/** 결제 예약 재시도 전용 조회. 결과 저장은 공통 PaymentScheduleTransactionService가 담당한다. */
@Service
@RequiredArgsConstructor
public class PaymentScheduleRecoveryTransactionService {

  private final SubscriptionRepository subscriptionRepository;
  private final PaymentRepository paymentRepository;

  @Transactional(readOnly = true)
  public PaymentSchedulePreparation prepareRequestRetry(String paymentId) {
    Payment payment = paymentRepository.findById(paymentId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.DO_NOT_GET_PAYMENT));
    Subscription subscription = subscriptionRepository.findByOrganization(payment.getOrganization())
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_SUBSCRIPTION));
    return PaymentSchedulePreparation.from(subscription, payment, payment.isScheduled());
  }

  @Transactional(readOnly = true)
  public PaymentScheduleCancellationPreparation prepareCancellationRetry(String paymentId) {
    Payment payment = paymentRepository.findById(paymentId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.DO_NOT_GET_PAYMENT));
    if (!isCancellationInProgress(payment)) {
      return PaymentScheduleCancellationPreparation.notRequired(
          payment.getId(), null, null, payment.getCanceledAt(), null
      );
    }
    return new PaymentScheduleCancellationPreparation(
        payment.getId(), payment.getPortOneScheduleId(), payment.getAmount(), true,
        null, null, null, null
    );
  }

  private boolean isCancellationInProgress(Payment payment) {
    return payment.isScheduleCancelPending() || payment.isScheduleCancelUnknown();
  }
}
