package retrivr.retrivrspring.application.service.admin.membership.subscription;

import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.application.service.admin.membership.pay.immediate.ImmediatePaymentService;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.PaymentScheduleService;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.res.PaymentSchedulePreparation;
import retrivr.retrivrspring.domain.entity.membership.enumerate.SubscriptionStatus;
import retrivr.retrivrspring.domain.entity.organization.Organization;
import retrivr.retrivrspring.global.error.ApplicationException;
import retrivr.retrivrspring.global.error.ErrorCode;
import retrivr.retrivrspring.presentation.admin.membership.subscription.res.SubscriptionStartResponse;

/** 일반 요청, 결제 복구, 웹훅에서 공유하는 결제 결과의 구독 상태 반영. */
@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class SubscriptionPaymentResultService {

  private final SubscriptionTransactionService transactionService;
  private final ImmediatePaymentService immediatePaymentService;
  private final PaymentScheduleService paymentScheduleService;

  // 일반 구독 시작과 결제 복구 작업이 같은 완료/보상/예약 흐름을 사용한다.
  public SubscriptionStartResponse completeStartAfterPayment(String paymentId) {
    SubscriptionStartResponse response;
    try {
      response = transactionService.completeStart(paymentId);
    } catch (RuntimeException exception) {
      // 활성화 트랜잭션의 롤백 후 보상 필요 상태를 독립적으로 커밋한다.
      if (immediatePaymentService.requireCompensation(paymentId, exception.getMessage())) {
        log.error("결제 성공 후 구독 활성화 실패. paymentId={}", paymentId, exception);
        throw new ApplicationException(
            ErrorCode.SUBSCRIPTION_ACTIVATION_FAILED,
            "결제는 완료되었지만 구독 활성화에 실패하여 환불 처리가 필요합니다."
        );
      }
      // 다른 트랜잭션에서 이미 완료했다면 기존 이용권으로 응답을 다시 조회한다.
      response = transactionService.completeStart(paymentId);
    }
    if (response.status() == SubscriptionStatus.ACTIVE) {
      try {
        PaymentSchedulePreparation preparation =
            paymentScheduleService.prepareNextBillingSchedule(response.subscriptionId());
        paymentScheduleService.requestWithPreparedSchedule(preparation);
      } catch (RuntimeException exception) {
        log.error("다음 결제 예약 요청 실패. subscriptionId={}", response.subscriptionId(), exception);
      }
    }
    return transactionService.refreshStartResponse(response);
  }

  // 웹훅에서 Payment 실패를 기록하는 트랜잭션에 참여한다.
  @Transactional(propagation = Propagation.REQUIRED)
  public void cancelAfterPaymentFailure(Organization organization, LocalDateTime now) {
    transactionService.cancelAfterPaymentFailure(organization, now);
  }
}
