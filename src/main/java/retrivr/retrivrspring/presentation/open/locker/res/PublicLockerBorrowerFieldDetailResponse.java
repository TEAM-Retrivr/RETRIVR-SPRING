package retrivr.retrivrspring.presentation.open.locker.res;

import java.util.List;
import io.swagger.v3.oas.annotations.media.Schema;
import retrivr.retrivrspring.domain.entity.locker.LockerBorrowerField;
import retrivr.retrivrspring.domain.entity.membership.enumerate.MembershipLevel;

@Schema(description = "사물함 대여 정책 및 신청 입력 항목")
public record PublicLockerBorrowerFieldDetailResponse(
    @Schema(description = "승인일 기준 대여 일수")
    int rentalDays,
    @Schema(description = "대여 시작일")
    String rentalStartDate,
    @Schema(description = "대여 만료일")
    String rentalExpirationDate,
    @Schema(description = "유의사항")
    String term,
    @Schema(description = "유의사항 버전.")
    Long termsVersion,
    @Schema(description = "단체 멤버십 등급")
    MembershipLevel membershipLevel,
    @Schema(description = "추가 입력 항목")
    List<LockerBorrowerRequirement> borrowerRequirements
) {

  public record LockerBorrowerRequirement(
      @Schema(description = "입력 항목 라벨. renterFields의 key로 사용") String label,
      @Schema(description = "필수 여부") boolean required
  ) {

    public static LockerBorrowerRequirement from(LockerBorrowerField field) {
      return new LockerBorrowerRequirement(
          field.getLabel(),
          field.isRequired()
      );
    }
  }
}
