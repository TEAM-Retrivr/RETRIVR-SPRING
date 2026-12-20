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
import retrivr.retrivrspring.application.service.admin.locker.AdminLockerRentalExtensionService;
import retrivr.retrivrspring.global.auth.AuthOrg;
import retrivr.retrivrspring.global.auth.AuthUser;
import retrivr.retrivrspring.global.error.ErrorCode;
import retrivr.retrivrspring.global.swagger.annotation.ApiErrorCodeExamples;
import retrivr.retrivrspring.presentation.admin.locker.req.extension.AdminLockerRentalExtensionApproveRequest;
import retrivr.retrivrspring.presentation.admin.locker.req.extension.AdminLockerRentalExtensionRejectRequest;
import retrivr.retrivrspring.presentation.admin.locker.res.extension.AdminLockerRentalExtensionActionResponse;
import retrivr.retrivrspring.presentation.admin.locker.res.extension.AdminLockerRentalExtensionDetailResponse;
import retrivr.retrivrspring.presentation.admin.locker.res.extension.AdminLockerRentalExtensionListResponse;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/admin/v1/locker-extensions")
@Tag(name = "Admin API / Locker Rental Extension", description = "관리자 / 사물함 대여 연장 관리 API")
public class AdminLockerExtensionController {

  private final AdminLockerRentalExtensionService extensionService;

  @GetMapping
  @Operation(summary = "ADM-EXT-001 대여 연장 신청 목록 조회",
      description = "단체의 REQUESTED 상태인 연장 신청 목록에서 신청 상태, 대여자, 사물함 및 현재 반납 예정일을 조회합니다.")
  @ApiErrorCodeExamples({ErrorCode.NOT_FOUND_ORGANIZATION})
  public AdminLockerRentalExtensionListResponse getLockerRentalExtensionRequests(
      @Parameter(hidden = true) @AuthOrg AuthUser loginUser
  ) {
    return extensionService.getLockerRentalExtensionRequests(loginUser.organizationId());
  }

  @GetMapping("/{extensionId}")
  @Operation(summary = "ADM-EXT-002 대여 연장 신청 상세 조회",
      description = "단체에 속한 연장 신청의 신청 정보, 연장 전·후 반납 예정일 및 현재 단체 정책상 남은 연장 횟수를 조회합니다.")
  @ApiErrorCodeExamples({ErrorCode.NOT_FOUND_ORGANIZATION,
      ErrorCode.LOCKER_RENTAL_EXTENSION_NOT_FOUND, ErrorCode.LOCKER_POLICY_NOT_FOUND})
  public AdminLockerRentalExtensionDetailResponse getLockerRentalExtensionRequestDetail(
      @Parameter(description = "조회할 연장 신청 ID", example = "550e8400-e29b-41d4-a716-446655440000")
      @PathVariable("extensionId") UUID extensionId,
      @Parameter(hidden = true) @AuthOrg AuthUser loginUser
  ) {
    return extensionService.getLockerRentalExtensionDetail(
        loginUser.organizationId(), extensionId);
  }

  @PostMapping("/approve")
  @Operation(summary = "ADM-EXT-003 대여 연장 신청 개별 또는 일괄 승인",
      description = "extensionIds에 지정한 단체 소속 연장 신청을 REQUESTED → APPROVED로 변경하고, 현재 단체 정책에 따라 대여 반납 예정일과 연장 횟수를 갱신합니다. 항목별 처리 결과는 연장 신청 ID 기준 성공·실패·건너뜀 목록으로 반환합니다.")
  @ApiErrorCodeExamples({ErrorCode.NOT_FOUND_ORGANIZATION, ErrorCode.BAD_REQUEST_EXCEPTION,
      ErrorCode.LOCKER_POLICY_NOT_FOUND})
  public AdminLockerRentalExtensionActionResponse approveLockerRentalExtensionRequests(
      @Valid @RequestBody AdminLockerRentalExtensionApproveRequest request,
      @Parameter(hidden = true) @AuthOrg AuthUser loginUser
  ) {
    return extensionService.approveLockerRentalExtensionRequests(request, loginUser.organizationId());
  }

  @PostMapping("/reject")
  @Operation(summary = "ADM-EXT-004 대여 연장 신청 개별 또는 일괄 거절",
      description = "extensionIds에 지정한 단체 소속 연장 신청을 REQUESTED → REJECTED로 변경하고 기존 대여 상태와 반납 예정일을 유지합니다. 현재 거절 사유 입력 및 저장은 지원하지 않습니다. 항목별 처리 결과는 연장 신청 ID 기준 성공·실패·건너뜀 목록으로 반환합니다.")
  @ApiErrorCodeExamples({ErrorCode.NOT_FOUND_ORGANIZATION, ErrorCode.BAD_REQUEST_EXCEPTION})
  public AdminLockerRentalExtensionActionResponse rejectLockerRentalExtensionRequests(
      @Valid @RequestBody AdminLockerRentalExtensionRejectRequest request,
      @Parameter(hidden = true) @AuthOrg AuthUser loginUser
  ) {
    return extensionService.rejectLockerRentalExtensionRequests(request, loginUser.organizationId());
  }
}
