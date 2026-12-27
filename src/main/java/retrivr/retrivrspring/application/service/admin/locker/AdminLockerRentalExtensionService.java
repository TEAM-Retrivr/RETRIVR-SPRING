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
import retrivr.retrivrspring.domain.entity.locker.LockerRentalExtension;
import retrivr.retrivrspring.domain.entity.locker.enumerate.LockerExtensionStatus;
import retrivr.retrivrspring.domain.entity.organization.Organization;
import retrivr.retrivrspring.domain.repository.locker.LockerPolicyRepository;
import retrivr.retrivrspring.domain.repository.locker.LockerRentalExtensionRepository;
import retrivr.retrivrspring.domain.repository.organization.OrganizationRepository;
import retrivr.retrivrspring.global.error.ApplicationException;
import retrivr.retrivrspring.global.error.DomainException;
import retrivr.retrivrspring.global.error.ErrorCode;
import retrivr.retrivrspring.presentation.admin.locker.req.extension.AdminLockerRentalExtensionApproveRequest;
import retrivr.retrivrspring.presentation.admin.locker.req.extension.AdminLockerRentalExtensionRejectRequest;
import retrivr.retrivrspring.presentation.admin.locker.res.extension.AdminLockerRentalExtensionActionResponse;
import retrivr.retrivrspring.presentation.admin.locker.res.extension.AdminLockerRentalExtensionActionResponse.LockerRentalExtensionActionFailReason;
import retrivr.retrivrspring.presentation.admin.locker.res.extension.AdminLockerRentalExtensionActionResponse.LockerRentalExtensionActionSkippedReason;
import retrivr.retrivrspring.presentation.admin.locker.res.extension.AdminLockerRentalExtensionDetailResponse;
import retrivr.retrivrspring.presentation.admin.locker.res.extension.AdminLockerRentalExtensionListResponse;
import retrivr.retrivrspring.presentation.admin.locker.res.extension.AdminLockerRentalExtensionResponse;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminLockerRentalExtensionService {

  private final OrganizationRepository organizationRepository;
  private final LockerPolicyRepository policyRepository;
  private final LockerRentalExtensionRepository extensionRepository;

  public AdminLockerRentalExtensionListResponse getLockerRentalExtensionRequests(
      Long organizationId
  ) {
    Organization organization = findOrganization(organizationId);
    List<LockerRentalExtension> extensions = findAllRequestedLockerRentalExtensions(organization);
    return new AdminLockerRentalExtensionListResponse(
        extensions.stream()
            .map(AdminLockerRentalExtensionResponse::of)
            .toList()
    );
  }

  public AdminLockerRentalExtensionDetailResponse getLockerRentalExtensionDetail(
      Long organizationId, UUID extensionId
  ) {
    Organization organization = findOrganization(organizationId);
    LockerRentalExtension extension = findLockerRentalExtension(organization, extensionId);
    LockerPolicy policy = findLockerPolicy(organization);
    return AdminLockerRentalExtensionDetailResponse.of(extension, policy);
  }

  @Transactional
  public AdminLockerRentalExtensionActionResponse approveLockerRentalExtensionRequests(
      AdminLockerRentalExtensionApproveRequest request,
      Long organizationId
  ) {
    LocalDateTime now = LocalDateTime.now();
    Organization organization = findOrganization(organizationId);
    LockerPolicy policy = findLockerPolicy(organization);

    return processLockerRentalExtensionRequests(
        request.adminName(),
        now,
        request.extensionIds(),
        organization,
        extension -> {
          extension.getRental().extend(now, policy);
          extension.approve(request.adminName(), now);
        }
    );
  }

  @Transactional
  public AdminLockerRentalExtensionActionResponse rejectLockerRentalExtensionRequests(
      AdminLockerRentalExtensionRejectRequest request,
      Long organizationId
  ) {
    LocalDateTime now = LocalDateTime.now();
    Organization organization = findOrganization(organizationId);

    return processLockerRentalExtensionRequests(
        request.adminName(),
        now,
        request.extensionIds(),
        organization,
        extension -> extension.reject(request.adminName(), now)
    );
  }

  private AdminLockerRentalExtensionActionResponse processLockerRentalExtensionRequests(
      String adminName,
      LocalDateTime now,
      List<UUID> extensionIds,
      Organization organization,
      Consumer<LockerRentalExtension> extensionConsumer
  ) {
    List<LockerRentalExtension> extensions = findLockerRentalExtensions(extensionIds, organization);

    List<UUID> successfulExtensionIds = new ArrayList<>();
    List<LockerRentalExtensionActionFailReason> failedExtension = new ArrayList<>();
    Set<UUID> skippedExtensionIds = new LinkedHashSet<>(extensionIds);
    List<LockerRentalExtensionActionSkippedReason> skippedExtension = new ArrayList<>();

    extensions.forEach(extension -> {
      skippedExtensionIds.remove(extension.getId());
      try {
        extensionConsumer.accept(extension);
        successfulExtensionIds.add(extension.getId());
      } catch (DomainException e) {
        failedExtension.add(new LockerRentalExtensionActionFailReason(extension.getId(), e.getMessage()));
      }
    });

    skippedExtensionIds.forEach(id -> skippedExtension.add(
        new LockerRentalExtensionActionSkippedReason(
            id, ErrorCode.LOCKER_RENTAL_EXTENSION_NOT_FOUND.getMessage())));

    return new AdminLockerRentalExtensionActionResponse(
        successfulExtensionIds,
        failedExtension,
        skippedExtension,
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

  private List<LockerRentalExtension> findLockerRentalExtensions(
      List<UUID> extensionIds, Organization organization
  ) {
    return extensionRepository.findAllByIdInAndRental_Organization(extensionIds, organization);
  }

  private LockerPolicy findLockerPolicy(Organization organization) {
    return policyRepository.findWithBorrowerFieldsByOrganization(organization)
        .orElseThrow(() -> new ApplicationException(ErrorCode.LOCKER_POLICY_NOT_FOUND));
  }

  private List<LockerRentalExtension> findAllRequestedLockerRentalExtensions(
      Organization organization
  ) {
    return extensionRepository.findAllByRental_OrganizationAndStatus(
        organization, LockerExtensionStatus.REQUESTED);
  }

  private LockerRentalExtension findLockerRentalExtension(
      Organization organization, UUID extensionId
  ) {
    return extensionRepository.findByIdAndRental_Organization(extensionId, organization)
        .orElseThrow(() -> new ApplicationException(ErrorCode.LOCKER_RENTAL_EXTENSION_NOT_FOUND));
  }
}
