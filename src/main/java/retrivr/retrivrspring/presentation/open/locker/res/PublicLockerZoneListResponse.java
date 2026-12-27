package retrivr.retrivrspring.presentation.open.locker.res;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

@Schema(description = "표시 순서대로 정렬된 사물함 구역 목록")
public record PublicLockerZoneListResponse(
    @Schema(description = "구역 목록")
    List<Zone> zones
) {
  public record Zone(
      @Schema(description = "구역 ID") UUID zoneId,
      @Schema(description = "구역 이름") String name,
      @Schema(description = "표시 순서") int sortOrder,
      @Schema(description = "대여 신청 가능한 사물함 수") int availableLockerCount,
      @Schema(description = "총 사물함 수 ") int maxLockerCount
  ) {}
}
