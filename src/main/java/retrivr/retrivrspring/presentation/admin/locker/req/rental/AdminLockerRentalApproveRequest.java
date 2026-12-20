package retrivr.retrivrspring.presentation.admin.locker.req.rental;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

@Schema(description = "사물함 대여 신청 승인 요청")
public record AdminLockerRentalApproveRequest(
    @Schema(description = "승인할 대여 ID 목록. 개별 처리는 하나, 일괄 처리는 여러 ID를 전달",
        example = "[\"550e8400-e29b-41d4-a716-446655440000\"]")
    List<UUID> rentalIds,
    @NotBlank(message = "관리자 이름은 필수입니다.")
    @Size(max = 100, message = "관리자 이름은 100자 이하로 입력해주세요.")
    @Schema(description = "승인 처리자 이름", example = "관리자", maxLength = 100,
        requiredMode = Schema.RequiredMode.REQUIRED)
    String adminNameToApprove
) {

}
