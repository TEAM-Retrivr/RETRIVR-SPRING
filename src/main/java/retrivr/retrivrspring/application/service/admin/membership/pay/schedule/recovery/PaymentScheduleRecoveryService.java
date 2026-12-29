package retrivr.retrivrspring.application.service.admin.membership.pay.schedule.recovery;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.PaymentScheduleService;
import retrivr.retrivrspring.domain.entity.membership.Payment;
import retrivr.retrivrspring.domain.entity.membership.Subscription;
import retrivr.retrivrspring.domain.repository.membership.payment.PaymentRepository;
import retrivr.retrivrspring.domain.repository.membership.subscription.SubscriptionRepository;

/** 스케줄러가 선택한 결제 예약의 재시도와 누락 예약 복구를 담당한다. */
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class PaymentScheduleRecoveryService {

  private final PaymentRepository paymentRepository;
  private final SubscriptionRepository subscriptionRepository;
  private final PaymentScheduleRecoveryTransactionService transactionService;
  private final PaymentScheduleService paymentScheduleService;

  public void recover(String paymentId) {
    Payment payment = paymentRepository.findById(paymentId).orElse(null);
    if (payment == null) {
      return;
    }
    if (payment.isSchedulePending() || payment.isScheduleUnknown()) {
      paymentScheduleService.requestPreparedSchedule(transactionService.prepareRequestRetry(paymentId));
      return;
    }
    if (payment.isScheduleCancelPending() || payment.isScheduleCancelUnknown()) {
      paymentScheduleService.cancel(transactionService.prepareCancellationRetry(paymentId));
    }
  }

  public void recoverMissingSchedule(String subscriptionId) {
    Subscription subscription = subscriptionRepository.findById(subscriptionId).orElse(null);
    if (subscription != null && subscription.getNextBillingAt() != null) {
      paymentScheduleService.request(subscriptionId);
    }
  }
}
