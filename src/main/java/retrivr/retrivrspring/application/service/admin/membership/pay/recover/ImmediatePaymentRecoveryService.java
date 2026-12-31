package retrivr.retrivrspring.application.service.admin.membership.pay.recover;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.application.service.admin.membership.pay.immediate.ImmediatePaymentService;
import retrivr.retrivrspring.application.service.admin.membership.pay.immediate.ImmediatePaymentTransactionService;
import retrivr.retrivrspring.application.service.admin.membership.pay.immediate.res.ImmediatePaymentPreparation;
import retrivr.retrivrspring.application.service.admin.membership.subscription.SubscriptionPaymentResultService;
import retrivr.retrivrspring.domain.entity.membership.Payment;
import retrivr.retrivrspring.domain.repository.membership.payment.PaymentRepository;
import retrivr.retrivrspring.global.error.ApplicationException;
import retrivr.retrivrspring.global.error.ErrorCode;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class ImmediatePaymentRecoveryService {

  private final PaymentRepository paymentRepository;
  private final ImmediatePaymentTransactionService transactionService;
  private final ImmediatePaymentService immediatePaymentService;
  private final SubscriptionPaymentResultService completionService;

  public void recover(String paymentId) {
    Payment payment = paymentRepository.findById(paymentId).orElse(null);
    if (payment == null) {
      return;
    }
    switch (payment.getStatus()) {
      case PENDING -> recoverPendingPayment(paymentId);
      case UNKNOWN -> {
        Payment confirmed = immediatePaymentService.reconcile(payment);
        if (confirmed.isSuccess()) {
          completeRecoveredStart(paymentId);
        }
      }
      case SUCCESS -> recoverSuccessfulPayment(paymentId);
      default -> { }
    }
  }

  private void recoverPendingPayment(String paymentId) {
    ImmediatePaymentPreparation preparation = transactionService.prepareRetry(paymentId);
    Payment payment = immediatePaymentService.charge(preparation);

    if (!payment.isSuccess()) {
      return;
    }

    recoverSuccessfulPayment(paymentId);
  }

  // 청구 성공이 커밋된 뒤 구독 활성화 전에 프로세스가 중단된 경우도 복구한다.
  private void recoverSuccessfulPayment(String paymentId) {
    if (!transactionService.canRecoverSuccessfulPayment(paymentId)) {
      return;
    }

    completeRecoveredStart(paymentId);
  }

  private void completeRecoveredStart(String paymentId) {
    try {
      completionService.completeStartAfterPayment(paymentId);
    } catch (ApplicationException exception) {
      // 보상 상태가 저장된 활성화 실패만 복구 루프에 맡긴다. 그 외 오류는 호출자에게 전달한다.
      if (exception.getErrorCode() != ErrorCode.SUBSCRIPTION_ACTIVATION_FAILED) {
        throw exception;
      }
    }
  }
}
