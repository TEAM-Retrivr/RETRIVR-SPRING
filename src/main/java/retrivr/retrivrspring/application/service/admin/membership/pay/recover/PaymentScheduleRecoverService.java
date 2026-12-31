package retrivr.retrivrspring.application.service.admin.membership.pay.recover;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.application.service.admin.membership.pay.portone.BillingKeyPaymentVerifier;
import retrivr.retrivrspring.application.service.admin.membership.pay.portone.PortOneWebhookService;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.PaymentScheduleService;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.PaymentScheduleTransactionService;
import retrivr.retrivrspring.application.service.admin.membership.pay.schedule.res.PaymentSchedulePreparation;
import retrivr.retrivrspring.domain.entity.membership.Payment;
import retrivr.retrivrspring.domain.entity.membership.Subscription;
import retrivr.retrivrspring.domain.repository.membership.payment.PaymentRepository;
import retrivr.retrivrspring.domain.repository.membership.subscription.SubscriptionRepository;
import retrivr.retrivrspring.global.error.ApplicationException;
import retrivr.retrivrspring.global.error.ErrorCode;
import retrivr.retrivrspring.infrastructure.payment.portone.PortOneClient;
import retrivr.retrivrspring.infrastructure.payment.portone.PortOneException;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOnePaymentSchedulesResponse.Schedule;

/** 스케줄러가 선택한 결제 예약의 재시도와 누락 예약 복구를 담당한다. */
@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class PaymentScheduleRecoverService {

  private final PaymentRepository paymentRepository;
  private final SubscriptionRepository subscriptionRepository;
  private final PaymentScheduleService paymentScheduleService;
  private final PaymentScheduleTransactionService paymentScheduleTransactionService;
  private final PortOneClient portOneClient;
  private final PortOneWebhookService webhookService;

  public void recover(String paymentId) {
    Payment payment = paymentRepository.findById(paymentId).orElse(null);
    if (payment == null) {
      return;
    }
    if (payment.isSchedulePending() || payment.isScheduleUnknown()) {
      recoverScheduleRequest(paymentScheduleTransactionService.prepareRequestRetry(paymentId));
      return;
    }
    if (payment.isScheduled() && payment.getScheduledBillingAt() != null
        && !payment.getScheduledBillingAt().isAfter(LocalDateTime.now())) {
      reconcileScheduledPayment(payment);
    }
  }

  private void recoverScheduleRequest(PaymentSchedulePreparation preparation) {
    if (preparation.alreadyScheduled()) {
      return;
    }
    if (preparation.billingAt() == null) {
      paymentScheduleTransactionService.markRequestUnknown(preparation.paymentId(), "예약 결제 시각이 없습니다.");
      return;
    }
    Optional<Schedule> existing;
    try {
      existing = findExistingSchedule(preparation);
    } catch (PortOneException exception) {
      paymentScheduleTransactionService.markRequestUnknown(preparation.paymentId(), exception.getMessage());
      return;
    }

    if (existing.isEmpty()) {
      requestFutureSchedule(preparation);
      return;
    }

    Schedule schedule = existing.get();
    switch (schedule.status()) {
      case "REVOKED" -> {
        LocalDateTime revokedAt = schedule.revokedAt() != null
            ? schedule.revokedAt().atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()
            : LocalDateTime.now();
        paymentScheduleTransactionService.resolveRevokedRequest(preparation.paymentId(), schedule.id(), revokedAt);
      }
      case "SCHEDULED", "STARTED", "PENDING", "SUCCEEDED", "FAILED" -> {
        paymentScheduleTransactionService.completeRequest(preparation.paymentId(), schedule.id());
        if (!preparation.billingAt().isAfter(LocalDateTime.now())
            || "SUCCEEDED".equals(schedule.status()) || "FAILED".equals(schedule.status())) {
          paymentRepository.findById(preparation.paymentId()).ifPresent(this::reconcileScheduledPayment);
        }
      }
      default -> paymentScheduleTransactionService.markRequestUnknown(
          preparation.paymentId(), "지원하지 않는 PortOne 예약 상태입니다. status=" + schedule.status()
      );
    }
  }

  private void requestFutureSchedule(PaymentSchedulePreparation preparation) {
    if (preparation.alreadyScheduled()) {
      return;
    }
    if (!preparation.billingAt().isAfter(LocalDateTime.now())) {
      // 지난 시각에 대한 신규 예약은 요청하지 않는다. 원격 조회 결과와 상태는 운영자가 확인할 수 있다.
      paymentScheduleTransactionService.markRequestUnknown(preparation.paymentId(), "예약 결제 시각이 지났습니다.");
      return;
    }
    paymentScheduleService.requestWithPreparedSchedule(preparation);
  }

  private Optional<Schedule> findExistingSchedule(PaymentSchedulePreparation preparation) {
    OffsetDateTime billingAt = preparation.billingAt().atZone(ZoneId.systemDefault()).toOffsetDateTime();
    List<Schedule> matches = portOneClient.getPaymentSchedules(
        preparation.billingKey(), billingAt.minusSeconds(2), billingAt.plusSeconds(2)
    ).stream().filter(schedule -> preparation.paymentId().equals(schedule.paymentId())).toList();

    if (matches.isEmpty()) {
      return Optional.empty();
    }
    Schedule schedule = matches.getFirst();
    if (matches.size() != 1 || schedule.id() == null || schedule.id().isBlank() || schedule.status() == null
        || !preparation.billingKey().equals(schedule.billingKey())
        || schedule.totalAmount() == null || schedule.totalAmount() != preparation.amount()
        || !BillingKeyPaymentVerifier.CURRENCY_KRW.equals(schedule.currency())
        || schedule.timeToPay() == null || !schedule.timeToPay().toInstant().truncatedTo(ChronoUnit.SECONDS)
            .equals(billingAt.toInstant().truncatedTo(ChronoUnit.SECONDS))) {
      throw new PortOneException("PortOne에서 조회한 결제 예약 정보가 요청과 일치하지 않습니다.");
    }
    return Optional.of(schedule);
  }

  private void reconcileScheduledPayment(Payment payment) {
    if (!payment.isScheduled()) {
      return;
    }
    Subscription subscription = subscriptionRepository.findByOrganization(payment.getOrganization()).orElse(null);
    if (subscription == null || !subscription.isActive() || payment.getScheduledBillingAt() == null
        || !payment.getScheduledBillingAt().equals(subscription.getNextBillingAt())
        || payment.getPortOneScheduleId() == null
        || !payment.getPortOneScheduleId().equals(subscription.getPaymentScheduleId())) {
      log.warn("현재 구독과 예약 결제 정보 불일치. paymentId={}", payment.getId());
      return;
    }
    try {
      // 정상 웹훅 처리와 동일한 조회·검증·완료 로직을 재사용한다.
      webhookService.handleScheduledPaymentSuccess(payment.getId());
    } catch (PortOneException exception) {
      log.warn("예약 결제 결과 미확정. paymentId={}", payment.getId());
    }
  }

  public void recoverMissingSchedule(String subscriptionId) {
    Subscription subscription = subscriptionRepository.findById(subscriptionId).orElse(null);
    if (subscription != null && subscription.isActive() && subscription.getNextBillingAt() != null
        && subscription.getNextBillingAt().isAfter(LocalDateTime.now())) {
      PaymentSchedulePreparation preparation;
      try {
        preparation = paymentScheduleService.prepareNextBillingSchedule(subscriptionId);
      } catch (ApplicationException exception) {
        if (exception.getErrorCode() == ErrorCode.PAYMENT_CONFIRMATION_PENDING) {
          // 조회 직후 이전 예약 취소가 시작된 경우 다음 스케줄러 실행에서 다시 확인한다.
          return;
        }
        throw exception;
      }
      // 이미 준비된 결제가 있다면 새 예약 요청과 기존 예약 복구를 구분한다.
      if (preparation.newlyCreated()) {
        requestFutureSchedule(preparation);
      } else {
        recoverScheduleRequest(preparation);
      }
    }
  }
}
