package retrivr.retrivrspring.application.service.membership.subscription;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import retrivr.retrivrspring.application.service.admin.membership.subscription.SubscriptionTransactionService;
import retrivr.retrivrspring.domain.entity.membership.Payment;
import retrivr.retrivrspring.domain.entity.membership.PaymentMethod;
import retrivr.retrivrspring.domain.entity.membership.Subscription;
import retrivr.retrivrspring.domain.entity.membership.enumerate.PaymentStatus;
import retrivr.retrivrspring.domain.entity.membership.enumerate.SubscriptionConfirmationStatus;
import retrivr.retrivrspring.domain.entity.membership.enumerate.SubscriptionPlan;
import retrivr.retrivrspring.domain.repository.membership.pass.MembershipPassRepository;
import retrivr.retrivrspring.domain.repository.membership.payment.PaymentRepository;
import retrivr.retrivrspring.domain.repository.membership.subscription.SubscriptionRepository;
import retrivr.retrivrspring.domain.repository.organization.OrganizationRepository;
import retrivr.retrivrspring.domain.entity.organization.Organization;
import retrivr.retrivrspring.global.error.ApplicationException;
import retrivr.retrivrspring.global.error.ErrorCode;

@ExtendWith(MockitoExtension.class)
class SubscriptionConfirmationLifecycleTest {
  private static final LocalDateTime NOW = LocalDateTime.of(2027, 1, 2, 0, 0);
  private static final List<PaymentStatus> SCHEDULE_STATUSES = List.of(PaymentStatus.SCHEDULE_PENDING,
      PaymentStatus.SCHEDULE_UNKNOWN, PaymentStatus.SCHEDULED, PaymentStatus.SCHEDULE_CANCEL_PENDING,
      PaymentStatus.SCHEDULE_CANCEL_UNKNOWN);
  @Mock private OrganizationRepository organizationRepository;
  @Mock private SubscriptionRepository subscriptionRepository;
  @Mock private PaymentRepository paymentRepository;
  @Mock private MembershipPassRepository membershipPassRepository;
  @InjectMocks private SubscriptionTransactionService service;
  private Organization organization;
  private PaymentMethod paymentMethod;

  @BeforeEach
  void setUp() {
    organization = mock(Organization.class);
    paymentMethod = mock(PaymentMethod.class);
  }

  @Test
  void immediateStartFailureAndRestartClearPreviousResults() {
    var subscription = pendingSubscription();
    assertThat(subscription.getPaymentConfirmationStatus()).isEqualTo(SubscriptionConfirmationStatus.PENDING);
    subscription.failStart(NOW);
    assertThat(subscription.getPaymentConfirmationStatus()).isEqualTo(SubscriptionConfirmationStatus.FAILED);
    subscription.prepareRestart(organization, SubscriptionPlan.MONTHLY, paymentMethod);
    subscription.completeSuccessfulPayment(NOW);
    assertThat(subscription.getPaymentConfirmationStatus()).isEqualTo(SubscriptionConfirmationStatus.SUCCEEDED);
    subscription.cancel(organization, NOW);
    subscription.recordCancellationRequest("old-payment", NOW);
    subscription.prepareRestart(organization, SubscriptionPlan.MONTHLY, paymentMethod);
    assertThat(subscription.getPaymentConfirmationStatus()).isEqualTo(SubscriptionConfirmationStatus.PENDING);
    assertThat(subscription.getCancellationPaymentId()).isNull();
    assertThat(subscription.getCancellationRequestedAt()).isNull();
  }

  @Test
  void deferredStartConfirmedByFirstScheduleAndNotOverwrittenByRenewalFailure() {
    var subscription = pendingSubscription();
    subscription.schedulePayment("first-schedule", NOW.plusDays(30));
    assertThat(subscription.getPaymentConfirmationStatus()).isEqualTo(SubscriptionConfirmationStatus.SUCCEEDED);
    subscription.cancelAfterScheduleFailure(organization, NOW.plusDays(30));
    assertThat(subscription.getPaymentConfirmationStatus()).isEqualTo(SubscriptionConfirmationStatus.SUCCEEDED);
    assertThat(subscription.getCancellationRequestedAt()).isNull();
  }

  @Test
  void rejectedFirstScheduleMarksStartFailedNotUserCancellation() {
    var subscription = pendingSubscription();
    subscription.cancelAfterScheduleFailure(organization, NOW);
    assertThat(subscription.getPaymentConfirmationStatus()).isEqualTo(SubscriptionConfirmationStatus.FAILED);
    assertThat(subscription.getCancellationRequestedAt()).isNull();
  }

  @Test
  void cancellationSubmissionPersistsPaymentIdAndRetriesDoNotLoseIt() {
    var subscription = pendingSubscription();
    subscription.schedulePayment("schedule-id", NOW.plusDays(30));
    Payment payment = Payment.builder().id("p-1").status(PaymentStatus.SCHEDULED)
        .portOneScheduleId("schedule-id").organization(organization).build();
    when(organizationRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(organization));
    when(subscriptionRepository.findByOrganization(organization)).thenReturn(Optional.of(subscription));
    when(paymentRepository.findWithLockByOrganizationAndStatusIn(organization, SCHEDULE_STATUSES))
        .thenReturn(List.of(payment), List.of(payment), List.of());
    var initial = service.prepareCancellation(1L, NOW);
    assertThat(initial.cancellationRequired()).isTrue();
    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SCHEDULE_CANCEL_PENDING);
    assertThat(subscription.getCancellationPaymentId()).isEqualTo("p-1");
    assertThat(subscription.getCancellationRequestedAt()).isEqualTo(NOW);
    payment.markScheduleCancellationUnknown("timeout", NOW.plusMinutes(1));
    assertThat(service.prepareCancellation(1L, NOW.plusMinutes(2)).paymentId()).isEqualTo("p-1");
    payment.completeScheduleCancellation(NOW.plusMinutes(3));
    assertThat(service.prepareCancellation(1L, NOW.plusMinutes(4)).cancellationRequired()).isFalse();
    assertThat(subscription.getCancellationPaymentId()).isEqualTo("p-1");
    assertThat(subscription.getCancellationRequestedAt()).isEqualTo(NOW);
  }

  @Test
  void cancellationWithUnconfirmedFirstPaymentIsNotYetAccepted() {
    var subscription = pendingSubscription();
    when(organizationRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(organization));
    when(subscriptionRepository.findByOrganization(organization)).thenReturn(Optional.of(subscription));
    assertThatThrownBy(() -> service.prepareCancellation(1L, NOW))
        .isInstanceOfSatisfying(ApplicationException.class,
            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PAYMENT_CONFIRMATION_PENDING));
    assertThat(subscription.getCancellationRequestedAt()).isNull();
    assertThat(subscription.getPaymentConfirmationStatus()).isEqualTo(SubscriptionConfirmationStatus.PENDING);
  }

  @Test
  void cancellationWithoutScheduleRecordsAnExplicitRequest() {
    var subscription = pendingSubscription();
    subscription.completeSuccessfulPayment(NOW);
    when(organizationRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(organization));
    when(subscriptionRepository.findByOrganization(organization)).thenReturn(Optional.of(subscription));
    when(paymentRepository.findWithLockByOrganizationAndStatusIn(organization, SCHEDULE_STATUSES)).thenReturn(List.of());
    assertThat(service.prepareCancellation(1L, NOW).cancellationRequired()).isFalse();
    assertThat(subscription.getCancellationRequestedAt()).isEqualTo(NOW);
    assertThat(subscription.getCancellationPaymentId()).isNull();
  }

  @Test
  void pendingRenewalScheduleDoesNotRecordCancellationWhichWasNotAccepted() {
    var subscription = pendingSubscription();
    subscription.completeSuccessfulPayment(NOW);
    var payment = Payment.builder().status(PaymentStatus.SCHEDULE_UNKNOWN).build();
    when(organizationRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(organization));
    when(subscriptionRepository.findByOrganization(organization)).thenReturn(Optional.of(subscription));
    when(paymentRepository.findWithLockByOrganizationAndStatusIn(organization, SCHEDULE_STATUSES)).thenReturn(List.of(payment));
    assertThatThrownBy(() -> service.prepareCancellation(1L, NOW))
        .isInstanceOfSatisfying(ApplicationException.class,
            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PAYMENT_CONFIRMATION_PENDING));
    assertThat(subscription.isActive()).isTrue();
    assertThat(subscription.getCancellationRequestedAt()).isNull();
  }

  private Subscription pendingSubscription() {
    return Subscription.prepareStart(organization, SubscriptionPlan.MONTHLY, paymentMethod, NOW);
  }
}
