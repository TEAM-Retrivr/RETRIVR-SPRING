package retrivr.retrivrspring.application.service.admin.membership.subscription;

import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.application.service.admin.membership.pass.MembershipPassExpirationService;
import retrivr.retrivrspring.application.service.admin.membership.pay.immediate.ImmediatePaymentTransactionService;
import retrivr.retrivrspring.domain.entity.membership.MembershipPass;
import retrivr.retrivrspring.domain.entity.membership.PaymentMethod;
import retrivr.retrivrspring.domain.entity.membership.Subscription;
import retrivr.retrivrspring.domain.entity.membership.enumerate.SubscriptionPlan;
import retrivr.retrivrspring.domain.entity.membership.enumerate.MembershipPassStatus;
import retrivr.retrivrspring.domain.entity.organization.Organization;
import retrivr.retrivrspring.domain.repository.membership.payment.PaymentMethodRepository;
import retrivr.retrivrspring.domain.repository.membership.pass.MembershipPassRepository;
import retrivr.retrivrspring.domain.repository.membership.subscription.SubscriptionRepository;
import retrivr.retrivrspring.domain.repository.organization.OrganizationRepository;
import retrivr.retrivrspring.global.error.ApplicationException;
import retrivr.retrivrspring.global.error.ErrorCode;
import retrivr.retrivrspring.presentation.admin.membership.subscription.req.SubscriptionStartRequest;

@Service
@RequiredArgsConstructor
@Slf4j
public class SubscriptionStartTransactionService {

  private final OrganizationRepository organizationRepository;
  private final SubscriptionRepository subscriptionRepository;
  private final PaymentMethodRepository paymentMethodRepository;
  private final MembershipPassRepository membershipPassRepository;
  private final MembershipPassExpirationService membershipPassExpirationService;
  private final ScheduledSubscriptionStartService scheduledStartService;
  private final ImmediatePaymentTransactionService immediatePaymentTransactionService;

  @Transactional
  public SubscriptionStartResult prepareStart(
      Long organizationId,
      String paymentMethodId,
      SubscriptionPlan plan,
      LocalDateTime now
  ) {
    if (plan == null) {
      throw new ApplicationException(ErrorCode.INVALID_SUBSCRIPTION_PLAN);
    }
    if (paymentMethodId == null || paymentMethodId.isBlank()) {
      throw new ApplicationException(ErrorCode.INVALID_VALUE_EXCEPTION, "결제 수단이 필요합니다.");
    }

    // 쿠폰 등록과 같은 조직 잠금을 사용한다. 이용권 선택부터 구독/결제 준비까지 유지한다.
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

    if (subscription != null && subscription.isStartPending()) {
      throw new ApplicationException(ErrorCode.PAYMENT_CONFIRMATION_PENDING);
    }
    if (subscription != null && subscription.isActive()) {
      throw new ApplicationException(ErrorCode.ALREADY_SUBSCRIPTION_STARTED);
    }

    // 잠금 전에 읽은 이용권 ID를 전달받지 않고, 잠금 획득 후 최신 이용권을 직접 선택한다.
    MembershipPass lastPass = membershipPassRepository
        .findFirstByOrganizationAndStatusOrderBySequenceDesc(
            organization, MembershipPassStatus.REGISTERED
        )
        .orElseGet(() -> membershipPassRepository
            .findFirstByOrganizationAndStatusOrderBySequenceAsc(
                organization, MembershipPassStatus.ACTIVE
            )
            .orElse(null));

    if (lastPass != null && lastPass.getEndAt().isAfter(now)) {
      log.info("기존 이용권 종료 후 결제로 분기. organizationId={}, membershipPassId={}, nextBillingAt={}",
          organizationId, lastPass.getId(), lastPass.getEndAt());
      // 같은 트랜잭션에서 구독을 활성화하므로 이용권 선택과 다음 결제일 설정 사이에 틈이 없다.
      return SubscriptionStartResult.forDeferredStart(scheduledStartService.start(
          organization, lastPass, new SubscriptionStartRequest(plan, paymentMethodId), now
      ));
    }

    if (lastPass != null) {
      log.info("구독 시작 전 만료 이용권 정리. organizationId={}, membershipPassId={}",
          organizationId, lastPass.getId());
      membershipPassExpirationService.processExpiredPass(organizationId, now);
    }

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
        immediatePaymentTransactionService.prepare(subscription.getId())
    );
  }
}
