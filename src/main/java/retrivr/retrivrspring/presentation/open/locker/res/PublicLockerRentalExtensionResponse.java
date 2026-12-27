package retrivr.retrivrspring.presentation.open.locker.res;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;
import retrivr.retrivrspring.domain.entity.locker.enumerate.LockerExtensionStatus;

@Schema(description = "연장 신청 생성 결과. 승인 전까지 현재 반납일은 유지")
public record PublicLockerRentalExtensionResponse(
    @Schema(description = "연장 신청 ID")
    UUID extensionId,
    @Schema(description = "대여 ID")
    UUID rentalId,
    @Schema(description = "연장 신청 상태")
    LockerExtensionStatus status,
    @Schema(description = "신청 시각")
    LocalDateTime requestedAt,
    @Schema(description = "현재 반납 예정일")
    LocalDate previousDueDate,
    @Schema(description = "승인 시 적용할 반납 예정일")
    LocalDate newDueDate
) {
}
