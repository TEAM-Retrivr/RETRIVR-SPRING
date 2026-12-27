package retrivr.retrivrspring.domain.repository.locker;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import retrivr.retrivrspring.domain.entity.locker.LockerPolicy;
import retrivr.retrivrspring.domain.entity.organization.Organization;

public interface LockerPolicyRepository extends JpaRepository<LockerPolicy, UUID> {

  @EntityGraph(attributePaths = { "borrowerFields"})
  Optional<LockerPolicy> findWithBorrowerFieldsByOrganization(Organization organization);
}
