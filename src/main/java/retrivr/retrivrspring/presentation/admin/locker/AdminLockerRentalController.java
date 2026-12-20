package retrivr.retrivrspring.presentation.admin.locker;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import retrivr.retrivrspring.application.service.admin.locker.AdminLockerRentalService;
import retrivr.retrivrspring.global.auth.AuthOrg;
import retrivr.retrivrspring.global.auth.AuthUser;
import retrivr.retrivrspring.global.error.ErrorCode;
import retrivr.retrivrspring.global.swagger.annotation.ApiErrorCodeExamples;
import retrivr.retrivrspring.presentation.admin.locker.req.rental.AdminLockerRentalApproveRequest;
import retrivr.retrivrspring.presentation.admin.locker.req.rental.AdminLockerRentalRejectRequest;
import retrivr.retrivrspring.presentation.admin.locker.req.rental.AdminLockerRentalReturnRequest;
import retrivr.retrivrspring.presentation.admin.locker.res.rental.AdminLockerRentalActionResponse;
import retrivr.retrivrspring.presentation.admin.locker.res.rental.AdminLockerRentalDetailResponse;
import retrivr.retrivrspring.presentation.admin.locker.res.rental.AdminLockerRentalListResponse;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/admin/v1/locker-rentals")
@Tag(name = "Admin API / Locker Rental", description = "관리자 / 사물함 대여 관리 API")
public class AdminLockerRentalController {

  private final AdminLockerRentalService rentalService;

  @GetMapping
  @Operation(summary = "ADM-RENT-001 대여 신청 목록 조회",
      description = "단체의 REQUESTED 상태인 대여 신청 목록을 조회합니다.")
  @ApiErrorCodeExamples({ErrorCode.NOT_FOUND_ORGANIZATION})
  public AdminLockerRentalListResponse getLockerRentals(
      @Parameter(hidden = true) @AuthOrg AuthUser loginUser
  ) {
    return rentalService.getLockerRentals(loginUser.organizationId());
  }

  @GetMapping("/{lockerRentalId}")
  @Operation(summary = "ADM-RENT-002 대여 신청 및 대여 상세 조회",
      description = "단체에 속한 대여의 대여자 정보, 신청 상태, 대여 기간 및 연장 이력을 조회합니다.")
  @ApiErrorCodeExamples({ErrorCode.NOT_FOUND_ORGANIZATION, ErrorCode.LOCKER_RENTAL_NOT_FOUND})
  public AdminLockerRentalDetailResponse getLockerRentalDetail(
      @Parameter(description = "조회할 대여 ID", example = "550e8400-e29b-41d4-a716-446655440000")
      @PathVariable("lockerRentalId") UUID lockerRentalId,
      @Parameter(hidden = true) @AuthOrg AuthUser loginUser
  ) {
    return rentalService.getLockerRentalDetail(loginUser.organizationId(), lockerRentalId);
  }

  @PostMapping("/approve")
  @Operation(summary = "ADM-RENT-003 대여 신청 개별 또는 일괄 승인",
      description = "rentalIds에 하나 이상의 대여 ID를 전달합니다. REQUESTED → APPROVED(요구사항의 RENTED)로 변경하며 승인일과 단체 정책을 기준으로 대여 기간을 계산합니다. 항목별 처리 결과는 성공·실패·건너뜀 목록으로 반환합니다.")
  @ApiErrorCodeExamples({ErrorCode.NOT_FOUND_ORGANIZATION, ErrorCode.BAD_REQUEST_EXCEPTION,
      ErrorCode.LOCKER_POLICY_NOT_FOUND})
  public AdminLockerRentalActionResponse approveLockerRentals(
      @Valid @RequestBody AdminLockerRentalApproveRequest request,
      @Parameter(hidden = true) @AuthOrg AuthUser loginUser
  ) {
    return rentalService.approve(loginUser.organizationId(), request);
  }

  @PostMapping("/reject")
  @Operation(summary = "ADM-RENT-004 대여 신청 개별 또는 일괄 거절",
      description = "REQUESTED → REJECTED로 변경하고 거절 시각과 처리자를 기록합니다. 거절 후 사물함 재신청이 가능합니다. 현재 거절 사유 입력 및 저장은 지원하지 않습니다. 항목별 처리 결과는 성공·실패·건너뜀 목록으로 반환합니다.")
  @ApiErrorCodeExamples({ErrorCode.NOT_FOUND_ORGANIZATION, ErrorCode.BAD_REQUEST_EXCEPTION})
  public AdminLockerRentalActionResponse rejectLockerRentals(
      @Valid @RequestBody AdminLockerRentalRejectRequest request,
      @Parameter(hidden = true) @AuthOrg AuthUser loginUser
  ) {
    return rentalService.reject(loginUser.organizationId(), request);
  }

  @PostMapping("/return")
  @Operation(summary = "ADM-RENT-005 대여 중인 사물함 개별 또는 일괄 반납",
      description = "APPROVED(요구사항의 RENTED) → RETURNED로 변경하고 반납 시각과 처리자를 기록합니다. 항목별 처리 결과는 성공·실패·건너뜀 목록으로 반환합니다.")
  @ApiErrorCodeExamples({ErrorCode.NOT_FOUND_ORGANIZATION, ErrorCode.BAD_REQUEST_EXCEPTION})
  public AdminLockerRentalActionResponse returnLockerRentals(
      @Valid @RequestBody AdminLockerRentalReturnRequest request,
      @Parameter(hidden = true) @AuthOrg AuthUser loginUser
  ) {
    return rentalService.returnRental(loginUser.organizationId(), request);
  }
}
