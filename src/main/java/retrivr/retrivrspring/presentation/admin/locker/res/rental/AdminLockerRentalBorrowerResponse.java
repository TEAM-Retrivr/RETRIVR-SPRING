package retrivr.retrivrspring.presentation.admin.locker.res.rental;

import io.swagger.v3.oas.annotations.media.Schema;
import com.fasterxml.jackson.databind.JsonNode;
import retrivr.retrivrspring.domain.entity.locker.embed.LockerBorrowerInfo;

@Schema(description = "관리자 조회용 사물함 대여자 정보")
public record AdminLockerRentalBorrowerResponse(
    @Schema(description = "대여자 이름", example = "홍길동")
    String name,
    @Schema(description = "대여자 전화번호 (프리미엄 아닐 시 null)", example = "010-1234-5678")
    String phone,
    @Schema(description = "대여자 이메일 (프리미엄일 시 null)", example = "borrower@example.com")
    String email,
    @Schema(description = "단체별 추가 신청 정보 (미입력 시 null)")
    JsonNode additionalInfo
) {
    public static AdminLockerRentalBorrowerResponse of(LockerBorrowerInfo borrowerInfo) {
        return new AdminLockerRentalBorrowerResponse(
            borrowerInfo.getName(),
            borrowerInfo.getPhone(),
            borrowerInfo.getEmail(),
            borrowerInfo.getAdditionalInfo()
        );
    }
}
