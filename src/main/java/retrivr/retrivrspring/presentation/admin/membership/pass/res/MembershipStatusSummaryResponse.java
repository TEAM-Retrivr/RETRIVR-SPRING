package retrivr.retrivrspring.presentation.admin.membership.pass.res;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import retrivr.retrivrspring.domain.entity.membership.Coupon;
import retrivr.retrivrspring.domain.entity.membership.MembershipPass;
import retrivr.retrivrspring.domain.entity.membership.Payment;
import retrivr.retrivrspring.domain.entity.membership.Subscription;
import retrivr.retrivrspring.domain.entity.membership.enumerate.MembershipLevel;
import retrivr.retrivrspring.domain.entity.membership.enumerate.SubscriptionPlan;
import retrivr.retrivrspring.domain.entity.membership.enumerate.SubscriptionConfirmationStatus;

public record MembershipStatusSummaryResponse(
    boolean subscribed,
    MembershipLevel level,
    SubscriptionPlan subscriptionPlan,
    String passType,
    CouponInfo couponInfo,
    SubscriptionInfo subscriptionInfo,
    LocalDate startAt,
    LocalDate endAt,
    LocalDate nextBillingAt,
    Long payedAmount,
    @JsonInclude(JsonInclude.Include.ALWAYS)
    @Schema(description = "최근 구독 시작의 결제 또는 첫 결제 예약 확인 상태. 요청 이력이 없거나 과거 결과 확인 불가 시 null", nullable = true)
    SubscriptionConfirmationStatus paymentConfirmationStatus,
    @JsonInclude(JsonInclude.Include.ALWAYS)
    @Schema(description = "최근 사용자 구독 해지 확인 상태. 해지 요청 이력이 없거나 과거 결과 확인 불가 시 null", nullable = true)
    SubscriptionConfirmationStatus cancellationStatus
) {

  public record CouponInfo(
      String couponName,
      String couponDescription
  ) {

  }

  public record SubscriptionInfo(
      String subscriptionName
  ) {

  }

  public MembershipStatusSummaryResponse withConfirmationStatuses(
      SubscriptionConfirmationStatus paymentConfirmationStatus,
      SubscriptionConfirmationStatus cancellationStatus
  ) {
    return new MembershipStatusSummaryResponse(
        subscribed, level, subscriptionPlan, passType, couponInfo, subscriptionInfo,
        startAt, endAt, nextBillingAt, payedAmount, paymentConfirmationStatus, cancellationStatus
    );
  }

  public static MembershipStatusSummaryResponse freePlan() {
    return new MembershipStatusSummaryResponse(
        false,
        MembershipLevel.FREE,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        0L,
        null,
        null
    );
  }

  public static MembershipStatusSummaryResponse subscribedPlan(
      MembershipPass membershipPass
  ) {
    Payment payment = membershipPass.getPaymentOrThrow();
    Subscription subscription = membershipPass.getSubscriptionOrThrow();

    String subscriptionName = "";
    String passType = "";
    if (payment.getPlan() == SubscriptionPlan.MONTHLY) {
      subscriptionName = "월간 구독 이용권";
      passType = "월간 구독";
    }
    else {
      subscriptionName = "연간 구독 이용권";
      passType = "연간 구독";
    }

    LocalDate nextBillingAt = subscription.getNextBillingAt() != null ? LocalDate.from(subscription.getNextBillingAt()) : null;

    return new MembershipStatusSummaryResponse(
        subscription.isActive(),
        membershipPass.getLevel(),
        subscription.getPlan(),
        passType,
        null,
        new SubscriptionInfo(subscriptionName),
        LocalDate.from(membershipPass.getStartAt()),
        LocalDate.from(membershipPass.getEndAt()),
        nextBillingAt,
        payment.getAmount(),
        null,
        null
    );
  }

  public static MembershipStatusSummaryResponse couponPlanWithSubscription(
      MembershipPass membershipPass,
      Subscription subscription
  ) {
    Coupon coupon = membershipPass.getCouponRegistrationOrThrow()
        .getCoupon();

    LocalDate nextBillingAt = subscription.getNextBillingAt() != null ? LocalDate.from(subscription.getNextBillingAt()) : null;

    return new MembershipStatusSummaryResponse(
        subscription.isActive(),
        membershipPass.getLevel(),
        subscription.getPlan(),
        "쿠폰 사용",
        new CouponInfo(coupon.getName(), coupon.getDescription()),
        null,
        LocalDate.from(membershipPass.getStartAt()),
        LocalDate.from(membershipPass.getEndAt()),
        nextBillingAt,
        0L,
        null,
        null
    );
  }

  public static MembershipStatusSummaryResponse couponPlanWithoutSubscription(
      MembershipPass membershipPass
  ) {
    Coupon coupon = membershipPass.getCouponRegistration().getCoupon();
    return new MembershipStatusSummaryResponse(
        false,
        membershipPass.getLevel(),
        null,
        "쿠폰 사용",
        new CouponInfo(coupon.getName(), coupon.getDescription()),
        null,
        LocalDate.from(membershipPass.getStartAt()),
        LocalDate.from(membershipPass.getEndAt()),
        null,
        0L,
        null,
        null
    );
  }
}
