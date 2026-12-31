package retrivr.retrivrspring.infrastructure.payment.portone.data;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.OffsetDateTime;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PortOnePaymentSchedulesResponse(List<Schedule> items, PageInfo page) {

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Schedule(
      String status,
      String id,
      String paymentId,
      String billingKey,
      Long totalAmount,
      String currency,
      OffsetDateTime timeToPay,
      OffsetDateTime revokedAt
  ) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record PageInfo(Integer number, Integer size, Long totalCount) {
  }
}
