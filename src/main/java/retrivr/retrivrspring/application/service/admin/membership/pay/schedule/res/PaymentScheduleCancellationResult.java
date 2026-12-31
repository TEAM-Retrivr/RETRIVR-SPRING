package retrivr.retrivrspring.application.service.admin.membership.pay.schedule.res;

public enum PaymentScheduleCancellationResult {
  NOT_REQUIRED,
  CANCELED,
  PAYMENT_FAILED,
  COMPENSATION_REQUIRED,
  PAYMENT_ALREADY_COMPLETED,
  REFUNDED,
  UNKNOWN;

  public boolean canScheduleNextBilling() {
    return this == NOT_REQUIRED || this == CANCELED || this == PAYMENT_FAILED || this == REFUNDED;
  }
}
