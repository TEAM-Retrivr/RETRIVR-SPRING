package retrivr.retrivrspring.application.service.admin.membership.pay.schedule.res;

import java.time.LocalDateTime;
import retrivr.retrivrspring.domain.entity.membership.Payment;
import retrivr.retrivrspring.domain.entity.membership.Subscription;
import retrivr.retrivrspring.domain.entity.membership.enumerate.PaymentProvider;
import retrivr.retrivrspring.domain.entity.membership.enumerate.SubscriptionStatus;

public record PaymentScheduleCancellationPreparation(
    String paymentId,
    String scheduleId,
    Long amount,
    PaymentProvider provider,
    String billingKeyFingerprint,
    boolean cancellationRequired,
    String subscriptionId,
    SubscriptionStatus subscriptionStatus,
    LocalDateTime canceledAt,
    LocalDateTime currentPassExpireAt
) {

  public static PaymentScheduleCancellationPreparation notRequired(
      String paymentId,
      String subscriptionId,
      SubscriptionStatus subscriptionStatus,
      LocalDateTime canceledAt,
      LocalDateTime currentPassExpireAt
  ) {
    return new PaymentScheduleCancellationPreparation(
        paymentId,
        null,
        null,
        null,
        null,
        false,
        subscriptionId,
        subscriptionStatus,
        canceledAt,
        currentPassExpireAt
    );
  }

  public static PaymentScheduleCancellationPreparation cancellationRequired(
      Subscription subscription,
      Payment payment,
      LocalDateTime currentPassExpireAt
  ) {
    return new PaymentScheduleCancellationPreparation(
        payment.getId(),
        payment.getPortOneScheduleId(),
        payment.getAmount(),
        payment.getProvider(),
        payment.getBillingKeyFingerprint(),
        true,
        subscription.getId(),
        subscription.getStatus(),
        subscription.getCanceledAt(),
        currentPassExpireAt
    );
  }
}
