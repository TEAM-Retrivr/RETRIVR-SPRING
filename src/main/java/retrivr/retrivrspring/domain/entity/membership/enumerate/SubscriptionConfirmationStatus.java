package retrivr.retrivrspring.domain.entity.membership.enumerate;

/** 외부 결제·예약 결과 및 해당 요청의 완료 여부. 요청 이력이 없으면 null. */
public enum SubscriptionConfirmationStatus {
  PENDING,
  SUCCEEDED,
  FAILED
}
