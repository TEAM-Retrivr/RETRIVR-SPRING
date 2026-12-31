package retrivr.retrivrspring.infrastructure.payment.portone.data;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.OffsetDateTime;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PortOnePaymentScheduleResponse(
    String status,
    String id,
    String paymentId,
    OffsetDateTime revokedAt
) {

  public boolean isRevoked() {
    return "REVOKED".equals(status);
  }
}
