package retrivr.retrivrspring.application.service.admin.membership.subscription;

import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.application.service.admin.membership.pay.immediate.ImmediatePaymentService;
import retrivr.retrivrspring.application.service.admin.membership.pay.immediate.res.ImmediatePaymentPreparation;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.PaymentScheduleService;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.res.PaymentScheduleCancellationPreparation;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.res.PaymentScheduleCancellationResult;
import retrivr.retrivrspring.application.service.admin.membership.subscription.res.SubscriptionStartResult;
import retrivr.retrivrspring.domain.entity.membership.Payment;
import retrivr.retrivrspring.domain.entity.membership.enumerate.SubscriptionPlan;
import retrivr.retrivrspring.domain.entity.membership.enumerate.SubscriptionStatus;
import retrivr.retrivrspring.global.error.ApplicationException;
import retrivr.retrivrspring.global.error.ErrorCode;
import retrivr.retrivrspring.presentation.admin.membership.subscription.req.SubscriptionStartRequest;
import retrivr.retrivrspring.presentation.admin.membership.subscription.res.SubscriptionCancelResponse;
import retrivr.retrivrspring.presentation.admin.membership.subscription.res.SubscriptionPaymentPreviewResponse;
import retrivr.retrivrspring.presentation.admin.membership.subscription.res.SubscriptionStartResponse;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class SubscriptionService {

  private final SubscriptionTransactionService transactionService;
  private final ImmediatePaymentService immediatePaymentService;
  private final PaymentScheduleService paymentScheduleService;
  private final SubscriptionPaymentResultService paymentResultService;

  public SubscriptionPaymentPreviewResponse getSubscriptionPaymentPreview(
      Long loginOrganizationId,
      SubscriptionPlan requestedPlan
  ) {
    return transactionService.getPaymentPreview(loginOrganizationId, requestedPlan, LocalDateTime.now());
  }

  // NOT_SUPPORTED 를 통해 트랜잭션을 열지 않는다.
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  public SubscriptionStartResponse startSubscription(
      Long loginOrganizationId,
      SubscriptionStartRequest request
  ) {
    LocalDateTime now = LocalDateTime.now();
    // 구독 준비
    SubscriptionStartResult startResult = prepareSubscriptionStart(loginOrganizationId, request, now);

    // 결제 예약 (이미 유효한 멤버십이 존재)
    if (startResult.isDeferredStart()) {
      return startWithDeferredPayment(startResult);
    }

    // 즉시 결제
    Payment payment = chargeImmediatePayment(startResult);

    // 결제 후 구독 활성화와 다음 결제 예약
    return paymentResultService.completeStartAfterPayment(payment.getId());
  }

  // 구독 준비: 결제 분기와 DB 준비를 완료한다.
  private SubscriptionStartResult prepareSubscriptionStart(
      Long organizationId,
      SubscriptionStartRequest request,
      LocalDateTime now
  ) {
    // 별도의 bean 호출이므로 prepareStart()의 트랜잭션은 반환 전에 커밋된다.
    return transactionService.prepareStart(
        organizationId,
        request.paymentMethodId(),
        request.plan(),
        now
    );
  }

  // 결제 연기: 기존 이용권을 유지하고 이용권 종료일의 첫 결제를 예약한다.
  private SubscriptionStartResponse startWithDeferredPayment(
      SubscriptionStartResult startResult
  ) {
    paymentScheduleService.requestWithPreparedSchedule(startResult.paymentSchedulePreparation());
    SubscriptionStartResponse response = transactionService.refreshStartResponse(
        startResult.deferredStartResponse()
    );
    // 예약 결과가 미확정이면 기존 Payment를 스케줄러가 복구하도록 유지한다.
    if (response.status() == SubscriptionStatus.START_PENDING) {
      throw new ApplicationException(ErrorCode.PAYMENT_CONFIRMATION_PENDING);
    }
    if (response.status() == SubscriptionStatus.CANCELED) {
      throw new ApplicationException(ErrorCode.PAYMENT_FAILED);
    }
    return response;
  }

  // 즉시 결제: 실제 청구와 결과 검증을 수행하며 성공한 결제만 반환한다.
  private Payment chargeImmediatePayment(
      SubscriptionStartResult startResult
  ) {
    // prepareStart()의 트랜잭션이 커밋되어 START_PENDING 구독과 PENDING 결제가 조회 가능한 상태다.
    ImmediatePaymentPreparation paymentPreparation = startResult.immediatePaymentPreparation();

    // PortOne에 청구한 뒤 동일 결제 ID의 결과를 조회해 성공/실패/미확정을 판정한다.
    Payment payment = immediatePaymentService.charge(paymentPreparation);

    if (payment.isUnknown()) {
      // 타임아웃 등으로 실제 청구 여부를 확정할 수 없다. 결제 실패로 간주하지 않는다.
      throw new ApplicationException(ErrorCode.PAYMENT_CONFIRMATION_PENDING);
    }
    if (payment.isFailed()) {
      throw new ApplicationException(ErrorCode.PAYMENT_FAILED);
    }
    if (!payment.isSuccess()) {
      throw new ApplicationException(ErrorCode.PAYMENT_STATUS_TRANSITION_EXCEPTION);
    }

    return payment;
  }

  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  public SubscriptionCancelResponse cancelSubscription(Long loginOrganizationId) {
    PaymentScheduleCancellationPreparation preparation =
        transactionService.prepareCancellation(
            loginOrganizationId,
            LocalDateTime.now()
        );

    PaymentScheduleCancellationResult result = paymentScheduleService.cancel(preparation);
    if (result == PaymentScheduleCancellationResult.UNKNOWN) {
      throw new ApplicationException(ErrorCode.PAYMENT_CONFIRMATION_PENDING);
    }

    return new SubscriptionCancelResponse(
        preparation.subscriptionId(),
        preparation.subscriptionStatus(),
        preparation.canceledAt(),
        preparation.currentPassExpireAt()
    );
  }
}
