package retrivr.retrivrspring.application.service.admin.membership.pay.portone;

import retrivr.retrivrspring.domain.entity.membership.enumerate.PaymentProvider;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOnePaymentResponse;

public final class BillingKeyPaymentVerifier {

  public static final String CURRENCY_KRW = "KRW";

  private BillingKeyPaymentVerifier() {
  }

  public static boolean matches(
      PortOnePaymentResponse response,
      String paymentId,
      long amount,
      PaymentProvider provider,
      String billingKeyFingerprint
  ) {
    if (response == null || !response.hasPaymentId(paymentId)
        || !response.hasTotalAmount(amount) || !CURRENCY_KRW.equals(response.currency())
        || provider == null || billingKeyFingerprint == null || billingKeyFingerprint.isBlank()) {
      return false;
    }

    // 실패 응답은 PG에 도달하기 전에 발생할 수 있으므로 채널과 빌링키가 생략될 수 있다.
    boolean providerMatches = response.channel() == null
        ? response.isFailed()
        : response.channel().matchesProvider(provider);
    boolean billingKeyMatches = response.billingKey() == null
        ? response.isFailed()
        : BillingKeyFingerprint.matches(billingKeyFingerprint, response.billingKey());
    return providerMatches && billingKeyMatches;
  }

  public static boolean matchesSchedule(
      PortOnePaymentResponse response,
      String paymentId,
      long amount,
      PaymentProvider provider,
      String billingKeyFingerprint,
      String scheduleId
  ) {
    return matches(response, paymentId, amount, provider, billingKeyFingerprint)
        && scheduleId != null && !scheduleId.isBlank() && scheduleId.equals(response.scheduleId());
  }
}
