package retrivr.retrivrspring.presentation.admin.locker.res.rental;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "관리자 사물함 대여 신청 목록 응답")
public record AdminLockerRentalListResponse(
    @Schema(description = "대여 신청 목록 (조회 결과가 없으면 빈 배열)")
    List<AdminLockerRentalResponse> rentals
) {
}
