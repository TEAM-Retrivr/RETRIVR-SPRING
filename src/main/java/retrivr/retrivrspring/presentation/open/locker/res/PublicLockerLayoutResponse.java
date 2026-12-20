package retrivr.retrivrspring.presentation.open.locker.res;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;
import retrivr.retrivrspring.domain.entity.locker.enumerate.LockerStatus;

@Schema(description = "개인정보를 포함하지 않는 사물함 배치")
public record PublicLockerLayoutResponse(
    @Schema(description = "구역 ID")
    UUID zoneId,
    @Schema(description = "구역명")
    String zoneName,
    @Schema(description = "행 수")
    int rowCount,
    @Schema(description = "열 수")
    int columnCount,
    @Schema(description = "사물함 배치 목록")
    List<Locker> lockers
) {
  public record Locker(
      @Schema(description = "사물함 ID") UUID lockerId,
      @Schema(description = "라벨") String label,
      @Schema(description = "행 인덱스 (0부터 시작)") int rowIndex,
      @Schema(description = "열 인덱스 (0부터 시작)") int columnIndex,
      @Schema(description = "병합 대표 사물함 ID (독립 사물함은 자기 ID)") UUID parentLockerId,
      @Schema(description = "공개 대여 상태") LockerStatus status
  ) {}
}
