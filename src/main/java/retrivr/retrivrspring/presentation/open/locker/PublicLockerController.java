package retrivr.retrivrspring.presentation.open.locker;

import lombok.RequiredArgsConstructor;
import java.util.UUID;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import retrivr.retrivrspring.application.service.open.PublicLockerService;
import retrivr.retrivrspring.global.error.ErrorCode;
import retrivr.retrivrspring.global.swagger.annotation.ApiErrorCodeExamples;
import retrivr.retrivrspring.presentation.open.locker.res.PublicLockerLayoutResponse;
import retrivr.retrivrspring.presentation.open.locker.res.PublicLockerZoneListResponse;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/public/v2")
@SecurityRequirements
@Tag(name = "Public API / Locker", description = "대여자 사물함 구역 및 배치 조회 API")
public class PublicLockerController {
  private final PublicLockerService lockerService;

  @GetMapping("/organizations/{organizationId}/locker-zones")
  @Operation(summary = "BOR-002 기관별 사물함 구역 및 대여 가능 수량 조회")
  @ApiErrorCodeExamples({ErrorCode.NOT_FOUND_ORGANIZATION})
  public PublicLockerZoneListResponse getZones(@PathVariable Long organizationId) {
    return lockerService.getZones(organizationId);
  }

  @GetMapping("/locker-zones/{zoneId}/lockers")
  @Operation(summary = "BOR-003 구역별 사물함 배치 및 대여 상태 조회",
      description = "행·열 좌표와 AVAILABLE, REQUESTED, RENTED, UNAVAILABLE 상태를 반환합니다. 대여자 개인정보는 포함하지 않습니다.")
  @ApiErrorCodeExamples({ErrorCode.LOCKER_ZONE_NOT_FOUND, ErrorCode.NOT_FOUND_ORGANIZATION})
  public PublicLockerLayoutResponse getLockers(@PathVariable UUID zoneId) {
    return lockerService.getLockers(zoneId);
  }

}
