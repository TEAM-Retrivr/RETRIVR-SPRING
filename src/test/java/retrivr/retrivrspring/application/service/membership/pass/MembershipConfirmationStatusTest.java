package retrivr.retrivrspring.application.service.membership.pass;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import retrivr.retrivrspring.application.service.admin.membership.pass.MembershipPassService;
import retrivr.retrivrspring.domain.entity.membership.Coupon;
import retrivr.retrivrspring.domain.entity.membership.CouponRegistration;
import retrivr.retrivrspring.domain.entity.membership.MembershipPass;
import retrivr.retrivrspring.domain.entity.membership.Payment;
import retrivr.retrivrspring.domain.entity.membership.Subscription;
import retrivr.retrivrspring.domain.entity.membership.enumerate.MembershipLevel;
import retrivr.retrivrspring.domain.entity.membership.enumerate.MembershipPassStatus;
import retrivr.retrivrspring.domain.entity.membership.enumerate.PaymentStatus;
import retrivr.retrivrspring.domain.entity.membership.enumerate.SubscriptionConfirmationStatus;
import retrivr.retrivrspring.domain.entity.membership.enumerate.SubscriptionPlan;
import retrivr.retrivrspring.domain.entity.membership.enumerate.SubscriptionStatus;
import retrivr.retrivrspring.domain.entity.organization.Organization;
import retrivr.retrivrspring.domain.repository.membership.pass.MembershipPassRepository;
import retrivr.retrivrspring.domain.repository.membership.payment.PaymentRepository;
import retrivr.retrivrspring.domain.repository.membership.subscription.SubscriptionRepository;
import retrivr.retrivrspring.domain.repository.organization.OrganizationRepository;
import retrivr.retrivrspring.infrastructure.repository.membership.MembershipPassSearchRepository;

@ExtendWith(MockitoExtension.class)
class MembershipConfirmationStatusTest {
  private static final LocalDateTime NOW = LocalDateTime.of(2027, 1, 2, 0, 0);
  @Mock private OrganizationRepository organizationRepository;
  @Mock private MembershipPassRepository membershipPassRepository;
  @Mock private MembershipPassSearchRepository membershipPassSearchRepository;
  @Mock private SubscriptionRepository subscriptionRepository;
  @Mock private PaymentRepository paymentRepository;
  @InjectMocks private MembershipPassService service;
  private Organization organization;

  @BeforeEach
  void setUp() {
    organization = mock(Organization.class);
    when(organizationRepository.findById(1L)).thenReturn(Optional.of(organization));
  }

  @Test
  void neverSubscribedHasNullConfirmationStatuses() {
    when(subscriptionRepository.findByOrganization(organization)).thenReturn(Optional.empty());
    var result = service.getMembershipStatusSummary(1L);
    assertThat(result.level()).isEqualTo(MembershipLevel.FREE);
    assertThat(result.paymentConfirmationStatus()).isNull();
    assertThat(result.cancellationStatus()).isNull();
    verifyNoInteractions(paymentRepository);
  }

  @ParameterizedTest
  @CsvSource({"START_PENDING,PENDING", "PAYMENT_FAILED,FAILED", "ACTIVE,SUCCEEDED"})
  void startConfirmationVisibleEvenWithoutActivePass(SubscriptionStatus status,
      SubscriptionConfirmationStatus confirmation) {
    Subscription subscription = Subscription.builder().organization(organization).status(status)
        .paymentConfirmationStatus(confirmation).build();
    when(subscriptionRepository.findByOrganization(organization)).thenReturn(Optional.of(subscription));
    var result = service.getMembershipStatusSummary(1L);
    assertThat(result.paymentConfirmationStatus()).isEqualTo(confirmation);
    assertThat(result.cancellationStatus()).isNull();
    verifyNoInteractions(paymentRepository);
  }

  @ParameterizedTest
  @CsvSource({
      "SCHEDULE_CANCEL_PENDING,PENDING", "SCHEDULE_CANCEL_UNKNOWN,PENDING", "SCHEDULE_CANCELED,SUCCEEDED",
      "FAILED,SUCCEEDED", "REFUNDED,SUCCEEDED", "SUCCESS,FAILED", "REFUND_FAILED,FAILED",
      "COMPENSATION_REQUIRED,PENDING", "REFUND_PROCESSING,PENDING", "REFUND_UNKNOWN,PENDING"
  })
  void cancellationUsesLinkedPaymentRatherThanCanceledSubscription(PaymentStatus paymentStatus,
      SubscriptionConfirmationStatus expected) {
    var subscription = canceledSubscription("cancel-payment");
    when(subscriptionRepository.findByOrganization(organization)).thenReturn(Optional.of(subscription));
    Payment payment = Payment.builder().id("cancel-payment").organization(organization).status(paymentStatus).build();
    when(paymentRepository.findByIdAndOrganization("cancel-payment", organization)).thenReturn(Optional.of(payment));
    var result = service.getMembershipStatusSummary(1L);
    assertThat(result.cancellationStatus()).isEqualTo(expected);
    assertThat(result.paymentConfirmationStatus()).isEqualTo(SubscriptionConfirmationStatus.SUCCEEDED);
  }

  @Test
  void refreshReadsNewResultAfterReconciliation() {
    var subscription = canceledSubscription("cancel-payment");
    var payment = Payment.builder().id("cancel-payment").organization(organization)
        .status(PaymentStatus.SCHEDULE_CANCEL_UNKNOWN).build();
    when(subscriptionRepository.findByOrganization(organization)).thenReturn(Optional.of(subscription));
    when(paymentRepository.findByIdAndOrganization("cancel-payment", organization)).thenReturn(Optional.of(payment));
    assertThat(service.getMembershipStatusSummary(1L).cancellationStatus()).isEqualTo(SubscriptionConfirmationStatus.PENDING);
    payment.completeScheduleCancellation(NOW.plusMinutes(1));
    assertThat(service.getMembershipStatusSummary(1L).cancellationStatus()).isEqualTo(SubscriptionConfirmationStatus.SUCCEEDED);
  }

  @Test
  void noScheduleCancellationSucceedsWithoutQueryingAHistoricalPayment() {
    when(subscriptionRepository.findByOrganization(organization)).thenReturn(Optional.of(canceledSubscription(null)));
    assertThat(service.getMembershipStatusSummary(1L).cancellationStatus()).isEqualTo(SubscriptionConfirmationStatus.SUCCEEDED);
    verifyNoInteractions(paymentRepository);
  }

  @Test
  void automaticCancellationWithoutUserRequestDoesNotClaimSuccess() {
    var subscription = Subscription.builder().organization(organization).status(SubscriptionStatus.CANCELED).build();
    when(subscriptionRepository.findByOrganization(organization)).thenReturn(Optional.of(subscription));
    assertThat(service.getMembershipStatusSummary(1L).cancellationStatus()).isNull();
    verifyNoInteractions(paymentRepository);
  }

  @Test
  void missingOrWrongOrganizationCancellationPaymentDoesNotClaimSuccess() {
    when(subscriptionRepository.findByOrganization(organization)).thenReturn(Optional.of(canceledSubscription("missing")));
    when(paymentRepository.findByIdAndOrganization("missing", organization)).thenReturn(Optional.empty());
    assertThat(service.getMembershipStatusSummary(1L).cancellationStatus()).isEqualTo(SubscriptionConfirmationStatus.PENDING);
  }

  @Test
  void couponPassAndPendingFirstScheduleKeepExistingFields() {
    var subscription = Subscription.builder().organization(organization).status(SubscriptionStatus.START_PENDING)
        .plan(SubscriptionPlan.MONTHLY).paymentConfirmationStatus(SubscriptionConfirmationStatus.PENDING).build();
    var coupon = Coupon.builder().name("쿠폰").description("설명").build();
    var pass = MembershipPass.createCouponPass(organization, MembershipLevel.PREMIUM,
        CouponRegistration.register(organization, coupon, NOW), NOW, 10, 1L);
    pass.activate(NOW);
    when(subscriptionRepository.findByOrganization(organization)).thenReturn(Optional.of(subscription));
    when(membershipPassRepository.findFirstByOrganizationAndStatusOrderBySequenceDesc(organization, MembershipPassStatus.ACTIVE))
        .thenReturn(Optional.of(pass));
    var result = service.getMembershipStatusSummary(1L);
    assertThat(result.level()).isEqualTo(MembershipLevel.PREMIUM);
    assertThat(result.couponInfo().couponName()).isEqualTo("쿠폰");
    assertThat(result.paymentConfirmationStatus()).isEqualTo(SubscriptionConfirmationStatus.PENDING);
    assertThat(result.cancellationStatus()).isNull();
    verifyNoInteractions(paymentRepository);
  }

  @Test
  void remainingSubscriptionPassIsPreservedWhilePgCancellationPending() {
    var subscription = canceledSubscription("cancel-payment");
    var paidPayment = Payment.builder().plan(SubscriptionPlan.MONTHLY).amount(4900L).build();
    var pass = MembershipPass.createSubscriptionPass(organization, MembershipLevel.PREMIUM,
        subscription, NOW, 30, 1L, paidPayment);
    pass.activate(NOW);
    when(subscriptionRepository.findByOrganization(organization)).thenReturn(Optional.of(subscription));
    when(membershipPassRepository.findFirstByOrganizationAndStatusOrderBySequenceDesc(organization, MembershipPassStatus.ACTIVE))
        .thenReturn(Optional.of(pass));
    when(paymentRepository.findByIdAndOrganization("cancel-payment", organization)).thenReturn(Optional.of(
        Payment.builder().status(PaymentStatus.SCHEDULE_CANCEL_PENDING).build()));
    var result = service.getMembershipStatusSummary(1L);
    assertThat(result.level()).isEqualTo(MembershipLevel.PREMIUM);
    assertThat(result.subscribed()).isFalse();
    assertThat(result.payedAmount()).isEqualTo(4900L);
    assertThat(result.cancellationStatus()).isEqualTo(SubscriptionConfirmationStatus.PENDING);
  }

  private Subscription canceledSubscription(String paymentId) {
    var subscription = Subscription.builder().organization(organization).status(SubscriptionStatus.CANCELED)
        .paymentConfirmationStatus(SubscriptionConfirmationStatus.SUCCEEDED).build();
    subscription.recordCancellationRequest(paymentId, NOW);
    return subscription;
  }
}
