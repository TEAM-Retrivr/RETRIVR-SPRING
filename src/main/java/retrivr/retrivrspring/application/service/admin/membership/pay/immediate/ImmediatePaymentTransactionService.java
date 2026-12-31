package retrivr.retrivrspring.application.service.admin.membership.pay.immediate;

import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.application.service.admin.membership.pay.immediate.res.ImmediatePaymentPreparation;
import retrivr.retrivrspring.application.service.admin.membership.pay.portone.BillingKeyFingerprint;
import retrivr.retrivrspring.domain.entity.membership.Payment;
import retrivr.retrivrspring.domain.entity.membership.PaymentMethod;
import retrivr.retrivrspring.domain.entity.membership.Subscription;
import retrivr.retrivrspring.domain.entity.organization.Organization;
import retrivr.retrivrspring.domain.repository.membership.payment.PaymentRepository;
import retrivr.retrivrspring.domain.repository.membership.pass.MembershipPassRepository;
import retrivr.retrivrspring.domain.repository.membership.subscription.SubscriptionRepository;
import retrivr.retrivrspring.domain.repository.organization.OrganizationRepository;
import retrivr.retrivrspring.global.error.ApplicationException;
import retrivr.retrivrspring.global.error.ErrorCode;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneCustomerRequest;

@Service
@RequiredArgsConstructor
public class ImmediatePaymentTransactionService {

  private final SubscriptionRepository subscriptionRepository;
  private final PaymentRepository paymentRepository;
  private final OrganizationRepository organizationRepository;
  private final MembershipPassRepository membershipPassRepository;

  @Transactional
  public ImmediatePaymentPreparation prepare(String subscriptionId) {
    Subscription subscription = subscriptionRepository.findById(subscriptionId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_SUBSCRIPTION));
    PaymentMethod paymentMethod = subscription.getPaymentMethodOrThrow();
    String billingKey = paymentMethod.getBillingKeyOrThrow();
    String phoneNumber = paymentMethod.getPhoneNumberForBilling();
    Organization organization = subscription.getOrganization();
    String paymentId = "i_" + UUID.randomUUID();

    paymentRepository.saveAndFlush(
        Payment.pending(
            paymentId,
            subscription.getPlan(),
            organization,
            (long) subscription.getPlan().getPrice(),
            paymentMethod.getProvider(),
            BillingKeyFingerprint.of(billingKey)
        )
    );

    return new ImmediatePaymentPreparation(
        paymentId,
        billingKey,
        paymentMethod.getProvider(),
        subscription.getPlan(),
        subscription.getPlan().getPrice(),
        PortOneCustomerRequest.of(
            String.valueOf(organization.getId()),
            organization.getName(),
            organization.getEmail(),
            phoneNumber
        ),
        true
    );
  }

  @Transactional
  public ImmediatePaymentPreparation prepareRetry(String paymentId) {
    Payment payment = getPaymentWithOrganizationLock(paymentId);
    if (!payment.isPending()) {
      throw new ApplicationException(ErrorCode.PAYMENT_STATUS_TRANSITION_EXCEPTION);
    }

    Subscription subscription = subscriptionRepository.findByOrganization(payment.getOrganization())
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_SUBSCRIPTION));
    if (!subscription.isStartPending() || !isLatestPayment(payment)) {
      throw new ApplicationException(ErrorCode.SUBSCRIPTION_STATUS_CONFLICT);
    }
    PaymentMethod paymentMethod = subscription.getPaymentMethodOrThrow();
    String billingKey = paymentMethod.getBillingKeyOrThrow();
    if (payment.getProvider() != paymentMethod.getProvider()
        || !BillingKeyFingerprint.matches(payment.getBillingKeyFingerprint(), billingKey)) {
      throw new ApplicationException(ErrorCode.SUBSCRIPTION_STATUS_CONFLICT);
    }
    Organization organization = subscription.getOrganization();
    return new ImmediatePaymentPreparation(
        payment.getId(), billingKey, payment.getProvider(), payment.getPlan(), payment.getAmount(),
        PortOneCustomerRequest.of(String.valueOf(organization.getId()), organization.getName(),
            organization.getEmail(), paymentMethod.getPhoneNumberForBilling()), false
    );
  }

  @Transactional
  public boolean canRecoverSuccessfulPayment(String paymentId) {
    Payment payment = getPaymentWithOrganizationLock(paymentId);
    if (!payment.isSuccess() || payment.getScheduledBillingAt() != null || payment.getPaidAt() == null
        || payment.getPortOneTransactionId() == null || payment.getPortOneTransactionId().isBlank()
        || !isLatestPayment(payment) || membershipPassRepository.findByPayment(payment).isPresent()) {
      return false;
    }
    return subscriptionRepository.findByOrganization(payment.getOrganization())
        .filter(Subscription::isStartPending).isPresent();
  }

  @Transactional
  public Payment completeSuccess(
      String paymentId,
      String portOneScheduleId,
      String portOneTransactionId,
      String pgTransactionId,
      LocalDateTime paidAt
  ) {
    Payment payment = getPaymentWithOrganizationLock(paymentId);
    if (payment.isPending()) {
      payment.completeImmediatePayment(portOneScheduleId, portOneTransactionId, pgTransactionId, paidAt);
    } else if (payment.isUnknown()) {
      payment.resolveUnknownAsSuccess(portOneScheduleId, portOneTransactionId, pgTransactionId, paidAt);
    }
    return payment;
  }

  @Transactional
  public Payment completeFailure(
      String paymentId,
      String failureCode,
      String failureReason,
      LocalDateTime failedAt
  ) {
    Payment payment = getPaymentWithOrganizationLock(paymentId);
    if (payment.isPending()) {
      payment.failPendingPayment(failureCode, failureReason, failedAt);
    } else if (payment.isUnknown()) {
      payment.resolveUnknownAsFailed(failureCode, failureReason, failedAt);
    } else {
      return payment;
    }
    failPendingSubscription(payment, failedAt);
    return payment;
  }

  @Transactional
  public Payment markUnknown(String paymentId, String reason, LocalDateTime occurredAt) {
    Payment payment = getPaymentWithOrganizationLock(paymentId);
    if (payment.isPending()) {
      payment.markPaymentUnknown(reason, occurredAt);
    } else if (payment.isUnknown()) {
      payment.deferUnknownReconciliation(reason, occurredAt);
    }
    return payment;
  }

  private Payment getPaymentWithOrganizationLock(String paymentId) {
    Long organizationId = paymentRepository.findOrganizationIdByPaymentId(paymentId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.DO_NOT_GET_PAYMENT));
    organizationRepository.findByIdForUpdate(organizationId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_ORGANIZATION));
    return paymentRepository.findWithLockById(paymentId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.DO_NOT_GET_PAYMENT));
  }

  private void failPendingSubscription(Payment payment, LocalDateTime failedAt) {
    Subscription subscription = subscriptionRepository
        .findByOrganization(payment.getOrganization())
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_SUBSCRIPTION));
    if (subscription.isStartPending() && isLatestPayment(payment)) {
      subscription.failStart(failedAt);
    }
  }

  private boolean isLatestPayment(Payment payment) {
    return paymentRepository.findFirstByOrganizationOrderByCreatedAtDescIdDesc(payment.getOrganization())
        .filter(latest -> latest.getId().equals(payment.getId())).isPresent();
  }

  // 활성화 트랜잭션의 롤백이 끝난 뒤 보상 필요 상태를 독립적으로 커밋한다.
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public boolean requireCompensation(String paymentId, String reason) {
    Payment payment = getPaymentWithOrganizationLock(paymentId);

    // 이용권 생성은 구독 활성화와 같은 트랜잭션에 커밋된다.
    // 현재 구독 상태가 나중에 변경됐더라도 이미 제공된 이용권은 환불 대상으로 등록하지 않는다.
    if (payment.isSuccess() && membershipPassRepository.findByPayment(payment).isPresent()) {
      return false;
    }

    // 다른 요청이 이미 등록하거나 처리 중인 보상은 다시 등록하지 않는다.
    if (payment.isCompensationRequired() || payment.isRefundProcessing()
        || payment.isRefundUnknown() || payment.isRefundFailed() || payment.isRefunded()) {
      return true;
    }

    payment.requireCompensation(reason);
    return true;
  }
}
