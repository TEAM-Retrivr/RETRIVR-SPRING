package retrivr.retrivrspring.presentation.open.locker.res;

import java.time.LocalDateTime;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "사물함 대여 신청 결과 (REQUESTED)")
public record PublicLockerRentalRequestResponse(
    @Schema(description = "생성된 대여 ID. 연장 신청 경로의 rentalId로 사용")
    String lockerRentalId,
    @Schema(description = "신청 시각")
    LocalDateTime requestedAt
) {

}
