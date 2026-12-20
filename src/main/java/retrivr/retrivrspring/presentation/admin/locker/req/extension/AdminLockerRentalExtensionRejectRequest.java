package retrivr.retrivrspring.presentation.admin.locker.req.extension;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

@Schema(description = "사물함 대여 연장 거절 요청 (현재 거절 사유 입력은 지원하지 않음)")
public record AdminLockerRentalExtensionRejectRequest(
    @Schema(description = "거절할 연장 신청 ID 목록. 개별 처리는 하나, 일괄 처리는 여러 ID를 전달",
        example = "[\"550e8400-e29b-41d4-a716-446655440000\"]")
    @NotEmpty(message = "연장 신청 ID는 한 개 이상이어야 합니다.")
    List<@NotNull UUID> extensionIds,
    @Schema(description = "거절 처리자 이름", example = "관리자")
    String adminName
) {

}
