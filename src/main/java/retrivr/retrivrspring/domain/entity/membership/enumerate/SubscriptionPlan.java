package retrivr.retrivrspring.domain.entity.membership.enumerate;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@Getter
public enum SubscriptionPlan {
  MONTHLY("월간", 4900, 31);

  private final String korean;
  private final int price;
  private final int duration;
}
