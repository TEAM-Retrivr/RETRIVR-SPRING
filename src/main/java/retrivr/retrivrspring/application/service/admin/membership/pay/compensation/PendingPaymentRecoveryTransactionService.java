package retrivr.retrivrspring.application.service.admin.membership.pay.compensation;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.application.service.admin.membership.pay.immediate.res.ImmediatePaymentPreparation;
import retrivr.retrivrspring.domain.entity.membership.Payment;
import retrivr.retrivrspring.domain.entity.membership.PaymentMethod;
import retrivr.retrivrspring.domain.entity.membership.Subscription;
import retrivr.retrivrspring.domain.entity.organization.Organization;
import retrivr.retrivrspring.domain.repository.membership.payment.PaymentRepository;
import retrivr.retrivrspring.domain.repository.membership.subscription.SubscriptionRepository;
import retrivr.retrivrspring.global.error.ApplicationException;
import retrivr.retrivrspring.global.error.ErrorCode;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneCustomerRequest;

/** 스케줄러의 기존 PENDING 결제 재시도에 필요한 값을 조회한다. 새 결제는 생성하지 않는다. */
@Service
@RequiredArgsConstructor
public class PendingPaymentRecoveryTransactionService {

  private final SubscriptionRepository subscriptionRepository;
  private final PaymentRepository paymentRepository;

  @Transactional(readOnly = true)
  public ImmediatePaymentPreparation prepareRetry(String paymentId) {
    Payment payment = paymentRepository.findById(paymentId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.DO_NOT_GET_PAYMENT));
    if (!payment.isPending()) {
      throw new ApplicationException(ErrorCode.PAYMENT_STATUS_TRANSITION_EXCEPTION);
    }

    Subscription subscription = subscriptionRepository.findByOrganization(payment.getOrganization())
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_SUBSCRIPTION));
    PaymentMethod paymentMethod = subscription.getPaymentMethodOrThrow();
    Organization organization = subscription.getOrganization();
    return new ImmediatePaymentPreparation(
        payment.getId(),
        paymentMethod.getBillingKeyOrThrow(),
        paymentMethod.getProvider(),
        payment.getPlan(),
        payment.getAmount(),
        PortOneCustomerRequest.of(
            String.valueOf(organization.getId()),
            organization.getName(),
            organization.getEmail(),
            null
        )
    );
  }
}
