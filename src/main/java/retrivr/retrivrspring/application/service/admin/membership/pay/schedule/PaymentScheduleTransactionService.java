package retrivr.retrivrspring.application.service.admin.membership.pay.schedule;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.application.service.admin.membership.pay.method.PaymentMethodService;
import retrivr.retrivrspring.application.service.admin.membership.pay.portone.BillingKeyFingerprint;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.res.PaymentScheduleCancellationPreparation;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.res.PaymentScheduleCancellationResult;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.res.PaymentSchedulePreparation;
import retrivr.retrivrspring.domain.entity.membership.Payment;
import retrivr.retrivrspring.domain.entity.membership.PaymentMethod;
import retrivr.retrivrspring.domain.entity.membership.Subscription;
import retrivr.retrivrspring.domain.entity.membership.enumerate.PaymentStatus;
import retrivr.retrivrspring.domain.entity.organization.Organization;
import retrivr.retrivrspring.domain.repository.membership.payment.PaymentRepository;
import retrivr.retrivrspring.domain.repository.membership.pass.MembershipPassRepository;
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
  private final PaymentMethodService paymentMethodService;
  private final MembershipPassRepository membershipPassRepository;

  @Transactional
  public PaymentSchedulePreparation prepareFirstBillingSchedule(String subscriptionId, LocalDateTime billingAt) {
    if (billingAt == null) {
      throw new ApplicationException(ErrorCode.INVALID_VALUE_EXCEPTION);
    }

    Subscription subscription = findSubscriptionWithOrganizationLock(subscriptionId);
    if (!subscription.isStartPending()) {
      throw new ApplicationException(ErrorCode.SUBSCRIPTION_STATUS_CONFLICT);
    }

    // 새 구독 시작에서는 이전 예약 결제를 재사용하지 않는다.
    if (findExistingSchedule(subscription.getOrganization()) != null) {
      throw new ApplicationException(ErrorCode.SUBSCRIPTION_STATUS_CONFLICT);
    }
    return createPendingSchedule(subscription, billingAt);
  }

  @Transactional
  public PaymentSchedulePreparation prepareNextBillingSchedule(String subscriptionId) {
    Subscription subscription = findSubscriptionWithOrganizationLock(subscriptionId);
    if (!subscription.isActive() || subscription.getNextBillingAt() == null) {
      throw new ApplicationException(ErrorCode.SUBSCRIPTION_STATUS_CONFLICT);
    }
    // 이전 예약 취소가 진행 중이면 결제 예정 시각이 변경되어도 새 예약을 준비하지 않는다.
    validateNoCancellationInProgress(subscription.getOrganization());
    LocalDateTime billingAt = subscription.getNextBillingAt();
    Payment existing = findExistingSchedule(subscription.getOrganization());
    if (existing != null) {
      if (!billingAt.equals(existing.getScheduledBillingAt())) {
        throw new ApplicationException(ErrorCode.SUBSCRIPTION_STATUS_CONFLICT);
      }
      return PaymentSchedulePreparation.from(subscription, existing, false);
    }
    return createPendingSchedule(subscription, billingAt);
  }

  @Transactional
  public PaymentSchedulePreparation prepareRequestRetry(String paymentId) {
    Organization organization = lockOrganizationByPaymentId(paymentId);
    Payment payment = getPaymentWithLock(paymentId);
    if (!payment.isSchedulePending() && !payment.isScheduleUnknown() && !payment.isScheduled()) {
      throw new ApplicationException(ErrorCode.PAYMENT_STATUS_TRANSITION_EXCEPTION);
    }
    Subscription subscription = subscriptionRepository.findByOrganization(organization)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_SUBSCRIPTION));
    if (!payment.isScheduled()) {
      if (subscription.isStartPending()) {
        if (paymentRepository.findFirstByOrganizationOrderByCreatedAtDescIdDesc(organization)
            .filter(latest -> latest.getId().equals(paymentId)).isEmpty()) {
          throw new ApplicationException(ErrorCode.SUBSCRIPTION_STATUS_CONFLICT);
        }
      } else if (!subscription.isActive() || payment.getScheduledBillingAt() == null
          || !payment.getScheduledBillingAt().equals(subscription.getNextBillingAt())) {
        throw new ApplicationException(ErrorCode.SUBSCRIPTION_STATUS_CONFLICT);
      }
      validateNoCancellationInProgress(organization);
    }
    return PaymentSchedulePreparation.from(subscription, payment, false);
  }

  @Transactional
  public PaymentScheduleCancellationPreparation prepareCancellationRetry(String paymentId) {
    lockOrganizationByPaymentId(paymentId);
    Payment payment = getPaymentWithLock(paymentId);
    if (!isCancellationInProgress(payment)) {
      return PaymentScheduleCancellationPreparation.notRequired(
          payment.getId(), null, null, payment.getCanceledAt(), null
      );
    }
    return new PaymentScheduleCancellationPreparation(
        payment.getId(), payment.getPortOneScheduleId(), payment.getAmount(),
        payment.getProvider(), payment.getBillingKeyFingerprint(), true,
        null, null, null, null
    );
  }

  private void validateNoCancellationInProgress(Organization organization) {
    if (!paymentRepository.findWithLockByOrganizationAndStatusIn(
        organization, List.of(PaymentStatus.SCHEDULE_CANCEL_PENDING, PaymentStatus.SCHEDULE_CANCEL_UNKNOWN)
    ).isEmpty()) {
      throw new ApplicationException(ErrorCode.PAYMENT_CONFIRMATION_PENDING);
    }
  }

  private Subscription findSubscriptionWithOrganizationLock(String subscriptionId) {
    Long organizationId = subscriptionRepository.findOrganizationIdBySubscriptionId(subscriptionId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_SUBSCRIPTION));
    organizationRepository.findByIdForUpdate(organizationId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_ORGANIZATION));
    return subscriptionRepository.findById(subscriptionId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_SUBSCRIPTION));
  }

  private Payment findExistingSchedule(Organization organization) {
    return paymentRepository
        .findFirstByOrganizationAndStatusInOrderByCreatedAtDesc(
            organization,
            REUSABLE_STATUSES
        )
        .orElse(null);
  }

  private PaymentSchedulePreparation createPendingSchedule(Subscription subscription, LocalDateTime billingAt) {
    PaymentMethod paymentMethod = subscription.getPaymentMethodOrThrow();
    Payment payment = paymentRepository.saveAndFlush(
        Payment.pendingSchedule(
            "s_" + UUID.randomUUID(),
            subscription.getPlan(),
            subscription.getOrganization(),
            (long) subscription.getPlan().getPrice(),
            paymentMethod.getProvider(),
            BillingKeyFingerprint.of(paymentMethod.getBillingKeyOrThrow()),
            billingAt
        )
    );
    return PaymentSchedulePreparation.from(subscription, payment, true);
  }

  @Transactional
  public void completeRequest(String paymentId, String scheduleId) {
    Organization organization = lockOrganizationByPaymentId(paymentId);
    Payment payment = getPaymentWithLock(paymentId);
    if (payment.isScheduled()) {
      return;
    }

    Subscription subscription = subscriptionRepository.findByOrganization(organization)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_SUBSCRIPTION));
    boolean completingDeferredStart = subscription.isStartPending();
    LocalDateTime scheduledBillingAt = payment.getScheduledBillingAt();
    if (scheduledBillingAt == null
        || (completingDeferredStart && paymentRepository.findFirstByOrganizationOrderByCreatedAtDescIdDesc(organization)
            .filter(latest -> latest.getId().equals(paymentId)).isEmpty())
        || (!completingDeferredStart && (!subscription.isActive()
            || !scheduledBillingAt.equals(subscription.getNextBillingAt())))) {
      throw new ApplicationException(ErrorCode.SUBSCRIPTION_STATUS_CONFLICT);
    }

    payment.completeSchedule(scheduleId);
    subscription.schedulePayment(scheduleId, scheduledBillingAt);
    if (completingDeferredStart) {
      paymentMethodService.changeDefaultPaymentMethod(
          organization.getId(),
          subscription.getPaymentMethodOrThrow().getId()
      );
    }
  }

  @Transactional
  public void markRequestUnknown(String paymentId, String reason) {
    lockOrganizationByPaymentId(paymentId);
    Payment payment = getPaymentWithLock(paymentId);
    if (!payment.isSchedulePending() && !payment.isScheduleUnknown()) {
      return;
    }
    payment.markScheduleUnknown(reason, LocalDateTime.now());
  }

  @Transactional
  public void resolveRevokedRequest(String paymentId, String scheduleId, LocalDateTime revokedAt) {
    Organization organization = lockOrganizationByPaymentId(paymentId);
    Payment payment = getPaymentWithLock(paymentId);
    if (!payment.isSchedulePending() && !payment.isScheduleUnknown()) {
      return;
    }
    Subscription subscription = subscriptionRepository.findByOrganization(organization)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_SUBSCRIPTION));
    boolean completingCurrentStart = subscription.isStartPending()
        && paymentRepository.findFirstByOrganizationOrderByCreatedAtDescIdDesc(organization)
            .filter(latest -> latest.getId().equals(paymentId)).isPresent();
    boolean currentBilling = completingCurrentStart || (subscription.isActive()
        && payment.getScheduledBillingAt() != null
        && payment.getScheduledBillingAt().equals(subscription.getNextBillingAt()));

    payment.completeSchedule(scheduleId);
    payment.scheduledCancel(revokedAt);
    if (currentBilling) {
      subscription.cancelAfterScheduleFailure(organization, LocalDateTime.now());
    }
  }

  @Transactional
  public void failRequest(String paymentId, String failureCode, String reason) {
    Organization organization = lockOrganizationByPaymentId(paymentId);
    Payment payment = getPaymentWithLock(paymentId);
    // 이전 요청이 접수되었을 가능성이 있는 결제와 이미 완료된 결제는 실패로 확정하지 않는다.
    if (!payment.isSchedulePending()) {
      return;
    }

    LocalDateTime now = LocalDateTime.now();
    payment.failScheduleRequest(failureCode, reason, now);

    Subscription subscription = subscriptionRepository.findByOrganization(organization)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_SUBSCRIPTION));
    boolean completingCurrentStart = subscription.isStartPending()
        && paymentRepository.findFirstByOrganizationOrderByCreatedAtDescIdDesc(organization)
            .filter(latest -> latest.getId().equals(paymentId)).isPresent();
    if (completingCurrentStart
        || (subscription.isActive() && payment.getScheduledBillingAt() != null
            && payment.getScheduledBillingAt().equals(subscription.getNextBillingAt()))) {
      subscription.cancelAfterScheduleFailure(organization, now);
    }
  }

  private Organization lockOrganizationByPaymentId(String paymentId) {
    Long organizationId = paymentRepository.findOrganizationIdByPaymentId(paymentId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.DO_NOT_GET_PAYMENT));
    return organizationRepository.findByIdForUpdate(organizationId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_ORGANIZATION));
  }

  @Transactional
  public PaymentScheduleCancellationResult completeCancellation(String paymentId, LocalDateTime canceledAt) {
    Payment payment = getPaymentWithLock(paymentId);
    if (isCancellationInProgress(payment)) {
      payment.completeScheduleCancellation(canceledAt);
    }
    return cancellationResult(payment);
  }

  @Transactional
  public PaymentScheduleCancellationResult markCancellationUnknown(String paymentId, String reason) {
    Payment payment = getPaymentWithLock(paymentId);
    if (isCancellationInProgress(payment)) {
      payment.markScheduleCancellationUnknown(reason, LocalDateTime.now());
    }
    return cancellationResult(payment);
  }

  @Transactional
  public PaymentScheduleCancellationResult completeCancellationPaidPayment(
      String paymentId,
      String portOneTransactionId,
      String pgTransactionId,
      LocalDateTime paidAt
  ) {
    Payment payment = getPaymentWithLock(paymentId);
    if (!isCancellationInProgress(payment)) {
      return cancellationResult(payment);
    }
    // 이미 이 결제로 이용권이 제공되었다면 기존 결제를 정상 성공으로 유지한다.
    if (membershipPassRepository.findByPayment(payment).isPresent()) {
      payment.scheduledPaymentSuccess(payment.getProvider(), portOneTransactionId, pgTransactionId, paidAt);
    } else {
      payment.requireCompensationForScheduledPayment(
          payment.getProvider(), portOneTransactionId, pgTransactionId, paidAt, LocalDateTime.now()
      );
    }
    return cancellationResult(payment);
  }

  @Transactional
  public PaymentScheduleCancellationResult completeCancellationPaymentFailure(
      String paymentId,
      String failureCode,
      String failureReason,
      LocalDateTime failedAt
  ) {
    Payment payment = getPaymentWithLock(paymentId);
    if (isCancellationInProgress(payment)) {
      payment.scheduledPaymentFail(payment.getProvider(), failureCode, failureReason, failedAt);
    }
    return cancellationResult(payment);
  }

  private PaymentScheduleCancellationResult cancellationResult(Payment payment) {
    return switch (payment.getStatus()) {
      case SCHEDULE_CANCELED -> PaymentScheduleCancellationResult.CANCELED;
      case FAILED -> PaymentScheduleCancellationResult.PAYMENT_FAILED;
      case SUCCESS -> PaymentScheduleCancellationResult.PAYMENT_ALREADY_COMPLETED;
      case COMPENSATION_REQUIRED, REFUND_PROCESSING, REFUND_UNKNOWN, REFUND_FAILED ->
          PaymentScheduleCancellationResult.COMPENSATION_REQUIRED;
      case REFUNDED -> PaymentScheduleCancellationResult.REFUNDED;
      default -> PaymentScheduleCancellationResult.UNKNOWN;
    };
  }

  private Payment getPaymentWithLock(String paymentId) {
    return paymentRepository.findWithLockById(paymentId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.DO_NOT_GET_PAYMENT));
  }

  private boolean isCancellationInProgress(Payment payment) {
    return payment.isScheduleCancelPending() || payment.isScheduleCancelUnknown();
  }

}
