package retrivr.retrivrspring.application.service.admin.membership.subscription;

import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.application.service.admin.membership.pay.immediate.ImmediatePaymentPreparation;
import retrivr.retrivrspring.application.service.admin.membership.pay.portone.PortOnePaymentService;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.BillingScheduleCancellationService;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.BillingScheduleRequestService;
import retrivr.retrivrspring.domain.entity.membership.MembershipPass;
import retrivr.retrivrspring.domain.entity.membership.Payment;
import retrivr.retrivrspring.domain.entity.membership.Subscription;
import retrivr.retrivrspring.domain.entity.membership.enumerate.MembershipPassStatus;
import retrivr.retrivrspring.domain.entity.membership.enumerate.SubscriptionPlan;
import retrivr.retrivrspring.domain.entity.organization.Organization;
import retrivr.retrivrspring.domain.repository.membership.pass.MembershipPassRepository;
import retrivr.retrivrspring.domain.repository.membership.subscription.SubscriptionRepository;
import retrivr.retrivrspring.domain.repository.organization.OrganizationRepository;
import retrivr.retrivrspring.global.error.ApplicationException;
import retrivr.retrivrspring.global.error.ErrorCode;
import retrivr.retrivrspring.presentation.admin.membership.subscription.req.SubscriptionPlanChangeRequest;
import retrivr.retrivrspring.presentation.admin.membership.subscription.req.SubscriptionStartRequest;
import retrivr.retrivrspring.presentation.admin.membership.subscription.res.SubscriptionCancelResponse;
import retrivr.retrivrspring.presentation.admin.membership.subscription.res.SubscriptionPlanChangeResponse;
import retrivr.retrivrspring.presentation.admin.membership.subscription.res.SubscriptionPaymentPreviewResponse;
import retrivr.retrivrspring.presentation.admin.membership.subscription.res.SubscriptionStartResponse;

@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SubscriptionService {

  private final OrganizationRepository organizationRepository;
  private final SubscriptionRepository subscriptionRepository;
  private final MembershipPassRepository membershipPassRepository;
  private final PortOnePaymentService paymentService;
  private final BillingScheduleRequestService billingScheduleRequestService;
  private final SubscriptionStartTransactionService startTransactionService;
  private final SubscriptionStartCompletionService startCompletionService;
  private final SubscriptionCancellationTransactionService cancellationTransactionService;
  private final BillingScheduleCancellationService billingScheduleCancellationService;
  private final SubscriptionPlanChangeTransactionService planChangeTransactionService;

  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  public SubscriptionPaymentPreviewResponse getSubscriptionPaymentPreview(
      Long loginOrganizationId,
      SubscriptionPlan requestedPlan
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

    LocalDateTime now = LocalDateTime.now();
    MembershipPass lastPass = membershipPassRepository
        .findFirstByOrganizationAndStatusOrderBySequenceDesc(
            organization,
            MembershipPassStatus.REGISTERED
        )
        .orElseGet(() -> membershipPassRepository
            .findFirstByOrganizationAndStatusOrderBySequenceAsc(
                organization,
                MembershipPassStatus.ACTIVE
            )
            .orElse(null));

    if (lastPass != null && !lastPass.isOverDue(now)) {
      return SubscriptionPaymentPreviewResponse.deferred(requestedPlan, lastPass.getEndAt());
    }

    return SubscriptionPaymentPreviewResponse.immediate(requestedPlan, now);
  }

  // 전체 흐름에는 트랜잭션을 열지 않는다. DB 준비/결과/완료 처리는 각 서비스에서 커밋한다.
  // 결제 API 호출 중에는 조직 잠금을 유지하지 않고, 이후 예외로 이미 저장한 결과를 되돌리지 않는다.
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  public SubscriptionStartResponse startSubscription(
      Long loginOrganizationId,
      SubscriptionStartRequest request
  ) {
    LocalDateTime now = LocalDateTime.now();
    SubscriptionStartResult startResult = prepareSubscriptionStart(loginOrganizationId, request, now);

    if (startResult.isDeferredStart()) {
      return startWithDeferredPayment(loginOrganizationId, startResult.deferredStartResponse());
    }

    Payment payment = chargeImmediatePayment(loginOrganizationId, startResult, now);
    return completeSubscriptionStart(loginOrganizationId, startResult.subscriptionId(), payment);
  }

  // 구독 준비: 요청을 검증하고 조직 잠금 아래 결제 분기와 DB 준비를 완료한다.
  private SubscriptionStartResult prepareSubscriptionStart(
      Long organizationId,
      SubscriptionStartRequest request,
      LocalDateTime now
  ) {
    // 빌링키나 결제수단 상세 정보 대신 조직/구독/결제 ID로 처리 흐름을 추적한다.
    log.info("구독 시작 요청. organizationId={}, plan={}", organizationId, request.plan());
    if (request.plan() == null) {
      log.warn("구독 시작 거절: 플랜 누락. organizationId={}", organizationId);
      throw new ApplicationException(ErrorCode.INVALID_SUBSCRIPTION_PLAN);
    }

    // 별도 빈 호출이므로 prepareStart()의 트랜잭션은 반환 전에 커밋된다.
    return startTransactionService.prepareStart(
        organizationId,
        request.paymentMethodId(),
        request.plan(),
        now
    );
  }

  // 결제 연기: 기존 이용권을 유지하고 이용권 종료일의 첫 결제를 예약한다.
  private SubscriptionStartResponse startWithDeferredPayment(
      Long organizationId,
      SubscriptionStartResponse response
  ) {
    requestNextBillingSafely(response);
    // 예약 요청은 결과 미확정 상태로 끝날 수도 있으므로 예약 성공으로 기록하지 않는다.
    log.info("기존 이용권을 이용한 구독 시작 처리 반환. organizationId={}, subscriptionId={}, nextBillingAt={}",
        organizationId, response.subscriptionId(), response.nextBillingAt());
    return response;
  }

  // 즉시 결제: 실제 청구와 결과 검증을 수행하며 성공한 결제만 반환한다.
  private Payment chargeImmediatePayment(
      Long organizationId,
      SubscriptionStartResult startResult,
      LocalDateTime now
  ) {
    // prepareStart()의 트랜잭션이 커밋되어 START_PENDING 구독과 PENDING 결제가 조회 가능한 상태다.
    ImmediatePaymentPreparation paymentPreparation = startResult.immediatePaymentPreparation();
    log.info("구독 즉시 결제 요청. organizationId={}, subscriptionId={}, paymentId={}",
        organizationId, startResult.subscriptionId(), paymentPreparation.paymentId());
    // PortOne에 청구한 뒤 동일 결제 ID의 결과를 조회해 성공/실패/미확정을 판정한다.
    Payment payment = paymentService.charge(paymentPreparation, now);

    if (payment.isUnknown()) {
      // 타임아웃 등으로 실제 청구 여부를 확정할 수 없다. 결제 실패로 간주하지 않는다.
      log.warn("구독 결제 결과 확인 대기. organizationId={}, subscriptionId={}, paymentId={}",
          organizationId, startResult.subscriptionId(), payment.getId());
      throw new ApplicationException(ErrorCode.PAYMENT_CONFIRMATION_PENDING);
    }
    if (!payment.isSuccess()) {
      log.warn("구독 즉시 결제 실패. organizationId={}, subscriptionId={}, paymentId={}",
          organizationId, startResult.subscriptionId(), payment.getId());
      startCompletionService.failImmediatePayment(payment.getId());
      throw new ApplicationException(ErrorCode.PAYMENT_FAILED);
    }

    log.info("구독 즉시 결제 성공 확인. organizationId={}, subscriptionId={}, paymentId={}",
        organizationId, startResult.subscriptionId(), payment.getId());
    return payment;
  }

  // 결제 후 완료: 구독 활성화/이용권 생성을 마친 뒤 다음 정기결제를 요청한다.
  private SubscriptionStartResponse completeSubscriptionStart(
      Long organizationId,
      String subscriptionId,
      Payment payment
  ) {
    SubscriptionStartResponse response;
    try {
      // 구독을 ACTIVE로 전환하고 결제에 연결된 이용권을 생성한 뒤 다음 결제일을 설정한다.
      // 동일 결제로 이미 생성한 이용권이 있으면 기존 이용권을 반환한다.
      response = startCompletionService.completeImmediatePayment(payment.getId());
    } catch (RuntimeException exception) {
      log.error("결제 성공 후 구독 활성화 실패. organizationId={}, subscriptionId={}, paymentId={}",
          organizationId, subscriptionId, payment.getId(), exception);
      // 활성화 트랜잭션은 롤백된 상태다. 별도 트랜잭션으로 보상 필요 상태를 커밋한다.
      // 이 단계는 실제 환불 호출이 아니다.
      startCompletionService.requireCompensation(payment.getId(), exception.getMessage());
      throw new ApplicationException(
          ErrorCode.SUBSCRIPTION_ACTIVATION_FAILED,
          "결제는 완료되었지만 구독 활성화에 실패하여 환불 처리가 필요합니다."
      );
    }

    // 첫 결제 이후 이용권 종료일의 정기결제를 요청한다. 예외는 아래 보조 메서드에서 기록한다.
    requestNextBillingSafely(response);
    log.info("즉시 결제를 통한 구독 시작 처리 반환. organizationId={}, subscriptionId={}, membershipPassId={}, nextBillingAt={}",
        organizationId, response.subscriptionId(), response.membershipPassId(), response.nextBillingAt());
    return response;
  }

  private void requestNextBillingSafely(SubscriptionStartResponse response) {
    log.info("구독 시작 후 다음 결제 예약 요청. subscriptionId={}, nextBillingAt={}",
        response.subscriptionId(), response.nextBillingAt());
    requestBillingScheduleSafely(response.subscriptionId());
  }

  private void requestBillingScheduleSafely(String subscriptionId) {
    try {
      billingScheduleRequestService.request(subscriptionId);
    } catch (RuntimeException exception) {
      log.error(
          "다음 결제 예약 요청 실패. subscriptionId={}",
          subscriptionId,
          exception
      );
    }
  }

  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  public SubscriptionCancelResponse cancelSubscription(Long loginOrganizationId) {
    BillingScheduleCancellationPreparation preparation =
        cancellationTransactionService.prepare(
            loginOrganizationId,
            LocalDateTime.now()
        );

    billingScheduleCancellationService.cancel(preparation);

    return new SubscriptionCancelResponse(
        preparation.subscriptionId(),
        preparation.subscriptionStatus(),
        preparation.canceledAt(),
        preparation.currentPassExpireAt()
    );
  }

  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  public SubscriptionPlanChangeResponse changeSubscriptionPlan(
      Long loginOrganizationId,
      SubscriptionPlanChangeRequest request
  ) {
    SubscriptionPlanChangePreparation preparation =
        planChangeTransactionService.prepare(
            loginOrganizationId,
            request.plan(),
            LocalDateTime.now()
        );

    boolean previousScheduleCanceled = billingScheduleCancellationService.cancel(
        preparation.cancellation()
    );
    if (previousScheduleCanceled) {
      requestBillingScheduleSafely(preparation.subscriptionId());
    }

    return new SubscriptionPlanChangeResponse(
        preparation.subscriptionId(),
        preparation.plan(),
        preparation.nextBillingAt()
    );
  }

  @Transactional
  public void cancelSubscriptionWhenPaymentFail(Organization organization, LocalDateTime now) {
    Subscription subscription = subscriptionRepository.findByOrganization(organization)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_ACTIVE_SUBSCRIPTION));

    subscription.validateOwner(organization);
    if (!subscription.isActive()) {
      return;
    }
    subscription.cancel(organization, now);
  }
}
