package retrivr.retrivrspring.application.service.open;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.domain.entity.locker.Locker;
import retrivr.retrivrspring.domain.entity.locker.LockerRental;
import retrivr.retrivrspring.domain.entity.locker.LockerZone;
import retrivr.retrivrspring.domain.entity.locker.enumerate.LockerRentalStatus;
import retrivr.retrivrspring.domain.entity.locker.enumerate.LockerStatus;
import retrivr.retrivrspring.domain.entity.organization.Organization;
import retrivr.retrivrspring.domain.repository.locker.LockerRepository;
import retrivr.retrivrspring.domain.repository.locker.LockerRentalRepository;
import retrivr.retrivrspring.domain.repository.locker.LockerZoneRepository;
import retrivr.retrivrspring.domain.repository.organization.OrganizationRepository;
import retrivr.retrivrspring.global.error.ApplicationException;
import retrivr.retrivrspring.global.error.ErrorCode;
import retrivr.retrivrspring.presentation.open.locker.res.PublicLockerLayoutResponse;
import retrivr.retrivrspring.presentation.open.locker.res.PublicLockerStatus;
import retrivr.retrivrspring.presentation.open.locker.res.PublicLockerZoneListResponse;
import retrivr.retrivrspring.presentation.open.locker.res.PublicLockerZoneListResponse.Zone;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PublicLockerService {

  private final OrganizationRepository organizationRepository;
  private final LockerZoneRepository zoneRepository;
  private final LockerRepository lockerRepository;
  private final LockerRentalRepository rentalRepository;

  public PublicLockerZoneListResponse getZones(Long organizationId) {
    Organization organization = findOrganization(organizationId);
    organization.assertOperating();
    List<LockerZone> zones = findZones(organization);
    return new PublicLockerZoneListResponse(
        zones.stream()
            .map(zone -> new Zone(
                zone.getId(),
                zone.getName(),
                zone.getSortOrder(),
                zone.getAvailableLockerCount(),
                zone.getMaxLockerCount()
              )
            )
            .toList()
        );
  }

  public PublicLockerLayoutResponse getLockers(UUID zoneId) {
    LockerZone zone = findZone(zoneId);
    zone.getOrganization().assertOperating();
    List<Locker> lockers = findLockers(List.of(zone));
    return new PublicLockerLayoutResponse(
        zone.getId(),
        zone.getName(),
        zone.getRowCount(),
        zone.getColumnCount(),
        lockers.stream()
        .map(locker -> new PublicLockerLayoutResponse.Locker(
            locker.getId(),
            locker.getLabel(),
            locker.getRowIndex(),
            locker.getColumnIndex(),
            locker.getParentLocker().getId(),
            LockerStatus.from(locker.getEnableStatus(), locker.getOperationStatus()))
          )
        .toList()
    );
  }

  private Organization findOrganization(Long organizationId) {
    return organizationRepository.findById(organizationId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND_ORGANIZATION));
  }

  private LockerZone findZone(UUID zoneId) {
    return zoneRepository.findById(zoneId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.LOCKER_ZONE_NOT_FOUND));
  }

  private List<LockerZone> findZones(Organization organization) {
    return zoneRepository.findAllByOrganizationOrderBySortOrderAsc(organization);
  }

  private List<Locker> findLockers(List<LockerZone> zones) {
    return zones.isEmpty() ? List.of()
        : lockerRepository.findAllByZoneInOrderByRowIndexAscColumnIndexAsc(zones);
  }
}
