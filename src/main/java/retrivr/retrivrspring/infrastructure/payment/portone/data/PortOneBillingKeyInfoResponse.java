package retrivr.retrivrspring.infrastructure.payment.portone.data;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PortOneBillingKeyInfoResponse(
    String status,
    String billingKey,
    String storeId,
    List<PortOneSelectedChannelResponse> channels,
    List<Method> methods
) {

  public Card card() {
    if (methods == null) {
      return null;
    }
    for (Method method : methods) {
      if (method == null) {
        continue;
      }
      if (method.card() != null) {
        return method.card();
      }
      if (method.method() != null && method.method().card() != null) {
        return method.method().card();
      }
    }
    return null;
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Method(
      String type,
      Card card,
      Method method
  ) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Card(
      String number,
      String issuer
  ) {

    public String maskedNumber() {
      if (number == null || !number.matches("[0-9*xX -]{1,32}")) {
        return null;
      }
      String digits = number.replaceAll("[^0-9]", "");
      if (number.matches(".*[*xX].*") && digits.length() <= 10) {
        return number;
      }
      return number.matches(".*[0-9]{4}$") ? "**** " + number.substring(number.length() - 4) : null;
    }
  }
}
