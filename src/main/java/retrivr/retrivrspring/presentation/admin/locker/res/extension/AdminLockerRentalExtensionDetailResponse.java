package retrivr.retrivrspring.presentation.admin.locker.res.extension;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.LocalDateTime;
import retrivr.retrivrspring.domain.entity.locker.LockerPolicy;
import retrivr.retrivrspring.domain.entity.locker.LockerRentalExtension;

@Schema(description = "관리자 사물함 대여 연장 신청 상세 응답")
public record AdminLockerRentalExtensionDetailResponse(
    @Schema(description = "연장 신청, 대여자 및 사물함 정보")
    AdminLockerRentalExtensionResponse extension,
    @Schema(description = "연장 신청 순번", example = "1")
    long sequence,
    @Schema(description = "신청 당시 연장 전 반납 예정일", example = "2027-01-14")
    LocalDate previousDueDate,
    @Schema(description = "신청한 연장 후 반납 예정일 (승인 시 적용)", example = "2027-02-14")
    LocalDate newDueDate,
    @Schema(description = "현재 단체 정책의 최대 연장 횟수에서 승인된 연장 횟수를 뺀 값 (최소 0)", example = "2")
    Integer remainingExtensionCount,
    @Schema(description = "승인 시각 (미승인 시 null)")
    LocalDateTime approvedAt,
    @Schema(description = "승인 처리자 (미승인 시 null)")
    String approvedBy,
    @Schema(description = "거절 시각 (미거절 시 null)")
    LocalDateTime rejectedAt,
    @Schema(description = "거절 처리자 (미거절 시 null)")
    String rejectedBy
) {
  public static AdminLockerRentalExtensionDetailResponse of(
      LockerRentalExtension extension, LockerPolicy policy
  ) {
    return new AdminLockerRentalExtensionDetailResponse(
        AdminLockerRentalExtensionResponse.of(extension),
        extension.getSequence(),
        extension.getPreviousDueDate(),
        extension.getNewDueDate(),
        Math.max(0, policy.getMaxExtensionCount() - extension.getRental().getExtensionCount()),
        extension.getApprovedAt(),
        extension.getApprovedBy(),
        extension.getRejectedAt(),
        extension.getRejectedBy()
    );
  }
}
