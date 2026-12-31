package retrivr.retrivrspring.application.service.admin.membership.pay.schedule.res;

import java.time.LocalDateTime;
import retrivr.retrivrspring.application.service.admin.membership.pay.portone.BillingKeyFingerprint;
import retrivr.retrivrspring.domain.entity.membership.Payment;
import retrivr.retrivrspring.domain.entity.membership.PaymentMethod;
import retrivr.retrivrspring.domain.entity.membership.Subscription;
import retrivr.retrivrspring.domain.entity.organization.Organization;
import retrivr.retrivrspring.domain.entity.membership.enumerate.PaymentProvider;
import retrivr.retrivrspring.domain.entity.membership.enumerate.SubscriptionPlan;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneCustomerRequest;
import retrivr.retrivrspring.global.error.ApplicationException;
import retrivr.retrivrspring.global.error.ErrorCode;

public record PaymentSchedulePreparation(
    String paymentId,
    String subscriptionId,
    String billingKey,
    PaymentProvider provider,
    SubscriptionPlan plan,
    long amount,
    LocalDateTime billingAt,
    PortOneCustomerRequest customer,
    boolean alreadyScheduled,
    boolean newlyCreated
) {

  public static PaymentSchedulePreparation from(
      Subscription subscription,
      Payment payment,
      boolean newlyCreated
  ) {
    PaymentMethod paymentMethod = subscription.getPaymentMethodOrThrow();
    String billingKey = paymentMethod.getBillingKeyOrThrow();
    if (!payment.isScheduled() && (payment.getProvider() != paymentMethod.getProvider()
        || !BillingKeyFingerprint.matches(payment.getBillingKeyFingerprint(), billingKey))) {
      throw new ApplicationException(ErrorCode.SUBSCRIPTION_STATUS_CONFLICT);
    }
    Organization organization = subscription.getOrganization();
    return new PaymentSchedulePreparation(
        payment.getId(),
        subscription.getId(),
        billingKey,
        payment.getProvider(),
        payment.getPlan(),
        payment.getAmount(),
        payment.getScheduledBillingAt(),
        PortOneCustomerRequest.of(
            String.valueOf(organization.getId()),
            organization.getName(),
            organization.getEmail(),
            payment.isScheduled() ? null : paymentMethod.getPhoneNumberForBilling()
        ),
        payment.isScheduled(),
        newlyCreated
    );
  }
}
