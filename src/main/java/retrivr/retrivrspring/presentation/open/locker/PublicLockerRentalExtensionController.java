package retrivr.retrivrspring.presentation.open.locker;

import java.util.UUID;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import retrivr.retrivrspring.presentation.open.locker.req.PublicLockerRentalExtensionRequest;
import retrivr.retrivrspring.application.service.open.PublicLockerRentalExtensionService;
import retrivr.retrivrspring.global.error.ErrorCode;
import retrivr.retrivrspring.global.swagger.annotation.ApiErrorCodeExamples;
import retrivr.retrivrspring.presentation.open.locker.res.PublicLockerRentalExtensionResponse;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/public/v2")
@SecurityRequirements
@Tag(name = "Public API / Locker Rental Extension", description = "대여자 사물함 대여 연장 신청 API")
public class PublicLockerRentalExtensionController {

  private final PublicLockerRentalExtensionService extensionService;

  @PostMapping("/locker-rentals/{rentalId}/extensions")
  @Operation(summary = "BOR-006 사물함 대여 기간 연장 신청",
      description = "대여자 이름과 인증된 연락처, 대여 상태, 반납일, 연장 한도 및 중복 신청을 검증합니다. REQUESTED 연장 신청만 생성하며 승인 전까지 반납 예정일과 연장 횟수는 변경하지 않습니다.")
  @ApiErrorCodeExamples({ErrorCode.LOCKER_RENTAL_NOT_FOUND, ErrorCode.NOT_FOUND_ORGANIZATION,
      ErrorCode.LOCKER_POLICY_NOT_FOUND, ErrorCode.LOCKER_BORROWER_MISMATCH,
      ErrorCode.LOCKER_RENTAL_STATUS_TRANSITION_EXCEPTION,
      ErrorCode.LOCKER_RENTAL_EXTENSION_LIMIT_EXCEEDED,
      ErrorCode.LOCKER_RENTAL_EXTENSION_ALREADY_REQUESTED,
      ErrorCode.INVALID_LOCKER_RENTAL_EXTENSION_VALUE, ErrorCode.BAD_REQUEST_EXCEPTION,
      ErrorCode.INVALID_VALUE_EXCEPTION, ErrorCode.NOT_FOUND_PHONE_VERIFICATION_TOKEN,
      ErrorCode.PHONE_VERIFICATION_TOKEN_MISMATCH, ErrorCode.PHONE_VERIFICATION_PURPOSE_MISMATCH,
      ErrorCode.EXPIRED_PHONE_VERIFICATION_TOKEN, ErrorCode.BORROW_EMAIL_VERIFICATION_TOKEN_NOT_FOUND,
      ErrorCode.BORROW_EMAIL_VERIFICATION_TOKEN_MISMATCH,
      ErrorCode.BORROW_EMAIL_VERIFICATION_TOKEN_EXPIRED, ErrorCode.INVALID_PHONE_NUMBER_EXCEPTION})
  public PublicLockerRentalExtensionResponse extendLockerRental(
      @Valid @RequestBody PublicLockerRentalExtensionRequest request,
      @PathVariable UUID rentalId
  ) {
    return extensionService.requestExtension(rentalId, request);
  }
}
