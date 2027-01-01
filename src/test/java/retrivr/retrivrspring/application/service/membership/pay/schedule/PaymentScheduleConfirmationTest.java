package retrivr.retrivrspring.application.service.membership.pay.schedule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.PaymentScheduleTransactionService;
import retrivr.retrivrspring.domain.entity.membership.Payment;
import retrivr.retrivrspring.domain.entity.membership.PaymentMethod;
import retrivr.retrivrspring.domain.entity.membership.Subscription;
import retrivr.retrivrspring.domain.entity.membership.enumerate.PaymentStatus;
import retrivr.retrivrspring.domain.entity.membership.enumerate.SubscriptionConfirmationStatus;
import retrivr.retrivrspring.domain.entity.membership.enumerate.SubscriptionPlan;
import retrivr.retrivrspring.domain.entity.organization.Organization;
import retrivr.retrivrspring.domain.repository.membership.payment.PaymentRepository;
import retrivr.retrivrspring.domain.repository.membership.subscription.SubscriptionRepository;
import retrivr.retrivrspring.domain.repository.organization.OrganizationRepository;

@ExtendWith(MockitoExtension.class)
class PaymentScheduleConfirmationTest {
  @Mock private OrganizationRepository organizationRepository;
  @Mock private SubscriptionRepository subscriptionRepository;
  @Mock private PaymentRepository paymentRepository;
  @InjectMocks private PaymentScheduleTransactionService service;
  private Organization organization;
  private Subscription subscription;
  private Payment payment;

  @BeforeEach
  void setUp() {
    organization = mock(Organization.class);
    subscription = Subscription.prepareStart(organization, SubscriptionPlan.MONTHLY,
        mock(PaymentMethod.class), LocalDateTime.now());
    payment = Payment.builder().id("schedule-attempt").status(PaymentStatus.SCHEDULE_PENDING).build();
    when(paymentRepository.findOrganizationIdByPaymentId("schedule-attempt")).thenReturn(Optional.of(1L));
    when(organizationRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(organization));
    when(paymentRepository.findWithLockById("schedule-attempt")).thenReturn(Optional.of(payment));
    when(subscriptionRepository.findByOrganization(organization)).thenReturn(Optional.of(subscription));
  }

  @Test
  void confirmedFailureOfCurrentStartUpdatesConfirmation() {
    when(paymentRepository.findFirstByOrganizationOrderByCreatedAtDescIdDesc(organization)).thenReturn(Optional.of(payment));
    service.failRequest("schedule-attempt", "INVALID_REQUEST", "failure");
    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.FAILED);
    assertThat(subscription.getPaymentConfirmationStatus()).isEqualTo(SubscriptionConfirmationStatus.FAILED);
  }

  @Test
  void previousScheduleFailureDoesNotOverwriteCurrentStart() {
    when(paymentRepository.findFirstByOrganizationOrderByCreatedAtDescIdDesc(organization))
        .thenReturn(Optional.of(Payment.builder().id("new-attempt").status(PaymentStatus.SCHEDULE_PENDING).build()));
    service.failRequest("schedule-attempt", "INVALID_REQUEST", "failure");
    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.FAILED);
    assertThat(subscription.isStartPending()).isTrue();
    assertThat(subscription.getPaymentConfirmationStatus()).isEqualTo(SubscriptionConfirmationStatus.PENDING);
  }
}
