package retrivr.retrivrspring.application.service.admin.locker;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.domain.entity.locker.LockerPolicy;
import retrivr.retrivrspring.domain.entity.locker.LockerRental;
import retrivr.retrivrspring.domain.entity.locker.LockerRentalExtension;
import retrivr.retrivrspring.domain.entity.locker.enumerate.LockerRentalStatus;
import retrivr.retrivrspring.domain.entity.organization.Organization;
import retrivr.retrivrspring.domain.repository.locker.LockerPolicyRepository;
import retrivr.retrivrspring.domain.repository.locker.LockerRentalExtensionRepository;
import retrivr.retrivrspring.domain.repository.locker.LockerRentalRepository;
import retrivr.retrivrspring.domain.repository.organization.OrganizationRepository;
import retrivr.retrivrspring.global.error.ApplicationException;
import retrivr.retrivrspring.global.error.DomainException;
import retrivr.retrivrspring.global.error.ErrorCode;
import retrivr.retrivrspring.presentation.admin.locker.req.rental.AdminLockerRentalApproveRequest;
import retrivr.retrivrspring.presentation.admin.locker.req.rental.AdminLockerRentalRejectRequest;
import retrivr.retrivrspring.presentation.admin.locker.req.rental.AdminLockerRentalReturnRequest;
import retrivr.retrivrspring.presentation.admin.locker.res.rental.AdminLockerRentalActionResponse;
import retrivr.retrivrspring.presentation.admin.locker.res.rental.AdminLockerRentalActionResponse.LockerRentalActionFailReason;
import retrivr.retrivrspring.presentation.admin.locker.res.rental.AdminLockerRentalActionResponse.LockerRentalActionSkippedReason;
import retrivr.retrivrspring.presentation.admin.locker.res.rental.AdminLockerRentalDetailResponse;
import retrivr.retrivrspring.presentation.admin.locker.res.rental.AdminLockerRentalListResponse;
import retrivr.retrivrspring.presentation.admin.locker.res.rental.AdminLockerRentalResponse;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminLockerRentalService {

  private final OrganizationRepository organizationRepository;
  private final LockerRentalRepository rentalRepository;
  private final LockerRentalExtensionRepository extensionRepository;
  private final LockerPolicyRepository policyRepository;

  public AdminLockerRentalListResponse getLockerRentals(Long organizationId) {
    Organization organization = findOrganization(organizationId);
    List<LockerRental> rentals = findAllRequestedLockerRentals(organization);
    return new AdminLockerRentalListResponse(
        rentals.stream()
            .map(AdminLockerRentalResponse::of)
            .toList()
    );
  }

  public AdminLockerRentalDetailResponse getLockerRentalDetail(Long organizationId,
      UUID lockerRentalId) {
    Organization organization = findOrganization(organizationId);
    LockerRental rental = findLockerRental(organization, lockerRentalId);
    List<LockerRentalExtension> extensions = findLockerRentalExtensions(rental);
    return AdminLockerRentalDetailResponse.of(rental, extensions);
  }

  @Transactional
  public AdminLockerRentalActionResponse approve(Long organizationId,
      AdminLockerRentalApproveRequest request) {
    LocalDateTime now = LocalDateTime.now();
    LockerPolicy policy = policyRepository.findWithBorrowerFieldsByOrganization(findOrganization(organizationId))
        .orElseThrow(() -> new ApplicationException(ErrorCode.LOCKER_POLICY_NOT_FOUND));
    return processLockerRentals(
        organizationId,
        request.rentalIds(),
        request.adminNameToApprove(),
        now,
        rental -> rental.approve(request.adminNameToApprove(), now, policy)
    );
  }

  @Transactional
  public AdminLockerRentalActionResponse reject(Long organizationId,
      AdminLockerRentalRejectRequest request) {
    LocalDateTime now = LocalDateTime.now();
    return processLockerRentals(
        organizationId,
        request.rentalIds(),
        request.adminNameToReject(),
        now,
        rental -> rental.reject(request.adminNameToReject(), now)
    );
  }

  @Transactional
  public AdminLockerRentalActionResponse returnRental(Long organizationId,
      AdminLockerRentalReturnRequest request) {
    LocalDateTime now = LocalDateTime.now();
    return processLockerRentals(
        organizationId,
        request.rentalIds(),
        request.adminNameToReturn(),
        now,
        rental -> rental.returnLocker(request.adminNameToReturn(), now)
    );
  }

  private AdminLockerRentalActionResponse processLockerRentals(
      Long organizationId,
      List<UUID> rentalIds,
      String adminName,
      LocalDateTime now,
      Consumer<LockerRental> consumer
  ) {
    Organization organization = findOrganization(organizationId);
    List<LockerRental> rentals = findLockerRentals(rentalIds, organization);

    List<UUID> successfulRentalIds = new ArrayList<>();
    List<LockerRentalActionFailReason> failedRentalIdsAndReason = new ArrayList<>();
    Set<UUID> skippedRentalIds = new LinkedHashSet<>(rentalIds);

    rentals.forEach(rental -> {
      skippedRentalIds.remove(rental.getId());
      try {
        consumer.accept(rental);
        successfulRentalIds.add(rental.getId());
      } catch (DomainException e) {
        // 예외 처리
        failedRentalIdsAndReason.add(
            new LockerRentalActionFailReason(rental.getId(), e.getMessage()));
      }
    });

    return new AdminLockerRentalActionResponse(
        successfulRentalIds,
        failedRentalIdsAndReason,
        skippedRentalIds.stream()
            .map(id -> new LockerRentalActionSkippedReason(id, "사물함 대여 정보가 타 트랜잭션에서 사용중입니다."))
            .toList(),
        adminName,
        now
    );
  }

  /**
   * Data Access Methods
   */

  private Organization findOrganization(Long organizationId) {
    return organizationRepository.findById(organizationId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_ORGANIZATION));
  }

  // Skipped Lock 으로 가져와야 하나
  private List<LockerRental> findLockerRentals(List<UUID> lockerRentalIds,
      Organization organization) {
    return rentalRepository.findAllByIdInAndOrganization(lockerRentalIds, organization);
  }

  private List<LockerRental> findAllRequestedLockerRentals(Organization organization) {
    return rentalRepository.findAllWithLockerAndZoneByOrganizationAndStatus(organization,
        LockerRentalStatus.REQUESTED);
  }

  private LockerRental findLockerRental(Organization organization, UUID lockerRentalId) {
    return rentalRepository.findByIdAndOrganization(lockerRentalId, organization)
        .orElseThrow(() -> new ApplicationException(ErrorCode.LOCKER_RENTAL_NOT_FOUND));
  }

  private List<LockerRentalExtension> findLockerRentalExtensions(LockerRental rental) {
    return extensionRepository.findAllByRental(rental);
  }
}
