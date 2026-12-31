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
import retrivr.retrivrspring.application.service.admin.membership.pay.recover.ImmediatePaymentRecoveryService;
import retrivr.retrivrspring.domain.entity.membership.enumerate.PaymentStatus;
import retrivr.retrivrspring.domain.entity.membership.enumerate.SubscriptionStatus;
import retrivr.retrivrspring.domain.repository.membership.payment.PaymentRepository;

@Slf4j
@Component
@ConditionalOnProperty(prefix = "scheduler.payment-recovery", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class ImmediatePaymentRecoveryScheduler {

  private final PaymentRepository paymentRepository;
  private final ImmediatePaymentRecoveryService recoveryService;

  @Value("${scheduler.pending-payment-recovery.batch-size:50}")
  private int batchSize;

  @Value("${scheduler.pending-payment-recovery.retry-age-seconds:60}")
  private long retryAgeSeconds;

  @Value("${scheduler.payment-reconciliation.batch-size:50}")
  private int reconciliationBatchSize;

  @Value("${scheduler.payment-reconciliation.retry-age-seconds:30}")
  private long reconciliationRetryAgeSeconds;

  @Scheduled(fixedDelayString = "${scheduler.pending-payment-recovery.delay:60000}")
  public void recoverPendingPayments() {
    LocalDateTime retryBefore = LocalDateTime.now().minusSeconds(retryAgeSeconds);
    recoverPayments(paymentRepository.findPendingIdsForRecovery(
        PaymentStatus.PENDING,
        retryBefore,
        PageRequest.of(0, batchSize)
    ));

    recoverPayments(paymentRepository.findSuccessfulStartIdsForRecovery(
        PaymentStatus.SUCCESS, SubscriptionStatus.START_PENDING, retryBefore, PageRequest.of(0, batchSize)
    ));
  }

  @Scheduled(fixedDelayString = "${scheduler.payment-reconciliation.delay:30000}")
  public void reconcileUnknownPayments() {
    LocalDateTime retryBefore = LocalDateTime.now().minusSeconds(reconciliationRetryAgeSeconds);
    recoverPayments(paymentRepository.findIdsForReconciliation(
        PaymentStatus.UNKNOWN, retryBefore, PageRequest.of(0, reconciliationBatchSize)
    ));
  }

  private void recoverPayments(List<String> paymentIds) {
    for (String paymentId : paymentIds) {
      try {
        recoveryService.recover(paymentId);
      } catch (RuntimeException exception) {
        log.error("즉시 결제 복구 실패. paymentId={}", paymentId, exception);
      }
    }
  }
}
