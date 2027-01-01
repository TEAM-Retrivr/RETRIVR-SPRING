package retrivr.retrivrspring.application.service.admin.membership.subscription;

import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.application.service.admin.membership.pass.MembershipPassExpirationService;
import retrivr.retrivrspring.application.service.admin.membership.pass.MembershipPassService;
import retrivr.retrivrspring.application.service.admin.membership.pay.immediate.ImmediatePaymentService;
import retrivr.retrivrspring.application.service.admin.membership.pay.method.PaymentMethodService;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.PaymentScheduleService;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.res.PaymentScheduleCancellationPreparation;
import retrivr.retrivrspring.application.service.admin.membership.subscription.res.SubscriptionStartResult;
import retrivr.retrivrspring.domain.entity.membership.MembershipPass;
import retrivr.retrivrspring.domain.entity.membership.Payment;
import retrivr.retrivrspring.domain.entity.membership.PaymentMethod;
import retrivr.retrivrspring.domain.entity.membership.Subscription;
import retrivr.retrivrspring.domain.entity.membership.enumerate.MembershipPassStatus;
import retrivr.retrivrspring.domain.entity.membership.enumerate.PaymentStatus;
import retrivr.retrivrspring.domain.entity.membership.enumerate.SubscriptionPlan;
import retrivr.retrivrspring.domain.entity.organization.Organization;
import retrivr.retrivrspring.domain.repository.membership.pass.MembershipPassRepository;
import retrivr.retrivrspring.domain.repository.membership.payment.PaymentMethodRepository;
import retrivr.retrivrspring.domain.repository.membership.payment.PaymentRepository;
import retrivr.retrivrspring.domain.repository.membership.subscription.SubscriptionRepository;
import retrivr.retrivrspring.domain.repository.organization.OrganizationRepository;
import retrivr.retrivrspring.global.error.ApplicationException;
import retrivr.retrivrspring.global.error.ErrorCode;
import retrivr.retrivrspring.presentation.admin.membership.subscription.res.SubscriptionPaymentPreviewResponse;
import retrivr.retrivrspring.presentation.admin.membership.subscription.res.SubscriptionStartResponse;

/** 구독 조회와 상태 변경을 담당한다. 외부 결제 API는 호출하지 않는다. */
@Service
@RequiredArgsConstructor
public class SubscriptionTransactionService {

  private final OrganizationRepository organizationRepository;
  private final SubscriptionRepository subscriptionRepository;
  private final PaymentMethodRepository paymentMethodRepository;
  private final MembershipPassRepository membershipPassRepository;
  private final PaymentRepository paymentRepository;
  private final MembershipPassExpirationService membershipPassExpirationService;
  private final MembershipPassService membershipPassService;
  private final PaymentMethodService paymentMethodService;
  private final ImmediatePaymentService immediatePaymentService;
  private final PaymentScheduleService paymentScheduleService;

  @Transactional(readOnly = true)
  public SubscriptionPaymentPreviewResponse getPaymentPreview(
      Long loginOrganizationId,
      SubscriptionPlan requestedPlan,
      LocalDateTime now
  ) {
    if (requestedPlan == null) {
      throw new ApplicationException(ErrorCode.INVALID_SUBSCRIPTION_PLAN);
    }

    Organization organization = organizationRepository.findById(loginOrganizationId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_ORGANIZATION));

    Subscription subscription = subscriptionRepository.findByOrganization(organization)
        .filter(Subscription::isActive)
        .orElse(null);

    if (subscription != null) {
      throw new ApplicationException(ErrorCode.ALREADY_SUBSCRIPTION_STARTED);
    }

    MembershipPass lastPass = findLastPass(organization);

    if (lastPass != null && !lastPass.isOverDue(now)) {
      return SubscriptionPaymentPreviewResponse.deferred(requestedPlan, lastPass.getEndAt());
    }

    return SubscriptionPaymentPreviewResponse.immediate(requestedPlan, now);
  }

  @Transactional
  public SubscriptionStartResult prepareStart(
      Long organizationId,
      String paymentMethodId,
      SubscriptionPlan plan,
      LocalDateTime now
  ) {
    // 파라미터 검증
    if (plan == null) {
      throw new ApplicationException(ErrorCode.INVALID_SUBSCRIPTION_PLAN);
    }
    if (paymentMethodId == null || paymentMethodId.isBlank()) {
      throw new ApplicationException(ErrorCode.INVALID_VALUE_EXCEPTION, "결제 수단이 필요합니다.");
    }

    Organization organization = organizationRepository.findByIdForUpdate(organizationId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_ORGANIZATION));

    PaymentMethod paymentMethod = paymentMethodRepository
        .findByIdAndOrganization(paymentMethodId, organization)
        .orElseThrow(() -> new ApplicationException(
            ErrorCode.INVALID_VALUE_EXCEPTION,
            "결제 수단을 찾을 수 없습니다."
        ));

    paymentMethod.validateActive();

    Subscription subscription = subscriptionRepository.findByOrganization(organization)
        .orElse(null);

    // 구독 상태 검증
    if (subscription != null && subscription.isStartPending()) {
      throw new ApplicationException(ErrorCode.PAYMENT_CONFIRMATION_PENDING);
    }
    if (subscription != null && subscription.isActive()) {
      throw new ApplicationException(ErrorCode.ALREADY_SUBSCRIPTION_STARTED);
    }

    // 이전 예약의 취소가 확정될 때까지 새 결제나 예약을 준비하지 않는다.
    if (!paymentRepository.findWithLockByOrganizationAndStatusIn(
        organization,
        List.of(PaymentStatus.SCHEDULE_CANCEL_PENDING, PaymentStatus.SCHEDULE_CANCEL_UNKNOWN)
    ).isEmpty()) {
      throw new ApplicationException(ErrorCode.PAYMENT_CONFIRMATION_PENDING);
    }

    //-----

    // Lock 획득 후 최신 이용권을 직접 선택한다.
    MembershipPass lastPass = findLastPass(organization);

    boolean deferredStart = lastPass != null && lastPass.getEndAt().isAfter(now);
    // 만료된 멤버십 패스가 아직 활성화 중이라면 만료시킴
    if (lastPass != null && !deferredStart) {
      membershipPassExpirationService.processExpiredPass(organizationId, now);
    }

    // 즉시 결제와 예약 결제 모두 START_PENDING 구독을 준비한다.
    if (subscription == null) {
      subscription = subscriptionRepository.save(
          Subscription.prepareStart(organization, plan, paymentMethod, now)
      );
    } else {
      subscription.prepareRestart(organization, plan, paymentMethod);
    }

    // 예약 결제 플로우
    if (deferredStart) {
      lastPass.validateOwner(organization);
      return SubscriptionStartResult.forDeferredStart(
          SubscriptionStartResponse.from(subscription, lastPass),
          paymentScheduleService.prepareFirstBillingSchedule(subscription.getId(), lastPass.getEndAt())
      );
    }

    // 즉시 결제 플로우
    return SubscriptionStartResult.forImmediatePayment(
        subscription.getId(),
        immediatePaymentService.prepare(subscription.getId())
    );
  }

  @Transactional
  public SubscriptionStartResponse completeStart(
      String paymentId
  ) {
    Long organizationId = paymentRepository.findOrganizationIdByPaymentId(paymentId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.DO_NOT_GET_PAYMENT));
    Organization organization = organizationRepository.findByIdForUpdate(organizationId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_ORGANIZATION));
    Payment payment = paymentRepository.findWithLockById(paymentId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.DO_NOT_GET_PAYMENT));

    if (!payment.isSuccess()) {
      throw new ApplicationException(ErrorCode.PAYMENT_STATUS_TRANSITION_EXCEPTION);
    }

    Subscription subscription = subscriptionRepository.findByOrganization(organization)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_SUBSCRIPTION));

    subscription.validateOwner(organization);

    // 동일 결제의 완료 처리가 재시도된 경우 패스를 다시 생성하지 않는다.
    MembershipPass existingPass = membershipPassRepository.findByPayment(payment).orElse(null);
    if (existingPass != null) {
      return SubscriptionStartResponse.from(subscription, existingPass);
    }

    if (!subscription.isStartPending() || paymentRepository.findFirstByOrganizationOrderByCreatedAtDescIdDesc(organization)
        .filter(latest -> latest.getId().equals(paymentId)).isEmpty()) {
      throw new ApplicationException(ErrorCode.SUBSCRIPTION_STATUS_CONFLICT);
    }

    subscription.completeSuccessfulPayment(payment.getPaidAt());

    MembershipPass membershipPass =
        membershipPassService.generateSubscriptionMembershipPassWithPayment(
            organizationId,
            payment,
            subscription,
            LocalDateTime.now()
        );

    subscription.scheduleNextBillingAt(membershipPass.getEndAt());
    paymentMethodService.changeDefaultPaymentMethod(
        organizationId,
        subscription.getPaymentMethodOrThrow().getId()
    );
    return SubscriptionStartResponse.from(subscription, membershipPass);
  }

  @Transactional
  public PaymentScheduleCancellationPreparation prepareCancellation(Long organizationId, LocalDateTime now) {
    Organization organization = organizationRepository.findByIdForUpdate(organizationId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_ORGANIZATION));

    Subscription subscription = subscriptionRepository.findByOrganization(organization)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_ACTIVE_SUBSCRIPTION));

    subscription.validateOwner(organization);

    if (subscription.isStartPending()) {
      throw new ApplicationException(ErrorCode.PAYMENT_CONFIRMATION_PENDING);
    }

    LocalDateTime currentPassExpireAt = currentPassExpireAt(organization);

    List<Payment> schedulePayments = paymentRepository.findWithLockByOrganizationAndStatusIn(
        organization,
        List.of(
            PaymentStatus.SCHEDULE_PENDING,
            PaymentStatus.SCHEDULE_UNKNOWN,
            PaymentStatus.SCHEDULED,
            PaymentStatus.SCHEDULE_CANCEL_PENDING,
            PaymentStatus.SCHEDULE_CANCEL_UNKNOWN
        )
    );

    // 예약 생성 결과가 확정될 때까지 구독 상태를 유지하고 예약 재시도를 허용한다.
    if (schedulePayments.stream().anyMatch(payment ->
        payment.isSchedulePending() || payment.isScheduleUnknown())) {
      throw new ApplicationException(ErrorCode.PAYMENT_CONFIRMATION_PENDING);
    }

    if (schedulePayments.size() > 1) {
      throw new ApplicationException(ErrorCode.SUBSCRIPTION_STATUS_CONFLICT);
    }

    Payment schedulePayment = schedulePayments.isEmpty() ? null : schedulePayments.getFirst();

    if (!subscription.isCanceled()) {
      subscription.cancel(organization, now);
    }

    subscription.recordCancellationRequest(schedulePayment == null ? null : schedulePayment.getId(), now);

    if (schedulePayment == null) {
      return PaymentScheduleCancellationPreparation.notRequired(
          null,
          subscription.getId(),
          subscription.getStatus(),
          subscription.getCanceledAt(),
          currentPassExpireAt
      );
    }

    // 이미 예약 취소를 요청했다면 기존 상태를 유지하고 같은 Payment로 재시도한다.
    if (schedulePayment.isScheduled()) {
      schedulePayment.requestScheduleCancellation(now);
    }

    return PaymentScheduleCancellationPreparation.cancellationRequired(
        subscription,
        schedulePayment,
        currentPassExpireAt
    );
  }

  private LocalDateTime currentPassExpireAt(Organization organization) {
    MembershipPass membershipPass = membershipPassRepository
        .findFirstByOrganizationAndStatusOrderBySequenceDesc(
            organization,
            MembershipPassStatus.ACTIVE
        )
        .orElse(null);
    return membershipPass != null ? membershipPass.getEndAt() : null;
  }

  @Transactional
  public void cancelAfterPaymentFailure(Organization organization, LocalDateTime now) {
    Subscription subscription = subscriptionRepository.findByOrganization(organization)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_ACTIVE_SUBSCRIPTION));

    subscription.validateOwner(organization);
    if (!subscription.isActive()) {
      return;
    }
    subscription.cancel(organization, now);
  }

  @Transactional(readOnly = true)
  public SubscriptionStartResponse refreshStartResponse(SubscriptionStartResponse response) {
    Subscription subscription = subscriptionRepository.findById(response.subscriptionId())
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_SUBSCRIPTION));
    return new SubscriptionStartResponse(
        subscription.getId(), subscription.getPlan(), subscription.getStatus(),
        subscription.getNextBillingAt(), response.membershipPassId(),
        response.startAt(), response.expireAt()
    );
  }

  private MembershipPass findLastPass(Organization organization) {
    return membershipPassRepository
        .findFirstByOrganizationAndStatusOrderBySequenceDesc(organization, MembershipPassStatus.REGISTERED)
        .orElseGet(() -> membershipPassRepository
            .findFirstByOrganizationAndStatusOrderBySequenceAsc(organization, MembershipPassStatus.ACTIVE)
            .orElse(null));
  }
}
