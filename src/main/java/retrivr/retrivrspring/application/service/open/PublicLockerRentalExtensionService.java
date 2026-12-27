package retrivr.retrivrspring.application.service.open;

import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.domain.entity.locker.LockerPolicy;
import retrivr.retrivrspring.domain.entity.locker.LockerRental;
import retrivr.retrivrspring.domain.entity.locker.LockerRentalExtension;
import retrivr.retrivrspring.domain.entity.locker.enumerate.LockerExtensionStatus;
import retrivr.retrivrspring.domain.entity.locker.enumerate.LockerRentalStatus;
import retrivr.retrivrspring.domain.repository.locker.LockerPolicyRepository;
import retrivr.retrivrspring.domain.repository.locker.LockerRentalExtensionRepository;
import retrivr.retrivrspring.domain.repository.locker.LockerRentalRepository;
import retrivr.retrivrspring.global.error.ApplicationException;
import retrivr.retrivrspring.global.error.ErrorCode;
import retrivr.retrivrspring.presentation.open.locker.req.PublicLockerRentalExtensionRequest;
import retrivr.retrivrspring.presentation.open.locker.res.PublicLockerRentalExtensionResponse;

@Service
@RequiredArgsConstructor
@Transactional
public class PublicLockerRentalExtensionService {
  private final LockerRentalRepository rentalRepository;
  private final LockerPolicyRepository policyRepository;
  private final LockerRentalExtensionRepository extensionRepository;
  private final PublicLockerBorrowerVerificationService borrowerVerificationService;

  public PublicLockerRentalExtensionResponse requestExtension(
      UUID rentalId, PublicLockerRentalExtensionRequest request
  ) {
    LocalDateTime now = LocalDateTime.now();
    LockerRental rental = findRentalForUpdate(rentalId);
    rental.getOrganization().assertOperating();
    borrowerVerificationService.assertBorrower(
        rental.getBorrower(), request.name(), request.phone(), request.email());
    LockerPolicy policy = findPolicy(rental);
    if (rental.getStatus() != LockerRentalStatus.APPROVED) {
      throw new ApplicationException(ErrorCode.LOCKER_RENTAL_STATUS_TRANSITION_EXCEPTION);
    }
    if (rental.getDueDate() == null || rental.getDueDate().isBefore(now.toLocalDate())) {
      throw new ApplicationException(ErrorCode.INVALID_LOCKER_RENTAL_EXTENSION_VALUE);
    }
    if (policy.isExceededMaxExtensionCount(rental.getExtensionCount() + 1)) {
      throw new ApplicationException(ErrorCode.LOCKER_RENTAL_EXTENSION_LIMIT_EXCEEDED);
    }
    if (hasPendingExtension(rental)) {
      throw new ApplicationException(ErrorCode.LOCKER_RENTAL_EXTENSION_ALREADY_REQUESTED);
    }
    long sequence = nextSequence(rental);
    borrowerVerificationService.verify(request.phone(), request.email(), request.tokenId(),
        request.rawToken(), request.emailVerificationToken());
    LockerRentalExtension extension = LockerRentalExtension.create(
        rental, now, rental.getDueDate(), policy.calculateExtendedRentalDueDate(rental.getDueDate()),
        sequence);
    saveExtension(extension);
    return new PublicLockerRentalExtensionResponse(extension.getId(), rental.getId(),
        extension.getStatus(), extension.getRequestedAt(), extension.getPreviousDueDate(),
        extension.getNewDueDate());
  }

  private LockerRental findRentalForUpdate(UUID rentalId) {
    return rentalRepository.findByIdForUpdate(rentalId)
        .orElseThrow(() -> new ApplicationException(ErrorCode.LOCKER_RENTAL_NOT_FOUND));
  }

  private LockerPolicy findPolicy(LockerRental rental) {
    return policyRepository.findWithBorrowerFieldsByOrganization(rental.getOrganization())
        .orElseThrow(() -> new ApplicationException(ErrorCode.LOCKER_POLICY_NOT_FOUND));
  }

  private boolean hasPendingExtension(LockerRental rental) {
    return extensionRepository.existsByRentalAndStatus(rental, LockerExtensionStatus.REQUESTED);
  }

  private long nextSequence(LockerRental rental) {
    return extensionRepository.findFirstByRentalOrderBySequenceDesc(rental)
        .map(extension -> extension.getSequence() + 1).orElse(1L);
  }

  private void saveExtension(LockerRentalExtension extension) {
    extensionRepository.save(extension);
  }
}
