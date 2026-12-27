package retrivr.retrivrspring.presentation.admin.locker.res.rental;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Schema(description = "사물함 대여 승인·거절·반납 처리 결과. 일부 항목이 실패하거나 건너뛰어져도 항목별 결과를 반환")
public record AdminLockerRentalActionResponse(
    @Schema(description = "처리에 성공한 대여 ID 목록 (연장 신청 ID가 아님)",
        example = "[\"550e8400-e29b-41d4-a716-446655440000\"]")
    List<UUID> successfulRentalIds,
    @Schema(description = "처리에 실패한 대여 ID 및 도메인 오류 사유 목록")
    List<LockerRentalActionFailReason> failedRentalIds,
    @Schema(description = "처리를 건너뛴 대여 ID 및 사유 목록")
    List<LockerRentalActionSkippedReason> skippedRentalIds,
    @Schema(description = "처리자 이름", example = "관리자")
    String adminNameToDecide,
    @Schema(description = "처리 시각", example = "2026-12-14T10:00:00")
    LocalDateTime decisionDate
) {
  @Schema(name = "AdminLockerRentalActionFailure", description = "처리 실패 항목")
  public record LockerRentalActionFailReason(
      @Schema(description = "대여 ID (연장 신청 ID가 아님)", example = "550e8400-e29b-41d4-a716-446655440000")
      UUID id,
      @Schema(description = "실패 사유 (예: 현재 상태에서 처리할 수 없음)")
      String reason
  ) {
  }

  @Schema(name = "AdminLockerRentalActionSkipped", description = "처리를 건너뛴 항목")
  public record LockerRentalActionSkippedReason(
      @Schema(description = "대여 ID (연장 신청 ID가 아님)", example = "550e8400-e29b-41d4-a716-446655440000")
      UUID id,
      @Schema(description = "건너뛴 사유 (예: 처리 대상 조회 누락 또는 연장 신청 없음)")
      String reason
  ) {
  }
}
