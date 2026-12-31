package retrivr.retrivrspring.application.service.admin.membership.pay.portone;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.global.error.ApplicationException;
import retrivr.retrivrspring.global.error.ErrorCode;
import retrivr.retrivrspring.infrastructure.payment.portone.PortOneClient;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOnePaymentResponse;

/** 웹훅 처리에서 공통으로 사용하는 결제 조회와 결제 ID/금액 검증을 담당한다. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PortOnePaymentService {

  private final PortOneClient portOneClient;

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
}
