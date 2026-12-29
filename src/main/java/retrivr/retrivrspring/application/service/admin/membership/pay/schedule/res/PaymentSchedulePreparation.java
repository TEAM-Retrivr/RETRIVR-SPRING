package retrivr.retrivrspring.application.service.admin.membership.pay.schedule.res;

import java.time.LocalDateTime;
import retrivr.retrivrspring.domain.entity.membership.Payment;
import retrivr.retrivrspring.domain.entity.membership.PaymentMethod;
import retrivr.retrivrspring.domain.entity.membership.Subscription;
import retrivr.retrivrspring.domain.entity.organization.Organization;
import retrivr.retrivrspring.domain.entity.membership.enumerate.PaymentProvider;
import retrivr.retrivrspring.domain.entity.membership.enumerate.SubscriptionPlan;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneCustomerRequest;

public record PaymentSchedulePreparation(
    String paymentId,
    String subscriptionId,
    String billingKey,
    PaymentProvider provider,
    SubscriptionPlan plan,
    long amount,
    LocalDateTime billingAt,
    PortOneCustomerRequest customer,
    boolean alreadyScheduled
) {

  public static PaymentSchedulePreparation from(
      Subscription subscription,
      Payment payment,
      boolean alreadyScheduled
  ) {
    PaymentMethod paymentMethod = subscription.getPaymentMethodOrThrow();
    Organization organization = subscription.getOrganization();
    return new PaymentSchedulePreparation(
        payment.getId(),
        subscription.getId(),
        paymentMethod.getBillingKeyOrThrow(),
        paymentMethod.getProvider(),
        payment.getPlan(),
        payment.getAmount(),
        payment.getScheduledAt(),
        PortOneCustomerRequest.of(
            String.valueOf(organization.getId()),
            organization.getName(),
            organization.getEmail(),
            null
        ),
        alreadyScheduled
    );
  }
}
