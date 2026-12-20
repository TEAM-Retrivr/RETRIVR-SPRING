package retrivr.retrivrspring.application.service.open;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.application.port.id.PublicIdGenerator;
import retrivr.retrivrspring.application.service.admin.membership.pass.MembershipPassService;
import retrivr.retrivrspring.domain.entity.locker.Locker;
import retrivr.retrivrspring.domain.entity.locker.LockerBorrowerField;
import retrivr.retrivrspring.domain.entity.locker.LockerPolicy;
import retrivr.retrivrspring.domain.entity.locker.LockerRental;
import retrivr.retrivrspring.domain.entity.locker.embed.LockerBorrowerInfo;
import retrivr.retrivrspring.domain.entity.locker.embed.LockerRentalTerms;
import retrivr.retrivrspring.domain.entity.locker.enumerate.LockerRentalStatus;
import retrivr.retrivrspring.domain.entity.organization.Organization;
import retrivr.retrivrspring.domain.repository.locker.LockerBorrowerFieldRepository;
import retrivr.retrivrspring.domain.repository.locker.LockerPolicyRepository;
import retrivr.retrivrspring.domain.repository.locker.LockerRentalRepository;
import retrivr.retrivrspring.domain.repository.locker.LockerRepository;
import retrivr.retrivrspring.global.error.ApplicationException;
import retrivr.retrivrspring.global.error.ErrorCode;
import retrivr.retrivrspring.presentation.open.locker.req.PublicLockerRentalRequest;
import retrivr.retrivrspring.presentation.open.locker.res.PublicLockerBorrowerFieldDetailResponse;
import retrivr.retrivrspring.presentation.open.locker.res.PublicLockerBorrowerFieldDetailResponse.LockerBorrowerRequirement;
import retrivr.retrivrspring.presentation.open.locker.res.PublicLockerRentalRequestResponse;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PublicLockerRentalService {

  private final LockerRepository lockerRepository;
  private final LockerRentalRepository rentalRepository;
  private final LockerPolicyRepository policyRepository;
  private final LockerBorrowerFieldRepository lockerBorrowerFieldRepository;
  private final MembershipPassService membershipPassService;
  private final PublicLockerBorrowerVerificationService borrowerVerificationService;
  private final PublicIdGenerator publicIdGenerator;
  private final ObjectMapper objectMapper;

  public PublicLockerBorrowerFieldDetailResponse getLockerRentalBorrowerFieldInfo(UUID lockerId) {
    Locker locker = findLocker(lockerId);
    Organization organization = locker.getZone().getOrganization();
    organization.assertOperating();
    LockerPolicy policy = findPolicy(organization);
    List<LockerBorrowerField> borrowerFields = findBorrowerFields(policy);
    DateTimeFormatter dateTimeFormatter = DateTimeFormatter.ofPattern("yyyy.MM.dd");

    return new PublicLockerBorrowerFieldDetailResponse(
        policy.getRentalDays(),
        LocalDate.now().format(dateTimeFormatter),
        LocalDate.now().plusDays(policy.getRentalDays()).format(dateTimeFormatter),
        policy.getTerms(),
        policy.getTermsVersion(),
        membershipPassService.getMembershipLevel(organization.getId()),
        borrowerFields.stream()
        .map(LockerBorrowerRequirement::from)
        .toList()
    );
  }

  @Transactional
  public PublicLockerRentalRequestResponse rentLockerRequest(PublicLockerRentalRequest request,
      UUID lockerId) {
    LocalDateTime now = LocalDateTime.now();
    Locker locker = findLockerForUpdate(lockerId);
    Organization organization = locker.getZone().getOrganization();
    organization.assertOperating();
    LockerPolicy policy = findPolicy(organization);

    if (!locker.isRentalAble()) {
      throw new ApplicationException(ErrorCode.LOCKER_RENTAL_UNAVAILABLE);
    }

    policy.validationLockerBorrowerFieldsWith(request.renterFields());
    //borrowerVierificationService 는 LockerBorrower 로 로직 이전
    borrowerVerificationService.verify(request.phone(), request.email(), request.tokenId(),
        request.rawToken(), request.emailVerificationToken());

    LockerBorrowerInfo borrower = LockerBorrowerInfo.create(
        request.name().strip(),
        borrowerVerificationService.normalizePhone(request.phone()),
        borrowerVerificationService.normalizeEmail(request.email()),
        objectMapper.valueToTree(request.renterFields())
    );

    LockerRental rental = LockerRental.create(
        publicIdGenerator.generateLockerRentalId(organization.getId()),
        organization,
        locker,
        borrower,
        LockerRentalTerms.create(policy.getRentalDays(), policy.getMaxExtensionCount(),
            policy.getExtensionDays(), policy.getTermsVersion(), now),
        now
    );
    saveRental(rental);

    // Locker 쪽에도 신호를 보내서 승인 대기 상태로 바꾸고 Zone 에서도 대여 가능 수를 줄여야 함.

    return new PublicLockerRentalRequestResponse(
        rental.getId().toString(),
        now
    );
  }

  private boolean hasActiveRental(Locker locker) {
    return rentalRepository.existsByLockerAndStatusIn(locker, LockerRentalStatus.ACTIVE_RENTALS);
  }

  private Locker findLockerForUpdate(UUID lockerId) {
    return lockerRepository.findByIdForUpdate(lockerId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.LOCKER_NOT_FOUND));
  }

  private void saveRental(LockerRental rental) {
    rentalRepository.save(rental);
  }

  private LockerPolicy findPolicy(Organization organization) {
    return policyRepository.findWithBorrowerFieldsByOrganization(organization)
        .orElseThrow(() -> new ApplicationException(ErrorCode.LOCKER_POLICY_NOT_FOUND));
  }

  private Locker findLocker(UUID lockerId) {
    return lockerRepository.findById(lockerId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.LOCKER_NOT_FOUND));
  }

  private List<LockerBorrowerField> findBorrowerFields(LockerPolicy policy) {
    return lockerBorrowerFieldRepository.findAllByPolicyOrderBySortOrderAsc(policy);
  }

}
