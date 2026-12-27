package retrivr.retrivrspring.presentation.admin.locker.res.rental;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;
import retrivr.retrivrspring.domain.entity.locker.Locker;
import retrivr.retrivrspring.domain.entity.locker.LockerRental;
import retrivr.retrivrspring.domain.entity.locker.LockerZone;
import retrivr.retrivrspring.domain.entity.locker.embed.LockerBorrowerInfo;
import retrivr.retrivrspring.domain.entity.locker.enumerate.LockerRentalStatus;

@Schema(description = "관리자 사물함 대여 목록 항목")
public record AdminLockerRentalResponse(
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
    @Schema(description = "대여 상태: REQUESTED(신청), APPROVED(대여 중), REJECTED(거절), RETURNED(반납)", example = "REQUESTED")
    LockerRentalStatus status,
    @Schema(description = "대여 신청 시각", example = "2026-12-14T09:00:00")
    LocalDateTime requestedAt,
    @Schema(description = "대여 시작일 (승인 전 null)", example = "2026-12-14")
    LocalDate startDate,
    @Schema(description = "현재 반납 예정일 (승인 전 null)", example = "2027-01-14")
    LocalDate dueDate
) {
    public static AdminLockerRentalResponse of(LockerRental rental) {
        Locker locker = rental.getLocker();
        LockerZone zone = locker.getZone();
        LockerBorrowerInfo borrower = rental.getBorrower();
        return new AdminLockerRentalResponse(
            rental.getId(),
            locker.getId(),
            zone.getName(),
            locker.getLabel(),
            AdminLockerRentalBorrowerResponse.of(borrower),
            rental.getStatus(),
            rental.getRequestedAt(),
            rental.getStartDate(),
            rental.getDueDate()
        );
    }
}
