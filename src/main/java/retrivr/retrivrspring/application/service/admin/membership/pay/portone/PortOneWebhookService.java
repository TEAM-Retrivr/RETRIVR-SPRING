package retrivr.retrivrspring.application.service.admin.membership.pay.portone;

import java.time.LocalDateTime;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.application.event.PaymentScheduleRequestedEvent;
import retrivr.retrivrspring.application.event.ScheduledPaymentFailEvent;
import retrivr.retrivrspring.application.event.ScheduledPaymentReconcileRequestedEvent;
import retrivr.retrivrspring.application.service.admin.membership.pass.MembershipPassExpirationService;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.PaymentScheduleTransactionService;
import retrivr.retrivrspring.application.service.admin.membership.subscription.SubscriptionPaymentResultService;
import retrivr.retrivrspring.domain.entity.membership.Payment;
import retrivr.retrivrspring.domain.entity.membership.Subscription;
import retrivr.retrivrspring.domain.repository.membership.payment.PaymentRepository;
import retrivr.retrivrspring.domain.repository.organization.OrganizationRepository;
import retrivr.retrivrspring.global.error.ApplicationException;
import retrivr.retrivrspring.global.error.ErrorCode;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOnePaymentResponse;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PortOneWebhookService {

  private final PaymentRepository paymentRepository;
  private final OrganizationRepository organizationRepository;
  private final PortOnePaymentService paymentService;
  private final MembershipPassExpirationService membershipPassExpirationService;
  private final SubscriptionPaymentResultService subscriptionPaymentResultService;
  private final PaymentScheduleTransactionService paymentScheduleTransactionService;
  private final ApplicationEventPublisher eventPublisher;

  @EventListener
  @Transactional
  public void handleScheduledPaymentReconcileRequested(
      ScheduledPaymentReconcileRequestedEvent event
  ) {
    handleScheduledPaymentSuccess(event.paymentId());
  }

  @EventListener
  @Transactional
  public void handleScheduledPaymentFail(
      ScheduledPaymentFailEvent event
  ) {
    handleSchedulePaymentFail(event.paymentId());
  }

  // 자동결제 완료 시
  @Transactional
  public void handleScheduledPaymentSuccess(String paymentId) {
    LocalDateTime now = LocalDateTime.now();

    // 스케쥴러에 의해 작업이 이루어졌는지 체크
    Optional<Payment> opPayment = findPaymentWithOrganizationLock(paymentId);

    if (opPayment.isEmpty()) {
      return;
    }
    Payment payment = opPayment.get();
    boolean cancellationInProgress = payment.isScheduleCancelPending()
        || payment.isScheduleCancelUnknown();
    if (!payment.isScheduled() && !cancellationInProgress) {
      return;
    }

    // 실제로 결제가 이루어졌는지 체크
    PortOnePaymentResponse portOnePaymentResponse = paymentService.getVerifiedPayment(paymentId,
        payment.getAmount());

    if (cancellationInProgress && !matchesScheduledPayment(payment, portOnePaymentResponse)) {
      paymentScheduleTransactionService.markCancellationUnknown(paymentId, "예약 취소 중 조회한 결제 정보가 일치하지 않습니다.");
      return;
    }

    if (portOnePaymentResponse.isFailed()) {
      handleSchedulePaymentFail(paymentId);
      return;
    }
    if (!portOnePaymentResponse.isPaid()) {
      return;
    }
    if (!cancellationInProgress && !matchesScheduledPayment(payment, portOnePaymentResponse)) {
      throw new ApplicationException(ErrorCode.PAYMENT_STATUS_TRANSITION_EXCEPTION);
    }
    if (!portOnePaymentResponse.hasConfirmedSuccessDetails()) {
      if (cancellationInProgress) {
        paymentScheduleTransactionService.markCancellationUnknown(paymentId, "PortOne 결제 성공 정보가 불완전합니다.");
        return;
      }
      throw new ApplicationException(ErrorCode.PAYMENT_STATUS_TRANSITION_EXCEPTION);
    }

    if (cancellationInProgress) {
      paymentScheduleTransactionService.completeCancellationPaidPayment(
          paymentId,
          portOnePaymentResponse.transactionId(),
          portOnePaymentResponse.pgTxId(),
          portOnePaymentResponse.paidAtLocal()
      );
      return;
    }

    // Payment 히스토리에 기록
    payment.scheduledPaymentSuccess(
        payment.getProvider(),
        portOnePaymentResponse.transactionId(),
        portOnePaymentResponse.pgTxId(),
        portOnePaymentResponse.paidAtLocal()
    );

    // 기존 멤버십 패스 만료 후 새로운 패스 생성
    Subscription subscription = membershipPassExpirationService.processExpireCurrentPassWhenPaymentSuccess(
        payment.getOrganization(),
        payment,
        now
    );

    eventPublisher.publishEvent(
        new PaymentScheduleRequestedEvent(
            subscription.getId(),
            subscription.getNextBillingAt()
        )
    );
  }

  @Transactional
  public void handleSchedulePaymentFail(String paymentId) {
    LocalDateTime now = LocalDateTime.now();
    Optional<Payment> opPayment = findPaymentWithOrganizationLock(paymentId);

    if (opPayment.isEmpty()) {
      return;
    }
    Payment payment = opPayment.get();
    boolean cancellationInProgress = payment.isScheduleCancelPending()
        || payment.isScheduleCancelUnknown();
    if (!payment.isScheduled() && !cancellationInProgress) {
      return;
    }

    // 실제로 결제가 이루어졌는지 체크
    PortOnePaymentResponse portOnePaymentResponse = paymentService.getVerifiedPayment(paymentId,
        payment.getAmount());

    if (!portOnePaymentResponse.isFailed()) {
      return;
    }

    if (!matchesScheduledPayment(payment, portOnePaymentResponse)) {
      if (cancellationInProgress) {
        paymentScheduleTransactionService.markCancellationUnknown(paymentId, "예약 취소 중 조회한 결제 정보가 일치하지 않습니다.");
        return;
      }
      throw new ApplicationException(ErrorCode.PAYMENT_STATUS_TRANSITION_EXCEPTION);
    }

    String failureCode = portOnePaymentResponse.failure() != null && portOnePaymentResponse.failure().pgCode() != null
        ? portOnePaymentResponse.failure().pgCode() : "PORTONE_SCHEDULED_PAYMENT_FAILED";
    String failureReason = portOnePaymentResponse.failure() != null && portOnePaymentResponse.failure().reason() != null
        ? portOnePaymentResponse.failure().reason() : "PortOne 예약 결제가 실패했습니다.";
    LocalDateTime failedAt = portOnePaymentResponse.failedAtLocalOrElse(now);

    if (cancellationInProgress) {
      paymentScheduleTransactionService.completeCancellationPaymentFailure(
          paymentId,
          failureCode,
          failureReason,
          failedAt
      );
      return;
    }

    payment.scheduledPaymentFail(
        payment.getProvider(),
        failureCode,
        failureReason,
        failedAt
    );

    membershipPassExpirationService.processExpiredPass(payment.getOrganization().getId(), now);

    subscriptionPaymentResultService.cancelAfterPaymentFailure(payment.getOrganization(), now);
  }

  private boolean matchesScheduledPayment(Payment payment, PortOnePaymentResponse response) {
    return BillingKeyPaymentVerifier.matchesSchedule(
        response, payment.getId(), payment.getAmount(), payment.getProvider(),
        payment.getBillingKeyFingerprint(), payment.getPortOneScheduleId()
    );
  }

  private Optional<Payment> findPaymentWithOrganizationLock(String paymentId) {
    Optional<Long> organizationId = paymentRepository.findOrganizationIdByPaymentId(paymentId);
    if (organizationId.isEmpty()) {
      return Optional.empty();
    }
    // 쿠폰 등록 및 구독 시작/해지와 동일한 순서로 조직을 먼저 잠근다.
    organizationRepository.findByIdForUpdate(organizationId.get())
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_ORGANIZATION));
    return paymentRepository.findWithLockById(paymentId);
  }
}
