package retrivr.retrivrspring.presentation.admin.locker.res.rental;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import retrivr.retrivrspring.domain.entity.locker.LockerRental;
import retrivr.retrivrspring.domain.entity.locker.LockerRentalExtension;
import retrivr.retrivrspring.domain.entity.locker.enumerate.LockerExtensionStatus;

@Schema(description = "관리자 사물함 대여 상세 응답")
public record AdminLockerRentalDetailResponse(
    @Schema(description = "대여자, 신청 상태 및 대여 기간 정보")
    AdminLockerRentalResponse rental,
    @Schema(description = "대여 승인 시각 (미승인 시 null)")
    LocalDateTime approvedAt,
    @Schema(description = "대여 승인 처리자 (미승인 시 null)")
    String approvedBy,
    @Schema(description = "대여 거절 시각 (미거절 시 null)")
    LocalDateTime rejectedAt,
    @Schema(description = "대여 거절 처리자 (미거절 시 null)")
    String rejectedBy,
    @Schema(description = "반납 처리 시각 (미반납 시 null)")
    LocalDateTime returnedAt,
    @Schema(description = "반납 처리자 (미반납 시 null)")
    String returnedBy,
    @Schema(description = "승인된 연장 횟수", example = "1")
    int extensionCount,
    @Schema(description = "연장 신청 및 처리 이력 (없으면 빈 배열)")
    List<ExtensionHistory> extensionHistory
) {

    public static AdminLockerRentalDetailResponse of(LockerRental rental, List<LockerRentalExtension> extensions) {
        return new AdminLockerRentalDetailResponse(
            AdminLockerRentalResponse.of(rental),
            rental.getApprovedAt(),
            rental.getApprovedBy(),
            rental.getRejectedAt(),
            rental.getRejectedBy(),
            rental.getReturnedAt(),
            rental.getReturnedBy(),
            rental.getExtensionCount(),
            extensions.stream()
                .map(AdminLockerRentalDetailResponse.ExtensionHistory::of)
                .toList()
        );
    }

    @Schema(name = "AdminLockerRentalExtensionHistory", description = "사물함 대여 연장 이력")
    public record ExtensionHistory(
        @Schema(description = "연장 신청 ID", example = "550e8400-e29b-41d4-a716-446655440000")
        UUID extensionId,
        @Schema(description = "연장 신청 상태", example = "APPROVED")
        LockerExtensionStatus status,
        @Schema(description = "연장 신청 순번", example = "1")
        long sequence,
        @Schema(description = "연장 신청 시각", example = "2026-12-20T09:00:00")
        LocalDateTime requestedAt,
        @Schema(description = "연장 전 반납 예정일", example = "2027-01-14")
        LocalDate previousDueDate,
        @Schema(description = "연장 후 반납 예정일", example = "2027-02-14")
        LocalDate newDueDate,
        @Schema(description = "연장 승인 시각 (미승인 시 null)", example = "2026-12-20T10:00:00")
        LocalDateTime approvedAt,
        @Schema(description = "연장 승인 처리자 (미승인 시 null)", example = "관리자")
        String approvedBy,
        @Schema(description = "연장 거절 시각 (미거절 시 null)")
        LocalDateTime rejectedAt,
        @Schema(description = "연장 거절 처리자 (미거절 시 null)")
        String rejectedBy
    ) {
      public static ExtensionHistory of(LockerRentalExtension extension) {
          return new ExtensionHistory(
              extension.getId(),
              extension.getStatus(),
              extension.getSequence(),
              extension.getRequestedAt(),
              extension.getPreviousDueDate(),
              extension.getNewDueDate(),
              extension.getApprovedAt(),
              extension.getApprovedBy(),
              extension.getRejectedAt(),
              extension.getRejectedBy()
          );
      }
    }
}
