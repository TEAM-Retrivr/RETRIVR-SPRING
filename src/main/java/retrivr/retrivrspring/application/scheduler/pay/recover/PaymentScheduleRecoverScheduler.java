package retrivr.retrivrspring.application.scheduler.pay.recover;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import retrivr.retrivrspring.application.service.admin.membership.pay.recover.PaymentScheduleRecoverService;
import retrivr.retrivrspring.domain.entity.membership.enumerate.PaymentStatus;
import retrivr.retrivrspring.domain.entity.membership.enumerate.SubscriptionStatus;
import retrivr.retrivrspring.domain.repository.membership.payment.PaymentRepository;
import retrivr.retrivrspring.domain.repository.membership.subscription.SubscriptionRepository;

@Slf4j
@Component
@ConditionalOnProperty(prefix = "scheduler.payment-recovery", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class PaymentScheduleRecoverScheduler {

  private static final List<PaymentStatus> REQUEST_STATUSES = List.of(
      PaymentStatus.SCHEDULE_PENDING,
      PaymentStatus.SCHEDULE_UNKNOWN
  );
  private static final List<PaymentStatus> BILLING_WORKFLOW_STATUSES = List.of(
      PaymentStatus.SCHEDULE_PENDING,
      PaymentStatus.SCHEDULE_UNKNOWN,
      PaymentStatus.SCHEDULED,
      PaymentStatus.SCHEDULE_CANCEL_PENDING,
      PaymentStatus.SCHEDULE_CANCEL_UNKNOWN,
      PaymentStatus.COMPENSATION_REQUIRED,
      PaymentStatus.REFUND_PROCESSING,
      PaymentStatus.REFUND_UNKNOWN,
      PaymentStatus.REFUND_FAILED
  );

  private final PaymentRepository paymentRepository;
  private final SubscriptionRepository subscriptionRepository;
  private final PaymentScheduleRecoverService recoveryService;

  @Value("${scheduler.billing-schedule-retry.batch-size:50}")
  private int batchSize;

  @Value("${scheduler.billing-schedule-retry.retry-age-seconds:30}")
  private long retryAgeSeconds;

  @Value("${scheduler.missing-billing-schedule.batch-size:50}")
  private int missingScheduleBatchSize;

  @Value("${scheduler.missing-billing-schedule.retry-age-seconds:60}")
  private long missingScheduleRetryAgeSeconds;

  @Scheduled(fixedDelayString = "${scheduler.billing-schedule-retry.delay:30000}")
  public void retrySchedules() {
    LocalDateTime retryBefore = LocalDateTime.now().minusSeconds(retryAgeSeconds);
    List<String> paymentIds = new ArrayList<>(paymentRepository.findIdsForScheduleRetry(
        REQUEST_STATUSES,
        retryBefore,
        PageRequest.of(0, batchSize)
    ));
    paymentIds.addAll(paymentRepository.findDueScheduledIdsForRecovery(
        PaymentStatus.SCHEDULED, retryBefore, PageRequest.of(0, batchSize)
    ));

    for (String paymentId : paymentIds) {
      try {
        recoveryService.recover(paymentId);
      } catch (RuntimeException exception) {
        log.error("결제 예약 재시도 실패. paymentId={}", paymentId, exception);
      }
    }
  }

  @Scheduled(fixedDelayString = "${scheduler.missing-billing-schedule.delay:60000}")
  public void recoverMissingSchedules() {
    LocalDateTime now = LocalDateTime.now();
    List<String> subscriptionIds = subscriptionRepository.findIdsMissingPaymentSchedule(
        SubscriptionStatus.ACTIVE,
        BILLING_WORKFLOW_STATUSES,
        now,
        now.minusSeconds(missingScheduleRetryAgeSeconds),
        PageRequest.of(0, missingScheduleBatchSize)
    );
    for (String subscriptionId : subscriptionIds) {
      try {
        recoveryService.recoverMissingSchedule(subscriptionId);
      } catch (RuntimeException exception) {
        log.error("누락된 결제 예약 복구 실패. subscriptionId={}", subscriptionId, exception);
      }
    }
  }
}
