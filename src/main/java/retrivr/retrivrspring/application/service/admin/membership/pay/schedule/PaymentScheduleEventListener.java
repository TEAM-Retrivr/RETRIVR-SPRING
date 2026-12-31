package retrivr.retrivrspring.application.service.admin.membership.pay.schedule;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import retrivr.retrivrspring.application.event.PaymentScheduleRequestedEvent;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.res.PaymentSchedulePreparation;

@Component
@Slf4j
@RequiredArgsConstructor
public class PaymentScheduleEventListener {

  private final PaymentScheduleService paymentScheduleService;

  @TransactionalEventListener(
      phase = TransactionPhase.AFTER_COMMIT,
      fallbackExecution = true
  )
  public void requestAfterCommit(PaymentScheduleRequestedEvent event) {
    try {
      PaymentSchedulePreparation preparation =
          paymentScheduleService.prepareNextBillingSchedule(event.subscriptionId());
      paymentScheduleService.requestWithPreparedSchedule(preparation);
    } catch (RuntimeException exception) {
      log.error("다음 결제 예약 요청 실패. subscriptionId={}", event.subscriptionId(), exception);
    }
  }
}
