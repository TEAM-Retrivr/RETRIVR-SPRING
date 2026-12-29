package retrivr.retrivrspring.application.service.admin.membership.subscription.res;

import retrivr.retrivrspring.application.service.admin.membership.pay.immediate.res.ImmediatePaymentPreparation;
import retrivr.retrivrspring.presentation.admin.membership.subscription.res.SubscriptionStartResponse;

/** 조직 잠금 안에서 결정한 구독 시작 결과를 전달한다. DB에 저장하는 상태 객체가 아니다. */
public record SubscriptionStartResult(
    String subscriptionId,
    ImmediatePaymentPreparation immediatePaymentPreparation,
    SubscriptionStartResponse deferredStartResponse
) {

  public static SubscriptionStartResult forImmediatePayment(
      String subscriptionId,
      ImmediatePaymentPreparation payment
  ) {
    return new SubscriptionStartResult(subscriptionId, payment, null);
  }

  public static SubscriptionStartResult forDeferredStart(SubscriptionStartResponse response) {
    return new SubscriptionStartResult(response.subscriptionId(), null, response);
  }

  public boolean isDeferredStart() {
    return deferredStartResponse != null;
  }
}
