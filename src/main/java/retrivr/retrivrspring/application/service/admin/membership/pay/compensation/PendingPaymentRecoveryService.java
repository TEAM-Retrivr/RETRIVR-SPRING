package retrivr.retrivrspring.application.service.admin.membership.pay.compensation;

import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.application.service.admin.membership.pay.immediate.ImmediatePaymentService;
import retrivr.retrivrspring.application.service.admin.membership.pay.immediate.res.ImmediatePaymentPreparation;
import retrivr.retrivrspring.application.service.admin.membership.subscription.SubscriptionPaymentResultService;
import retrivr.retrivrspring.domain.entity.membership.Payment;
import retrivr.retrivrspring.global.error.ApplicationException;
import retrivr.retrivrspring.global.error.ErrorCode;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class PendingPaymentRecoveryService {

  private final PendingPaymentRecoveryTransactionService transactionService;
  private final ImmediatePaymentService immediatePaymentService;
  private final SubscriptionPaymentResultService completionService;

  public void recover(String paymentId) {
    ImmediatePaymentPreparation preparation = transactionService.prepareRetry(paymentId);
    Payment payment = immediatePaymentService.charge(preparation, LocalDateTime.now());

    if (payment.isUnknown()) {
      return;
    }
    if (payment.isFailed()) {
      completionService.failStart(paymentId);
      return;
    }
    if (!payment.isSuccess()) {
      return;
    }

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
