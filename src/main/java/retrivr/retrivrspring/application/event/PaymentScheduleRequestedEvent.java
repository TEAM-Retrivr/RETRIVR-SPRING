package retrivr.retrivrspring.application.event;

import java.time.LocalDateTime;

public record PaymentScheduleRequestedEvent(
    String subscriptionId,
    LocalDateTime billingAt
) {
}
