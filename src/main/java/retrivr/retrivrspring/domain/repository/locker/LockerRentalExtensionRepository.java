package retrivr.retrivrspring.domain.repository.locker;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import retrivr.retrivrspring.domain.entity.locker.LockerRental;
import retrivr.retrivrspring.domain.entity.locker.LockerRentalExtension;
import retrivr.retrivrspring.domain.entity.locker.enumerate.LockerExtensionStatus;
import retrivr.retrivrspring.domain.entity.organization.Organization;

public interface LockerRentalExtensionRepository extends
    JpaRepository<LockerRentalExtension, UUID> {

  Optional<LockerRentalExtension> findFirstByRentalAndStatusOrderBySequenceDesc(LockerRental rental, LockerExtensionStatus status);

  List<LockerRentalExtension> findAllByRental(LockerRental rental);

  boolean existsByRentalAndStatus(LockerRental rental, LockerExtensionStatus status);

  Optional<LockerRentalExtension> findFirstByRentalOrderBySequenceDesc(LockerRental rental);

  @EntityGraph(attributePaths = {"rental", "rental.locker"})
  List<LockerRentalExtension> findAllByRental_OrganizationAndStatus(
      Organization organization, LockerExtensionStatus status);

  @EntityGraph(attributePaths = {"rental", "rental.locker"})
  Optional<LockerRentalExtension> findByIdAndRental_Organization(
      UUID extensionId, Organization organization);

  @EntityGraph(attributePaths = "rental")
  List<LockerRentalExtension> findAllByIdInAndRental_Organization(
      List<UUID> extensionIds, Organization organization);
}
