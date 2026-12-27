package retrivr.retrivrspring.presentation.admin.locker.res.extension;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;
import retrivr.retrivrspring.domain.entity.locker.Locker;
import retrivr.retrivrspring.domain.entity.locker.LockerRental;
import retrivr.retrivrspring.domain.entity.locker.LockerRentalExtension;
import retrivr.retrivrspring.domain.entity.locker.enumerate.LockerExtensionStatus;
import retrivr.retrivrspring.presentation.admin.locker.res.rental.AdminLockerRentalBorrowerResponse;

@Schema(description = "관리자 사물함 대여 연장 신청 목록 항목")
public record AdminLockerRentalExtensionResponse(
    @Schema(description = "연장 신청 ID", example = "550e8400-e29b-41d4-a716-446655440000")
    UUID extensionId,
    @Schema(description = "대여 ID", example = "550e8400-e29b-41d4-a716-446655440000")
    UUID rentalId,
    @Schema(description = "사물함 ID (사물함 삭제 시 null)", example = "550e8400-e29b-41d4-a716-446655440000")
    UUID lockerId,
    @Schema(description = "신청 당시 사물함 구역명", example = "본관 1층")
    String zoneName,
    @Schema(description = "신청 당시 사물함 라벨", example = "A-01")
    String lockerLabel,
    @Schema(description = "대여자 정보")
    AdminLockerRentalBorrowerResponse borrower,
    @Schema(description = "연장 신청 상태: REQUESTED(신청), APPROVED(승인), REJECTED(거절)", example = "REQUESTED")
    LockerExtensionStatus status,
    @Schema(description = "연장 신청 시각", example = "2026-12-14T09:00:00")
    LocalDateTime requestedAt,
    @Schema(description = "조회 시점의 현재 반납 예정일", example = "2027-01-14")
    LocalDate currentDueDate
) {
  public static AdminLockerRentalExtensionResponse of(LockerRentalExtension extension) {
    LockerRental rental = extension.getRental();
    Locker locker = rental.getLocker();
    return new AdminLockerRentalExtensionResponse(
        extension.getId(),
        rental.getId(),
        locker == null ? null : locker.getId(),
        rental.getZoneNameSnapshot(),
        rental.getLockerLabelSnapshot(),
        AdminLockerRentalBorrowerResponse.of(rental.getBorrower()),
        extension.getStatus(),
        extension.getRequestedAt(),
        rental.getDueDate()
    );
  }
}
