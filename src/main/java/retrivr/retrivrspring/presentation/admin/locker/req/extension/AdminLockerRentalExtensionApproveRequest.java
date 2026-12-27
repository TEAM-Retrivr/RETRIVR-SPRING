package retrivr.retrivrspring.presentation.admin.locker.req.extension;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

@Schema(description = "사물함 대여 연장 승인 요청")
public record AdminLockerRentalExtensionApproveRequest(
    @Schema(description = "승인할 연장 신청 ID 목록. 개별 처리는 하나, 일괄 처리는 여러 ID를 전달",
        example = "[\"550e8400-e29b-41d4-a716-446655440000\"]")
    @NotEmpty(message = "연장 신청 ID는 한 개 이상이어야 합니다.")
    List<@NotNull UUID> extensionIds,
    @Schema(description = "승인 처리자 이름", example = "관리자")
    String adminName
) {

}
