package retrivr.retrivrspring.infrastructure.payment.portone.data;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.Locale;
import retrivr.retrivrspring.domain.entity.membership.enumerate.PaymentProvider;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PortOneSelectedChannelResponse(
    String type,
    String id,
    String key,
    String name,
    String pgProvider,
    String pgMerchantId
) {
  public PaymentProvider resolveProvider() {
    return PaymentProvider.valueOf(pgProvider.toUpperCase());
  }

  public boolean matchesProvider(PaymentProvider expected) {
    if (pgProvider == null || expected == null) {
      return false;
    }
    String provider = pgProvider.toUpperCase(Locale.ROOT);
    return switch (expected) {
      case KAKAOPAY -> "KAKAOPAY".equals(provider);
      case TOSSPAY -> "TOSSPAY".equals(provider) || "TOSSPAY_V2".equals(provider);
      case KGINICIS -> "KGINICIS".equals(provider) || "INICIS".equals(provider)
          || "HTML5_INICIS".equals(provider) || "INICIS_V2".equals(provider)
          || "INICIS_UNIFIED".equals(provider);
    };
  }
}
