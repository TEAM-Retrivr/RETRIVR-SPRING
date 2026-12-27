package retrivr.retrivrspring.presentation.admin.locker.req.rental;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

@Schema(description = "사물함 대여 신청 거절 요청 (현재 거절 사유 입력은 지원하지 않음)")
public record AdminLockerRentalRejectRequest(
    @Schema(description = "거절할 대여 ID 목록. 개별 처리는 하나, 일괄 처리는 여러 ID를 전달",
        example = "[\"550e8400-e29b-41d4-a716-446655440000\"]")
    List<UUID> rentalIds,
    @Schema(description = "거절 처리자 이름", example = "관리자")
    String adminNameToReject
) {

}
