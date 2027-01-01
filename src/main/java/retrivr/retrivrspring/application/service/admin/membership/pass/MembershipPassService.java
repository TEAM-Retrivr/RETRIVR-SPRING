package retrivr.retrivrspring.application.service.admin.membership.pass;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.application.vo.DefaultNormalizedCursorPageSearchSize;
import retrivr.retrivrspring.domain.entity.membership.CouponRegistration;
import retrivr.retrivrspring.domain.entity.membership.MembershipPass;
import retrivr.retrivrspring.domain.entity.membership.Payment;
import retrivr.retrivrspring.domain.entity.membership.Subscription;
import retrivr.retrivrspring.domain.entity.membership.enumerate.MembershipLevel;
import retrivr.retrivrspring.domain.entity.membership.enumerate.MembershipPassStatus;
import retrivr.retrivrspring.domain.entity.membership.enumerate.MembershipPassType;
import retrivr.retrivrspring.domain.entity.membership.enumerate.SubscriptionConfirmationStatus;
import retrivr.retrivrspring.domain.entity.organization.Organization;
import retrivr.retrivrspring.domain.repository.membership.pass.MembershipPassRepository;
import retrivr.retrivrspring.domain.repository.membership.payment.PaymentRepository;
import retrivr.retrivrspring.domain.repository.membership.subscription.SubscriptionRepository;
import retrivr.retrivrspring.domain.repository.organization.OrganizationRepository;
import retrivr.retrivrspring.global.error.ApplicationException;
import retrivr.retrivrspring.global.error.ErrorCode;
import retrivr.retrivrspring.infrastructure.repository.membership.MembershipPassSearchRepository;
import retrivr.retrivrspring.presentation.admin.membership.pass.res.CouponMembershipPassListResponse;
import retrivr.retrivrspring.presentation.admin.membership.pass.res.CurrentSubscriptionMembershipPassResponse;
import retrivr.retrivrspring.presentation.admin.membership.pass.res.MembershipPassHistoryResponse;
import retrivr.retrivrspring.presentation.admin.membership.pass.res.MembershipStatusSummaryResponse;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MembershipPassService {

  private final OrganizationRepository organizationRepository;
  private final MembershipPassRepository membershipPassRepository;
  private final MembershipPassSearchRepository membershipPassSearchRepository;
  private final SubscriptionRepository subscriptionRepository;
  private final PaymentRepository paymentRepository;

  @Transactional
  public MembershipPass generateCouponMembershipPass(
      Long loginOrganizationId,
      CouponRegistration couponRegistration,
      LocalDateTime now
  ) {
    Organization organization = organizationRepository.findById(loginOrganizationId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_ORGANIZATION));

    couponRegistration.validateOwner(organization);

    MembershipPass lastPass = membershipPassRepository.findFirstByOrganizationOrderBySequenceDesc(
            organization)
        .orElse(null);

    LocalDateTime startAt;
    long sequence;
    if (lastPass == null) {
      startAt = now;
      sequence = 1L;
    } else {
      startAt = lastPass.getEndAt().isBefore(now)
          ? now
          : lastPass.getEndAt();

      sequence = lastPass.getSequence() + 1;
    }

    MembershipPass pass = MembershipPass.createCouponPass(
        organization,
        MembershipLevel.PREMIUM,
        couponRegistration,
        startAt,
        couponRegistration.getCoupon().getDurationDays(),
        sequence
    );

    if (pass.isActivable(now)) {
      pass.activate(now);
    }

    try {
      return membershipPassRepository.saveAndFlush(pass);
    } catch (DataIntegrityViolationException e) {
      throw new ApplicationException(ErrorCode.MEMBERSHIP_PASS_CONFLICT);
    }
  }

  //generateSubscriptionMembershipPassWithPayment 로 통합됨
  @Deprecated
  @Transactional
  public MembershipPass generateSubscriptionMembershipPass(Long loginOrganizationId,
      Subscription subscription, Payment payment) {
    LocalDateTime now = LocalDateTime.now();

    Organization organization = organizationRepository.findById(loginOrganizationId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_ORGANIZATION));

    subscription.validateOwner(organization);

    MembershipPass lastPass = membershipPassRepository.findFirstByOrganizationOrderBySequenceDesc(
            organization)
        .orElse(null);

    LocalDateTime startAt;
    long sequence;
    if (lastPass == null) {
      startAt = now;
      sequence = 1L;
    } else {
      startAt = lastPass.getEndAt().isBefore(now)
          ? now
          : lastPass.getEndAt();

      sequence = lastPass.getSequence() + 1;
    }

    MembershipPass pass = MembershipPass.createSubscriptionPass(
        organization,
        MembershipLevel.PREMIUM,
        subscription,
        startAt,
        subscription.getDurationDays(),
        sequence,
        payment
    );

    if (pass.isActivable(now)) {
      pass.activate(now);
    }

    try {
      return membershipPassRepository.saveAndFlush(pass);
    } catch (DataIntegrityViolationException e) {
      throw new ApplicationException(ErrorCode.MEMBERSHIP_PASS_CONFLICT);
    }
  }

  @Transactional
  public MembershipPass generateSubscriptionMembershipPassWithPayment(
      Long loginOrganizationId,
      Payment payment,
      Subscription subscription,
      LocalDateTime now
  ) {
    Organization organization = organizationRepository.findById(loginOrganizationId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_ORGANIZATION));

    subscription.validateOwner(organization);
    payment.validateOwner(organization);

    MembershipPass lastPass = membershipPassRepository.findFirstByOrganizationOrderBySequenceDesc(
            organization)
        .orElse(null);

    LocalDateTime startAt;
    long sequence;
    if (lastPass == null) {
      startAt = now;
      sequence = 1L;
    } else {
      startAt = lastPass.getEndAt().isBefore(now)
          ? now
          : lastPass.getEndAt();

      sequence = lastPass.getSequence() + 1;
    }

    MembershipPass pass = MembershipPass.createSubscriptionPass(
        organization,
        MembershipLevel.PREMIUM,
        subscription,
        startAt,
        payment.getPlan().getDuration(),
        sequence,
        payment
    );

    if (pass.isActivable(now)) {
      pass.activate(now);
    }

    try {
      return membershipPassRepository.saveAndFlush(pass);
    } catch (DataIntegrityViolationException e) {
      throw new ApplicationException(ErrorCode.MEMBERSHIP_PASS_CONFLICT);
    }
  }

  // 이용권이 없어도 구독 시작/해지 요청의 상태를 동일한 DB 스냅샷에서 조회한다.
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public MembershipStatusSummaryResponse getMembershipStatusSummary(Long organizationId) {
    Organization organization = organizationRepository.findById(organizationId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_ORGANIZATION));

    MembershipPass membershipPass = membershipPassRepository.findFirstByOrganizationAndStatusOrderBySequenceDesc(
            organization, MembershipPassStatus.ACTIVE)
        .orElse(null);
    Subscription subscription = subscriptionRepository.findByOrganization(organization).orElse(null);

    MembershipStatusSummaryResponse summary;
    if (membershipPass == null) {
      summary = MembershipStatusSummaryResponse.freePlan();
    } else if (membershipPass.isSubscriptionPass()) {
      summary = MembershipStatusSummaryResponse.subscribedPlan(membershipPass);
    } else if (subscription == null) {
      summary = MembershipStatusSummaryResponse.couponPlanWithoutSubscription(membershipPass);
    } else {
      summary = MembershipStatusSummaryResponse.couponPlanWithSubscription(membershipPass, subscription);
    }

    if (subscription == null) {
      return summary;
    }
    return summary.withConfirmationStatuses(
        subscription.getPaymentConfirmationStatus(),
        getCancellationStatus(organization, subscription)
    );
  }

  private SubscriptionConfirmationStatus getCancellationStatus(Organization organization, Subscription subscription) {
    if (subscription.getCancellationRequestedAt() == null) {
      return null;
    }
    if (subscription.getCancellationPaymentId() == null) {
      // 해지 준비 시 취소해야 할 예약 결제가 없었다.
      return SubscriptionConfirmationStatus.SUCCEEDED;
    }
    // 요청 당시 선택된 결제만 조회한다. 갱신·쿠폰 등 다른 결제의 상태는 해지 결과가 아니다.
    return paymentRepository.findByIdAndOrganization(subscription.getCancellationPaymentId(), organization)
        .map(payment -> switch (payment.getStatus()) {
          // 예약 취소가 확정되거나, 이미 실행된 결제가 실패/환불되어 더 이상 청구가 남지 않았다.
          case SCHEDULE_CANCELED, FAILED, REFUNDED -> SubscriptionConfirmationStatus.SUCCEEDED;
          // 취소 중 결제가 완료되어 이용권이 제공됐거나, 보상 환불이 실패했다.
          case SUCCESS, REFUND_FAILED -> SubscriptionConfirmationStatus.FAILED;
          // PG 확인/환불 처리 중 또는 예상하지 못한 미확정 상태는 성공으로 표시하지 않는다.
          default -> SubscriptionConfirmationStatus.PENDING;
        })
        .orElse(SubscriptionConfirmationStatus.PENDING);
  }

  public MembershipLevel getMembershipLevel(Long organizationId) {
    Organization organization = organizationRepository.findById(organizationId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_ORGANIZATION));

    MembershipPass membershipPass = membershipPassRepository.findFirstByOrganizationAndStatusOrderBySequenceDesc(
            organization, MembershipPassStatus.ACTIVE)
        .orElse(null);

    if (membershipPass != null) {
      return MembershipLevel.PREMIUM;
    }

    return MembershipLevel.FREE;
  }

  public CurrentSubscriptionMembershipPassResponse getCurrentSubscriptionMembershipPass(Long organizationId) {
    Organization organization = organizationRepository.findById(organizationId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_ORGANIZATION));

    MembershipPass membershipPass = membershipPassRepository.findFirstByOrganizationAndStatusAndSourceTypeOrderBySequenceAsc(
        organization, MembershipPassStatus.ACTIVE, MembershipPassType.SUBSCRIPTION
    ).orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_ACTIVE_PASS));

    return CurrentSubscriptionMembershipPassResponse.of(
        membershipPass.getSubscriptionOrThrow(),
        membershipPass
    );
  }

  public CouponMembershipPassListResponse getCouponMembershipPasses(Long organizationId) {
    Organization organization = organizationRepository.findById(organizationId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_ORGANIZATION));

    List<MembershipPass> membershipPassList = membershipPassRepository.findAllByOrganizationAndSourceTypeAndStatusIsNotOrderBySequenceAsc(
        organization,
        MembershipPassType.COUPON,
        MembershipPassStatus.EXPIRED
    );

    return CouponMembershipPassListResponse.from(
        membershipPassList
    );
  }

  public MembershipPassHistoryResponse getMembershipPassHistory(Long organizationId, Long cursor, Integer limit, LocalDate start, LocalDate end) {
    Organization organization = organizationRepository.findById(organizationId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_ORGANIZATION));

    DefaultNormalizedCursorPageSearchSize normalizedSize = DefaultNormalizedCursorPageSearchSize.of(
        limit);


    LocalDateTime startAt =
        start != null ? start.atStartOfDay() : null;

    LocalDateTime endAt =
        end != null ? end.plusDays(1).atStartOfDay() : null;

    List<MembershipPass> passes =
        membershipPassSearchRepository
            .findMembershipPassHistory(
                organization,
                cursor,
                startAt,
                endAt,
                PageRequest.of(0, normalizedSize.sizePlusOne())
            );

    boolean hasNext = passes.size() > normalizedSize.size();

    List<MembershipPass> page = hasNext
        ? passes.subList(0, normalizedSize.size())
        : passes;

    Long nextCursor = hasNext && !page.isEmpty()
        ? page.getLast().getSequence()
        : null;

    return MembershipPassHistoryResponse.from(
        page,
        nextCursor
    );
  }
}
