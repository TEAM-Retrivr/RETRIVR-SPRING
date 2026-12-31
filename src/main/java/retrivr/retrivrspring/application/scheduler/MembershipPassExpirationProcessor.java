package retrivr.retrivrspring.application.scheduler;

import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.application.service.admin.membership.pass.MembershipPassExpirationService;
import retrivr.retrivrspring.domain.entity.membership.enumerate.MembershipPassStatus;
import retrivr.retrivrspring.domain.repository.membership.pass.MembershipPassRepository;

@Slf4j
@Component
@RequiredArgsConstructor
public class MembershipPassExpirationProcessor {

  private final MembershipPassExpirationService membershipPassExpirationService;
  private final MembershipPassRepository membershipPassRepository;

  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  public void expireBatch() {
    LocalDateTime now = LocalDateTime.now();

    List<Long> organizationIds =
        membershipPassRepository.findOrganizationIdsWithDuePasses(
            MembershipPassStatus.ACTIVE,
            MembershipPassStatus.REGISTERED,
            now
        );

    int processedCount = 0;
    // 각 조직의 만료 처리 트랜잭션이 Organization Lock을 먼저 획득한다.
    for (Long organizationId : organizationIds) {
      if (membershipPassExpirationService.processExpiredPass(organizationId, now)) {
        processedCount++;
      }
    }

    if (processedCount > 0) {
      log.info("Processed membership pass expiration for {} organizations", processedCount);
    }
  }
}
