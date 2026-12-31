package retrivr.retrivrspring.application.service.admin.membership.pass;

import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.application.event.ScheduledPaymentReconcileRequestedEvent;
import retrivr.retrivrspring.domain.entity.membership.MembershipPass;
import retrivr.retrivrspring.domain.entity.membership.Payment;
import retrivr.retrivrspring.domain.entity.membership.Subscription;
import retrivr.retrivrspring.domain.entity.membership.enumerate.MembershipPassStatus;
import retrivr.retrivrspring.domain.entity.membership.enumerate.PaymentStatus;
import retrivr.retrivrspring.domain.entity.organization.Organization;
import retrivr.retrivrspring.domain.repository.membership.pass.MembershipPassRepository;
import retrivr.retrivrspring.domain.repository.membership.payment.PaymentRepository;
import retrivr.retrivrspring.domain.repository.membership.subscription.SubscriptionRepository;
import retrivr.retrivrspring.domain.repository.organization.OrganizationRepository;
import retrivr.retrivrspring.global.error.ApplicationException;
import retrivr.retrivrspring.global.error.ErrorCode;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MembershipPassExpirationService {

  private final MembershipPassRepository membershipPassRepository;
  private final SubscriptionRepository subscriptionRepository;
  private final OrganizationRepository organizationRepository;
  private final PaymentRepository paymentRepository;
  private final MembershipPassService membershipPassService;
  private final ApplicationEventPublisher eventPublisher;

  @Transactional
  public boolean processExpiredPass(Long organizationId, LocalDateTime now) {
    return processExpiredPass(organizationId, now, true);
  }

  @Transactional
  public boolean processExpiredPassWithoutPaymentReconciliation(
      Long organizationId,
      LocalDateTime now
  ) {
    return processExpiredPass(organizationId, now, false);
  }

  private boolean processExpiredPass(
      Long organizationId,
      LocalDateTime now,
      boolean paymentReconciliationRequired
  ) {
    Organization lockedOrganization = organizationRepository.findByIdForUpdate(organizationId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_ORGANIZATION));

    List<MembershipPass> passes = membershipPassRepository
        .findAllByOrganizationAndStatusInOrderBySequenceAsc(
            lockedOrganization,
            List.of(MembershipPassStatus.ACTIVE, MembershipPassStatus.REGISTERED)
        );

    boolean expiredAny = false;
    for (MembershipPass pass : passes) {
      if (pass.isOverDue(now)) {
        pass.expire(now);
        expiredAny = true;
      }
    }

    // 유효한 활성 이용권이 있는 동안에는 다른 이용권을 중복 활성화하지 않는다.
    if (passes.stream().anyMatch(MembershipPass::isActive)) {
      return expiredAny;
    }

    MembershipPass nextPass = passes.stream()
        .filter(pass -> pass.isActivable(now))
        .findFirst()
        .orElse(null);

    if (nextPass != null) {
      nextPass.activate(now);
      return true;
    }

    // 아직 시작하지 않은 등록 이용권이 있으면 시작 시각까지 대기한다.
    if (expiredAny && paymentReconciliationRequired && passes.stream()
        .noneMatch(pass -> pass.getStatus() == MembershipPassStatus.REGISTERED)) {
      // 예약 결제 건에 대한 검증 및 다음 패스 제작
      paymentRepository.findByOrganizationAndStatus(lockedOrganization, PaymentStatus.SCHEDULED)
          .ifPresent(
              pendingPayment -> eventPublisher.publishEvent(
                  new ScheduledPaymentReconcileRequestedEvent(pendingPayment.getId())
              )
          );
    }
    return expiredAny;
  }

  @Transactional
  public Subscription processExpireCurrentPassWhenPaymentSuccess(Organization organization, Payment payment, LocalDateTime now) {
    // 만료 스케줄러가 이미 이용권을 만료했더라도 확인된 결제의 이용권 생성을 진행한다.
    processExpiredPass(organization.getId(), now, false);

    Subscription subscription = subscriptionRepository.findByOrganization(organization)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_SUBSCRIPTION));

    MembershipPass membershipPass = membershipPassService.generateSubscriptionMembershipPassWithPayment(
        organization.getId(),
        payment,
        subscription,
        now
    );

    subscription.scheduleNextBillingAt(membershipPass.getEndAt());
    return subscription;
  }
}
