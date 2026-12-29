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

    // 쿠폰 등록과 같은 Lock 을 사용한다. 이용권 선택부터 구독/결제 준비까지 유지한다.
    // 이 메서드가 반환되어 커밋된 뒤에만 외부 결제 API를 호출한다.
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

    // Lock 획득 후 최신 이용권을 직접 선택한다.
    MembershipPass lastPass = findLastPass(organization);

    // 이미 유효한 Membership Pass 가 있는 경우
    if (lastPass != null && lastPass.getEndAt().isAfter(now)) {
      return SubscriptionStartResult.forDeferredStart(
          startWithExistingPass(
              organization, lastPass, subscription, paymentMethod, plan, now
          )
      );
    }

    // Membership Pass 가 만료된 경우
    if (lastPass != null) {
      membershipPassExpirationService.processExpiredPass(organizationId, now);
    }

    // 유효한 구독 정보가 없는 경우
    if (subscription == null) {
      subscription = subscriptionRepository.save(
          Subscription.prepareStart(organization, plan, paymentMethod, now)
      );
    } else {
      subscription.prepareRestart(organization, plan, paymentMethod);
    }

    // REQUIRED 전파로 동일 트랜잭션에 참여한다. START_PENDING 구독과 PENDING 결제를 함께 커밋한다.
    return SubscriptionStartResult.forImmediatePayment(
        subscription.getId(),
        immediatePaymentService.prepare(subscription.getId())
    );
  }

  @Transactional
  public SubscriptionStartResponse completeStart(
      String paymentId
  ) {
    Payment payment = paymentRepository.findWithLockById(paymentId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.DO_NOT_GET_PAYMENT));

    if (!payment.isSuccess()) {
      throw new ApplicationException(ErrorCode.PAYMENT_STATUS_TRANSITION_EXCEPTION);
    }

    Subscription subscription = subscriptionRepository.findByOrganization(payment.getOrganization())
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_SUBSCRIPTION));

    subscription.validateOwner(payment.getOrganization());

    // 동일 결제의 완료 처리가 재시도된 경우 패스를 다시 생성하지 않는다.
    MembershipPass existingPass = membershipPassRepository.findByPayment(payment).orElse(null);
    if (existingPass != null) {
      return SubscriptionStartResponse.from(subscription, existingPass);
    }

    if (!subscription.isStartPending()) {
      throw new ApplicationException(ErrorCode.SUBSCRIPTION_STATUS_CONFLICT);
    }

    subscription.completeSuccessfulPayment(payment.getPaidAt());

    MembershipPass membershipPass =
        membershipPassService.generateSubscriptionMembershipPassWithPayment(
            payment.getOrganization().getId(),
            payment,
            subscription
        );

    subscription.scheduleNextBillingAt(membershipPass.getEndAt());
    return SubscriptionStartResponse.from(subscription, membershipPass);
  }

  @Transactional
  public void failStart(
      String paymentId
  ) {
    Payment payment = paymentRepository.findWithLockById(paymentId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.DO_NOT_GET_PAYMENT));

    if (!payment.isFailed()) {
      throw new ApplicationException(ErrorCode.PAYMENT_STATUS_TRANSITION_EXCEPTION);
    }

    Subscription subscription = subscriptionRepository.findByOrganization(payment.getOrganization())
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_SUBSCRIPTION));

    subscription.validateOwner(payment.getOrganization());
    if (subscription.isPaymentFailed()) {
      return;
    }
    subscription.failStart(payment.getFailedAt());
  }

  @Transactional
  public PaymentScheduleCancellationPreparation prepareCancellation(Long organizationId, LocalDateTime now) {
    Organization organization = organizationRepository.findByIdForUpdate(organizationId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_ORGANIZATION));

    Subscription subscription = subscriptionRepository.findByOrganization(organization)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_ACTIVE_SUBSCRIPTION));

    subscription.validateOwner(organization);

    LocalDateTime currentPassExpireAt = currentPassExpireAt(organization);

    // 이미 구독 취소 상태인 경우
    if (subscription.isCanceled()) {
      Payment existingCancellation = paymentRepository
          .findFirstByOrganizationAndStatusInOrderByCreatedAtDesc(
              organization,
              List.of(
                  PaymentStatus.SCHEDULE_CANCEL_PENDING,
                  PaymentStatus.SCHEDULE_CANCEL_UNKNOWN,
                  PaymentStatus.SCHEDULE_CANCELED
              )
          )
          .orElse(null);

      // 구독 취소 상태이고 예약 결제도 없는 경우
      if (existingCancellation == null || existingCancellation.isScheduleCanceled()) {
        return PaymentScheduleCancellationPreparation.notRequired(
            existingCancellation != null ? existingCancellation.getId() : null,
            subscription.getId(),
            subscription.getStatus(),
            subscription.getCanceledAt(),
            currentPassExpireAt
        );
      }

      // 구독 취소 상태이지만 예약 결제가 남아있는 경우
      return PaymentScheduleCancellationPreparation.cancellationRequired(
          subscription,
          existingCancellation,
          currentPassExpireAt
      );
    }

    // 구독 상태 변경
    subscription.cancel(organization, now);

    Payment pendingPayment = paymentRepository.findByOrganizationAndStatus(organization,
            PaymentStatus.SCHEDULED)
        .orElse(null);

    if (pendingPayment == null) {
      return PaymentScheduleCancellationPreparation.notRequired(
          null,
          subscription.getId(),
          subscription.getStatus(),
          subscription.getCanceledAt(),
          currentPassExpireAt
      );
    }

    pendingPayment.requestScheduleCancellation(now);

    return PaymentScheduleCancellationPreparation.cancellationRequired(
        subscription,
        pendingPayment,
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

  private MembershipPass findLastPass(Organization organization) {
    return membershipPassRepository
        .findFirstByOrganizationAndStatusOrderBySequenceDesc(organization, MembershipPassStatus.REGISTERED)
        .orElseGet(() -> membershipPassRepository
            .findFirstByOrganizationAndStatusOrderBySequenceAsc(organization, MembershipPassStatus.ACTIVE)
            .orElse(null));
  }

  // prepareStart()에서 검증한 값과 조직 잠금을 그대로 사용한다.
  private SubscriptionStartResponse startWithExistingPass(
      Organization organization,
      MembershipPass membershipPass,
      Subscription subscription,
      PaymentMethod paymentMethod,
      SubscriptionPlan plan,
      LocalDateTime now
  ) {
    membershipPass.validateOwner(organization);
    LocalDateTime nextBillingAt = membershipPass.getEndAt();

    if (subscription == null) {
      subscription = subscriptionRepository.save(Subscription.start(organization, plan, now));
    } else if (subscription.isPaused()) {
      subscription.restart(organization, plan, now, nextBillingAt);
    } else {
      throw new ApplicationException(ErrorCode.ALREADY_SUBSCRIPTION_STARTED);
    }

    paymentMethodService.changeDefaultPaymentMethod(organization.getId(), paymentMethod.getId());
    subscription.scheduleNextBillingAt(nextBillingAt);
    return SubscriptionStartResponse.from(subscription, membershipPass);
  }
}
