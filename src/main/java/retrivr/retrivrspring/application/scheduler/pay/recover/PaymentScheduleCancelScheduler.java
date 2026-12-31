package retrivr.retrivrspring.application.scheduler.pay.recover;

import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import retrivr.retrivrspring.application.service.admin.membership.pay.recover.PaymentScheduleCancelService;
import retrivr.retrivrspring.domain.entity.membership.enumerate.PaymentStatus;
import retrivr.retrivrspring.domain.repository.membership.payment.PaymentRepository;

@Slf4j
@Component
@ConditionalOnProperty(prefix = "scheduler.payment-recovery", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class PaymentScheduleCancelScheduler {

  private static final List<PaymentStatus> CANCEL_STATUSES = List.of(
      PaymentStatus.SCHEDULE_CANCEL_PENDING,
      PaymentStatus.SCHEDULE_CANCEL_UNKNOWN
  );

  private final PaymentRepository paymentRepository;
  private final PaymentScheduleCancelService cancelService;

  @Value("${scheduler.billing-schedule-retry.batch-size:50}")
  private int batchSize;

  @Value("${scheduler.billing-schedule-retry.retry-age-seconds:30}")
  private long retryAgeSeconds;

  @Scheduled(fixedDelayString = "${scheduler.billing-schedule-retry.delay:30000}")
  public void recoverCancellations() {
    LocalDateTime retryBefore = LocalDateTime.now().minusSeconds(retryAgeSeconds);
    List<String> paymentIds = paymentRepository.findIdsForScheduleRetry(
        CANCEL_STATUSES, retryBefore, PageRequest.of(0, batchSize)
    );
    for (String paymentId : paymentIds) {
      try {
        cancelService.recover(paymentId);
      } catch (RuntimeException exception) {
        log.error("결제 예약 취소 복구 실패. paymentId={}", paymentId, exception);
      }
    }
  }
}
