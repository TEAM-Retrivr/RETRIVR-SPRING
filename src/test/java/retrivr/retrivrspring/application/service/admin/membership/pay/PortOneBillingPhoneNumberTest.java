package retrivr.retrivrspring.application.service.admin.membership.pay;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import retrivr.retrivrspring.domain.entity.membership.PaymentMethod;
import retrivr.retrivrspring.domain.entity.membership.Subscription;
import retrivr.retrivrspring.domain.entity.membership.enumerate.PaymentProvider;
import retrivr.retrivrspring.domain.entity.membership.enumerate.SubscriptionPlan;
import retrivr.retrivrspring.domain.entity.organization.Organization;
import retrivr.retrivrspring.domain.repository.membership.payment.PaymentRepository;
import retrivr.retrivrspring.global.error.DomainException;
import retrivr.retrivrspring.global.error.ErrorCode;
import retrivr.retrivrspring.infrastructure.payment.portone.PortOneClient;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneBillingKeyPaymentRequest;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOnePaymentResponse;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneScheduleBillingPaymentRequest;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneScheduleBillingPaymentResponse;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneScheduleBillingPaymentResponse.ScheduleSummary;

class PortOneBillingPhoneNumberTest {

  private final Organization organization = mock(Organization.class);
  private final LocalDateTime now = LocalDateTime.of(2026, 12, 29, 10, 0);

  @Test
  void usesTheSelectedCardsPhoneNumberForEachBillingRequest() {
    when(organization.getId()).thenReturn(1L);
    PortOneClient portOneClient = mock(PortOneClient.class);
    PortOnePaymentService service =
        new PortOnePaymentService(portOneClient, mock(PaymentRepository.class));
    PaymentMethod firstCard = PaymentMethod.register(
        organization, PaymentProvider.KGINICIS, "first-key", true, now);
    PaymentMethod secondCard = PaymentMethod.register(
        organization, PaymentProvider.KGINICIS, "second-key", false, now);
    firstCard.applyBillingPhoneNumber("010-1234-5678");
    secondCard.applyBillingPhoneNumber("01087654321");
    Subscription subscription = Subscription.start(organization, SubscriptionPlan.MONTHLY, now);
    subscription.changePaymentMethod(firstCard);

    PortOnePaymentResponse paid = mock(PortOnePaymentResponse.class);
    when(paid.hasPaymentId(anyString())).thenReturn(true);
    when(paid.hasTotalAmount(SubscriptionPlan.MONTHLY.getPrice())).thenReturn(true);
    when(paid.isPaid()).thenReturn(true);
    when(portOneClient.getPayment(anyString())).thenReturn(paid);
    when(portOneClient.scheduleBillingPayment(any(), eq(PaymentProvider.KGINICIS)))
        .thenReturn(new PortOneScheduleBillingPaymentResponse(new ScheduleSummary("schedule-id")));

    service.charge(organization, subscription, SubscriptionPlan.MONTHLY, now);
    subscription.changePaymentMethod(secondCard);
    service.scheduleBillingPayment(subscription, now.plusMonths(1));

    var charge = ArgumentCaptor.forClass(PortOneBillingKeyPaymentRequest.class);
    verify(portOneClient).chargeBillingKey(charge.capture(), eq(PaymentProvider.KGINICIS));
    assertThat(charge.getValue().customer().phoneNumber()).isEqualTo("01012345678");

    var schedule = ArgumentCaptor.forClass(PortOneScheduleBillingPaymentRequest.class);
    verify(portOneClient).scheduleBillingPayment(schedule.capture(), eq(PaymentProvider.KGINICIS));
    assertThat(schedule.getValue().customer().phoneNumber()).isEqualTo("01087654321");
  }

  @Test
  void onlyRequiresPhoneNumberForInicis() {
    PaymentMethod inicis = PaymentMethod.register(
        organization, PaymentProvider.KGINICIS, "billing-key", true, now);
    assertThatThrownBy(() -> inicis.applyBillingPhoneNumber(null))
        .isInstanceOfSatisfying(DomainException.class, exception ->
            assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.PAYMENT_PHONE_NUMBER_REQUIRED));
    assertThatThrownBy(() -> inicis.applyBillingPhoneNumber("invalid"))
        .isInstanceOfSatisfying(DomainException.class, exception ->
            assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.INVALID_PHONE_NUMBER_EXCEPTION));
    inicis.applyBillingPhoneNumber("010-1234-5678");
    inicis.applyBillingPhoneNumber(null);
    assertThat(inicis.getPhoneNumberForBilling()).isEqualTo("01012345678");

    PaymentMethod kakao = PaymentMethod.register(
        organization, PaymentProvider.KAKAOPAY, "billing-key", true, now);
    kakao.applyBillingPhoneNumber(null);
    assertThat(kakao.getPhoneNumberForBilling()).isNull();
  }
}
