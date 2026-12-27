package retrivr.retrivrspring.domain.repository.locker;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import retrivr.retrivrspring.domain.entity.locker.LockerBorrowerField;
import retrivr.retrivrspring.domain.entity.locker.LockerPolicy;

public interface LockerBorrowerFieldRepository extends JpaRepository<LockerBorrowerField, UUID> {

  List<LockerBorrowerField> findAllByPolicyOrderBySortOrderAsc(LockerPolicy policy);
}
