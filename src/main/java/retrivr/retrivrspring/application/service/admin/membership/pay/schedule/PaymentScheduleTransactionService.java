package retrivr.retrivrspring.application.service.admin.membership.pay.schedule;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.res.PaymentScheduleCancellationPreparation;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.res.PaymentSchedulePreparation;
import retrivr.retrivrspring.domain.entity.membership.Payment;
import retrivr.retrivrspring.domain.entity.membership.PaymentMethod;
import retrivr.retrivrspring.domain.entity.membership.Subscription;
import retrivr.retrivrspring.domain.entity.membership.enumerate.PaymentStatus;
import retrivr.retrivrspring.domain.entity.organization.Organization;
import retrivr.retrivrspring.domain.repository.membership.payment.PaymentRepository;
import retrivr.retrivrspring.domain.repository.membership.subscription.SubscriptionRepository;
import retrivr.retrivrspring.domain.repository.organization.OrganizationRepository;
import retrivr.retrivrspring.global.error.ApplicationException;
import retrivr.retrivrspring.global.error.ErrorCode;

@Service
@RequiredArgsConstructor
public class PaymentScheduleTransactionService {

  private static final List<PaymentStatus> REUSABLE_STATUSES = List.of(
      PaymentStatus.SCHEDULE_PENDING,
      PaymentStatus.SCHEDULE_UNKNOWN,
      PaymentStatus.SCHEDULED
  );

  private final SubscriptionRepository subscriptionRepository;
  private final PaymentRepository paymentRepository;
  private final OrganizationRepository organizationRepository;

  @Transactional
  public PaymentSchedulePreparation prepareRequest(String subscriptionId) {
    Subscription subscription = subscriptionRepository.findById(subscriptionId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_SUBSCRIPTION));
    Organization organization = organizationRepository.findByIdForUpdate(
            subscription.getOrganization().getId()
        )
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_ORGANIZATION));
    Payment existing = paymentRepository
        .findFirstByOrganizationAndStatusInOrderByCreatedAtDesc(
            organization,
            REUSABLE_STATUSES
        )
        .orElse(null);

    if (existing != null) {
      return PaymentSchedulePreparation.from(subscription, existing, existing.isScheduled());
    }

    LocalDateTime currentBillingAt = subscription.getNextBillingAt();
    if (currentBillingAt == null) {
      throw new ApplicationException(ErrorCode.SUBSCRIPTION_STATUS_CONFLICT);
    }

    PaymentMethod paymentMethod = subscription.getPaymentMethodOrThrow();
    Payment payment = paymentRepository.saveAndFlush(
        Payment.pendingSchedule(
            "s_" + UUID.randomUUID(),
            subscription.getPlan(),
            subscription.getOrganization(),
            (long) subscription.getPlan().getPrice(),
            paymentMethod.getProvider(),
            currentBillingAt
        )
    );
    return PaymentSchedulePreparation.from(subscription, payment, false);
  }

  @Transactional
  public void completeRequest(String paymentId, String scheduleId, LocalDateTime billingAt) {
    Payment payment = paymentRepository.findWithLockById(paymentId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.DO_NOT_GET_PAYMENT));
    if (payment.isScheduled()) {
      return;
    }
    payment.completeSchedule(scheduleId);

    Subscription subscription = subscriptionRepository.findByOrganization(payment.getOrganization())
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_SUBSCRIPTION));
    subscription.schedulePayment(scheduleId, billingAt);
  }

  @Transactional
  public void markRequestUnknown(String paymentId, String reason) {
    Payment payment = paymentRepository.findWithLockById(paymentId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.DO_NOT_GET_PAYMENT));
    if (payment.isScheduled()) {
      return;
    }
    payment.markScheduleUnknown(reason, LocalDateTime.now());
  }

  @Transactional
  public boolean completeCancellation(String paymentId, LocalDateTime canceledAt) {
    Payment payment = getPaymentWithLock(paymentId);
    if (payment.isScheduleCanceled()) {
      return true;
    }
    if (!isCancellationInProgress(payment)) {
      return false;
    }
    payment.completeScheduleCancellation(canceledAt);
    return true;
  }

  @Transactional
  public void markCancellationUnknown(String paymentId, String reason) {
    Payment payment = getPaymentWithLock(paymentId);
    if (!isCancellationInProgress(payment)) {
      return;
    }
    payment.markScheduleCancellationUnknown(reason, LocalDateTime.now());
  }

  @Transactional
  public void requireCancellationCompensation(
      String paymentId,
      String providerPaymentKey,
      LocalDateTime paidAt
  ) {
    Payment payment = getPaymentWithLock(paymentId);
    if (!isCancellationInProgress(payment)) {
      return;
    }
    payment.requireCompensationForScheduledPayment(
        payment.getProvider(), providerPaymentKey, paidAt, LocalDateTime.now()
    );
  }

  @Transactional
  public void completeCancellationPaymentFailure(
      String paymentId,
      String failureCode,
      String failureReason,
      LocalDateTime failedAt
  ) {
    Payment payment = getPaymentWithLock(paymentId);
    if (!isCancellationInProgress(payment)) {
      return;
    }
    payment.scheduledPaymentFail(payment.getProvider(), failureCode, failureReason, failedAt);
  }

  private Payment getPaymentWithLock(String paymentId) {
    return paymentRepository.findWithLockById(paymentId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.DO_NOT_GET_PAYMENT));
  }

  private boolean isCancellationInProgress(Payment payment) {
    return payment.isScheduleCancelPending() || payment.isScheduleCancelUnknown();
  }

}
