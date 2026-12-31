package retrivr.retrivrspring.infrastructure.payment.portone;

import java.util.Set;
import lombok.Getter;
import retrivr.retrivrspring.global.error.InfraException;
import retrivr.retrivrspring.global.error.ErrorCode;

@Getter
public class PortOneException extends InfraException {

  private static final Set<String> BILLING_KEY_REJECTION_TYPES = Set.of(
      "BILLING_KEY_NOT_FOUND",
      "BILLING_KEY_ALREADY_DELETED",
      "INVALID_REQUEST",
      "SUM_OF_PARTS_EXCEEDS_TOTAL_AMOUNT"
  );

  private final Integer httpStatus;
  private final String errorType;

  public PortOneException(String detail) {
    super(ErrorCode.PAYMENT_FAILED, detail);
    this.httpStatus = null;
    this.errorType = null;
  }

  public PortOneException(String detail, Throwable cause) {
    super(ErrorCode.PAYMENT_FAILED, detail, cause);
    this.httpStatus = null;
    this.errorType = null;
  }

  public PortOneException(String detail, int httpStatus, String errorType, Throwable cause) {
    super(ErrorCode.PAYMENT_FAILED, detail, cause);
    this.httpStatus = httpStatus;
    this.errorType = errorType;
  }

  public boolean isDefinitiveScheduleRejection() {
    return isDefinitiveBillingKeyRejection();
  }

  public boolean isDefinitiveChargeRejection() {
    return isDefinitiveBillingKeyRejection();
  }

  public boolean isPaymentNotFound() {
    return httpStatus != null && httpStatus == 404 && "PAYMENT_NOT_FOUND".equals(errorType);
  }

  private boolean isDefinitiveBillingKeyRejection() {
    return httpStatus != null
        && errorType != null
        && BILLING_KEY_REJECTION_TYPES.contains(errorType)
        && (httpStatus == 400 || httpStatus == 404 || httpStatus == 422
            || (httpStatus == 409 && "BILLING_KEY_ALREADY_DELETED".equals(errorType)));
  }
}
