package retrivr.retrivrspring.presentation.open.locker;

import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import retrivr.retrivrspring.application.service.open.PublicLockerRentalService;
import retrivr.retrivrspring.global.error.ErrorCode;
import retrivr.retrivrspring.global.swagger.annotation.ApiErrorCodeExamples;
import retrivr.retrivrspring.presentation.open.locker.req.PublicLockerRentalRequest;
import retrivr.retrivrspring.presentation.open.locker.res.PublicLockerBorrowerFieldDetailResponse;
import retrivr.retrivrspring.presentation.open.locker.res.PublicLockerRentalRequestResponse;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/public/v2")
@SecurityRequirements
@Tag(name = "Public API / Locker Rental", description = "대여자 사물함 대여 신청 API")
public class PublicLockerRentalController {

  private final PublicLockerRentalService rentalService;

  @GetMapping("/lockers/{lockerId}/borrower-field-info")
  @Operation(summary = "BOR-004 사물함 대여 정책 및 입력 항목 조회")
  @ApiErrorCodeExamples({ErrorCode.LOCKER_NOT_FOUND, ErrorCode.NOT_FOUND_ORGANIZATION,
      ErrorCode.LOCKER_POLICY_NOT_FOUND})
  public PublicLockerBorrowerFieldDetailResponse getLockerBorrowerFieldInfo(
      @PathVariable UUID lockerId
  ) {
    return rentalService.getLockerRentalBorrowerFieldInfo(lockerId);
  }

  @PostMapping("/lockers/{lockerId}/rentals")
  @Operation(summary = "BOR-005 사물함 대여 신청",
      description = "현재 유의사항 동의와 본인 인증을 검증하고 REQUESTED 신청을 생성합니다. 동일 사물함의 동시 신청은 잠금 및 DB 제약으로 차단합니다.")
  @ApiErrorCodeExamples({ErrorCode.LOCKER_NOT_FOUND, ErrorCode.NOT_FOUND_ORGANIZATION,
      ErrorCode.LOCKER_POLICY_NOT_FOUND, ErrorCode.LOCKER_RENTAL_UNAVAILABLE,
      ErrorCode.LOCKER_TERMS_NOT_AGREED, ErrorCode.ILLEGAL_LOCKER_BORROWER_LABEL,
      ErrorCode.BAD_REQUEST_EXCEPTION, ErrorCode.INVALID_VALUE_EXCEPTION,
      ErrorCode.NOT_FOUND_PHONE_VERIFICATION_TOKEN, ErrorCode.PHONE_VERIFICATION_TOKEN_MISMATCH,
      ErrorCode.PHONE_VERIFICATION_PURPOSE_MISMATCH, ErrorCode.EXPIRED_PHONE_VERIFICATION_TOKEN,
      ErrorCode.BORROW_EMAIL_VERIFICATION_TOKEN_NOT_FOUND,
      ErrorCode.BORROW_EMAIL_VERIFICATION_TOKEN_MISMATCH,
      ErrorCode.BORROW_EMAIL_VERIFICATION_TOKEN_EXPIRED, ErrorCode.INVALID_PHONE_NUMBER_EXCEPTION})
  public PublicLockerRentalRequestResponse rentLocker(
      @Valid @RequestBody PublicLockerRentalRequest request,
      @PathVariable UUID lockerId
  ) {
    return rentalService.rentLockerRequest(request, lockerId);
  }
}
