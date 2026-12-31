package retrivr.retrivrspring.application.service.admin.membership.pay.recover;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.PaymentScheduleService;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.PaymentScheduleTransactionService;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.res.PaymentScheduleCancellationResult;

/** 취소 미확정 예약을 동일한 Payment 및 예약 ID로 복구한다. */
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class PaymentScheduleCancelService {

  private final PaymentScheduleService paymentScheduleService;
  private final PaymentScheduleTransactionService transactionService;

  public PaymentScheduleCancellationResult recover(String paymentId) {
    return paymentScheduleService.cancel(transactionService.prepareCancellationRetry(paymentId));
  }
}
