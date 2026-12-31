package retrivr.retrivrspring.application.service.admin.membership.pay.portone;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.domain.entity.membership.enumerate.PaymentProvider;
import retrivr.retrivrspring.global.error.ApplicationException;
import retrivr.retrivrspring.global.error.ErrorCode;
import retrivr.retrivrspring.infrastructure.payment.portone.PortOneClient;
import retrivr.retrivrspring.infrastructure.payment.portone.PortOneProperties;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneBillingKeyInfoResponse;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOnePaymentResponse;

/** PortOne 결제 및 빌링키 조회와 검증을 담당한다. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PortOnePaymentService {

  private final PortOneClient portOneClient;
  private final PortOneProperties portOneProperties;

  public PortOnePaymentResponse getVerifiedPayment(String paymentId, long expectedAmount) {
    PortOnePaymentResponse payment = portOneClient.getPayment(paymentId);
    if (payment == null || !payment.hasPaymentId(paymentId)) {
      throw new ApplicationException(ErrorCode.PAYMENT_FAILED);
    }
    if (!payment.hasTotalAmount(expectedAmount)) {
      throw new ApplicationException(ErrorCode.PAYMENT_FAILED);
    }
    return payment;
  }

  public PortOneBillingKeyInfoResponse getVerifiedBillingKey(
      String billingKey,
      PaymentProvider provider
  ) {
    PortOneBillingKeyInfoResponse info = portOneClient.getBillingKeyInfo(billingKey);
    String channelKey = switch (provider) {
      case KAKAOPAY -> portOneProperties.kakaoPayProperties().channelKey();
      case TOSSPAY -> portOneProperties.tossPayProperties().channelKey();
      case KGINICIS -> portOneProperties.kgInicisProperties().channelKey();
    };

    if (info == null || !"ISSUED".equals(info.status())
        || !billingKey.equals(info.billingKey())
        || !portOneProperties.storeId().equals(info.storeId())
        || channelKey == null || channelKey.isBlank()
        || info.channels() == null
        || info.channels().stream().noneMatch(channel -> channel != null
            && channelKey.equals(channel.key()) && channel.matchesProvider(provider))) {
      throw new ApplicationException(ErrorCode.INVALID_VALUE_EXCEPTION, "빌링키 발급 정보가 요청과 일치하지 않습니다.");
    }
    return info;
  }
}
