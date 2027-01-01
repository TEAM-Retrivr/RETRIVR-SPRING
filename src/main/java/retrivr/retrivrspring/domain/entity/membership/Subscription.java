package retrivr.retrivrspring.domain.entity.membership;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import retrivr.retrivrspring.domain.entity.BaseTimeEntity;
import retrivr.retrivrspring.domain.entity.membership.enumerate.SubscriptionConfirmationStatus;
import retrivr.retrivrspring.domain.entity.membership.enumerate.SubscriptionPlan;
import retrivr.retrivrspring.domain.entity.membership.enumerate.SubscriptionStatus;
import retrivr.retrivrspring.domain.entity.organization.Organization;
import retrivr.retrivrspring.global.error.DomainException;
import retrivr.retrivrspring.global.error.ErrorCode;

@Entity
@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(
    name = "subscription",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_subscription_org",
            columnNames = {"organization_id"}
        )
    }
)
public class Subscription extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private String id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "organization_id", nullable = false)
  private Organization organization;

  @Enumerated(EnumType.STRING)
  private SubscriptionPlan plan; // MONTHLY, YEARLY

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private SubscriptionStatus status; // START_PENDING, ACTIVE, CANCELED, PAYMENT_FAILED

  private LocalDateTime nextBillingAt; // 다음 결제 시각

  private LocalDateTime startedAt; // 최초 구독 시작 시각

  private LocalDateTime canceledAt; // 해지 시각

  private LocalDateTime paymentFailedAt; // 마지막 결제 실패 시각

  @OneToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "payment_method_id", unique = true)
  private PaymentMethod paymentMethod;

  @Column(length = 255)
  private String paymentScheduleId;

  private long paymentFailCount;

  @Enumerated(EnumType.STRING)
  @Column(length = 20)
  private SubscriptionConfirmationStatus paymentConfirmationStatus;

  // 사용자 해지 요청과 실제 예약 결제를 연결한다. 쿠폰 재예약 취소와 구분한다.
  private LocalDateTime cancellationRequestedAt;

  @Column(length = 255)
  private String cancellationPaymentId;

  private static final int MAX_PAYMENT_FAIL_COUNT = 3;

  public static Subscription prepareStart(
      Organization organization,
      SubscriptionPlan plan,
      PaymentMethod paymentMethod,
      LocalDateTime now
  ) {
    if (organization == null || plan == null || paymentMethod == null) {
      throw new DomainException(ErrorCode.INVALID_VALUE_EXCEPTION);
    }

    paymentMethod.validateOwner(organization);
    paymentMethod.validateActive();

    return Subscription.builder()
        .organization(organization)
        .plan(plan)
        .status(SubscriptionStatus.START_PENDING)
        .paymentConfirmationStatus(SubscriptionConfirmationStatus.PENDING)
        .paymentMethod(paymentMethod)
        .startedAt(now)
        .build();
  }

  public void prepareRestart(
      Organization organization,
      SubscriptionPlan plan,
      PaymentMethod paymentMethod
  ) {
    validateOwner(organization);
    if (!isPaused()) {
      throw new DomainException(ErrorCode.SUBSCRIPTION_STATUS_CONFLICT);
    }
    if (plan == null || paymentMethod == null) {
      throw new DomainException(ErrorCode.INVALID_VALUE_EXCEPTION);
    }

    paymentMethod.validateOwner(organization);
    paymentMethod.validateActive();

    this.plan = plan;
    this.paymentMethod = paymentMethod;
    this.status = SubscriptionStatus.START_PENDING;
    this.paymentConfirmationStatus = SubscriptionConfirmationStatus.PENDING;
    this.cancellationRequestedAt = null;
    this.cancellationPaymentId = null;
    this.nextBillingAt = null;
    this.paymentScheduleId = null;
    this.paymentFailedAt = null;
    this.canceledAt = null;
    this.paymentFailCount = 0;
  }

  public void completeSuccessfulPayment(LocalDateTime now) {
    if (!isStartPending()) {
      throw new DomainException(ErrorCode.SUBSCRIPTION_STATUS_CONFLICT);
    }
    this.status = SubscriptionStatus.ACTIVE;
    this.paymentConfirmationStatus = SubscriptionConfirmationStatus.SUCCEEDED;
    this.paymentFailedAt = null;
    this.paymentFailCount = 0;
    scheduleNextBillingAt(now.plusDays(plan.getDuration()));
  }

  public void scheduleNextBillingAt(LocalDateTime nextBillingAt) {
    if (!isActive()) {
      throw new DomainException(ErrorCode.SUBSCRIPTION_STATUS_CONFLICT);
    }
    this.nextBillingAt = nextBillingAt;
  }

  public void rescheduleNextBillingAt(LocalDateTime nextBillingAt) {
    scheduleNextBillingAt(nextBillingAt);
    this.paymentScheduleId = null;
  }

  public void changePaymentMethod(PaymentMethod paymentMethod) {
    if (paymentMethod == null) {
      throw new DomainException(ErrorCode.INVALID_VALUE_EXCEPTION, "paymentMethod must not be null");
    }
    paymentMethod.validateOwner(this.organization);
    paymentMethod.validateActive();
    this.paymentMethod = paymentMethod;
  }

  public void clearPaymentMethod() {
    if (isActive()) {
      throw new DomainException(ErrorCode.SUBSCRIPTION_STATUS_CONFLICT);
    }
    this.paymentMethod = null;
  }

  public void schedulePayment(String paymentScheduleId, LocalDateTime nextBillingAt) {
    if (paymentScheduleId == null || paymentScheduleId.isBlank() || nextBillingAt == null) {
      throw new DomainException(ErrorCode.INVALID_VALUE_EXCEPTION);
    }
    if (isStartPending()) {
      this.status = SubscriptionStatus.ACTIVE;
      this.paymentConfirmationStatus = SubscriptionConfirmationStatus.SUCCEEDED;
    }
    scheduleNextBillingAt(nextBillingAt);
    this.paymentScheduleId = paymentScheduleId;
  }


  public PaymentMethod getPaymentMethodOrThrow() {
    if (this.paymentMethod == null) {
      throw new DomainException(ErrorCode.INVALID_VALUE_EXCEPTION, "paymentMethod must not be null");
    }
    this.paymentMethod.validateActive();
    return this.paymentMethod;
  }

  public void cancel(Organization organization, LocalDateTime now) {
    validateOwner(organization);
    if (!isActive()) {
      throw new DomainException(ErrorCode.SUBSCRIPTION_STATUS_CONFLICT, "이미 구독 되지 않은 상태입니다.");
    }
    markCanceled(now);
  }

  /** 재시도 시 이미 확인했던 결제의 결과를 잃지 않는다. null ID는 취소할 예약이 없었음을 뜻한다. */
  public void recordCancellationRequest(String paymentId, LocalDateTime now) {
    if (!isCanceled()) {
      throw new DomainException(ErrorCode.SUBSCRIPTION_STATUS_CONFLICT);
    }
    if (this.cancellationRequestedAt == null) {
      this.cancellationRequestedAt = Objects.requireNonNull(now);
      this.cancellationPaymentId = paymentId;
    }
  }

  public void cancelAfterScheduleFailure(Organization organization, LocalDateTime now) {
    validateOwner(organization);
    if (!isStartPending() && !isActive()) {
      throw new DomainException(ErrorCode.SUBSCRIPTION_STATUS_CONFLICT);
    }
    if (isStartPending()) {
      this.paymentConfirmationStatus = SubscriptionConfirmationStatus.FAILED;
    }
    markCanceled(now);
  }

  private void markCanceled(LocalDateTime now) {
    this.status = SubscriptionStatus.CANCELED;
    this.canceledAt = now;
    this.plan = null;
    this.paymentFailedAt = null;
    this.nextBillingAt = null;
    this.paymentScheduleId = null;
  }

  public void validateOwner(Organization owner) {
    if (!Objects.equals(owner.getId(), organization.getId())) {
      throw new DomainException(ErrorCode.SUBSCRIPTION_OWNER_MISMATCH);
    }
  }

  public int getDurationDays() {
    return this.plan.getDuration();
  }

  public boolean isActive() {
    return this.status == SubscriptionStatus.ACTIVE;
  }

  public void failStart(LocalDateTime failedAt) {
    if (!isStartPending()) {
      throw new DomainException(ErrorCode.SUBSCRIPTION_STATUS_CONFLICT);
    }
    this.status = SubscriptionStatus.PAYMENT_FAILED;
    this.paymentConfirmationStatus = SubscriptionConfirmationStatus.FAILED;
    this.paymentFailedAt = failedAt;
    this.paymentFailCount++;
  }

  public boolean isStartPending() {
    return this.status == SubscriptionStatus.START_PENDING;
  }

  public boolean isPaymentFailed() {
    return this.status == SubscriptionStatus.PAYMENT_FAILED;
  }

  public boolean isCanceled() {
    return this.status == SubscriptionStatus.CANCELED;
  }

  public LocalDateTime getNextBillingAt() {
    if (!isActive()) {
      return null;
    }
    return this.nextBillingAt;
  }

  public boolean isPaused() {
    return this.status == SubscriptionStatus.CANCELED || this.status == SubscriptionStatus.PAYMENT_FAILED;
  }
}
