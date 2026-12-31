package retrivr.retrivrspring.infrastructure.payment.portone;

import java.time.OffsetDateTime;
import java.util.List;
import retrivr.retrivrspring.domain.entity.membership.enumerate.PaymentProvider;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneBillingKeyInfoResponse;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneBillingKeyPaymentRequest;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneBillingKeyPaymentResponse;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneCancelScheduledPaymentRequest;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneCancelScheduledPaymentResponse;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneCancelPaymentRequest;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneCancelPaymentResponse;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOnePaymentResponse;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOnePaymentScheduleResponse;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOnePaymentSchedulesResponse.Schedule;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneScheduleBillingPaymentRequest;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneScheduleBillingPaymentResponse;

public interface PortOneClient {

  PortOneBillingKeyPaymentResponse chargeBillingKey(
      PortOneBillingKeyPaymentRequest request,
      PaymentProvider provider
  );

  PortOneScheduleBillingPaymentResponse scheduleBillingPayment(
      PortOneScheduleBillingPaymentRequest request,
      PaymentProvider provider
  );

  PortOneCancelScheduledPaymentResponse cancelScheduledPayment(
      PortOneCancelScheduledPaymentRequest request
  );

  PortOneCancelPaymentResponse cancelPayment(
      String paymentId,
      PortOneCancelPaymentRequest request
  );

  PortOnePaymentResponse getPayment(String paymentId);

  PortOneBillingKeyInfoResponse getBillingKeyInfo(String billingKey);

  PortOnePaymentScheduleResponse getPaymentSchedule(String scheduleId);

  List<Schedule> getPaymentSchedules(
      String billingKey, OffsetDateTime from, OffsetDateTime until
  );
}
