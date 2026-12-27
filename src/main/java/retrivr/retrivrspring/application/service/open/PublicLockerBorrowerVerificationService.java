package retrivr.retrivrspring.application.service.open;

import java.util.Locale;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.application.service.admin.auth.EmailVerificationService;
import retrivr.retrivrspring.domain.entity.locker.embed.LockerBorrowerInfo;
import retrivr.retrivrspring.domain.entity.organization.enumerate.PhoneVerificationPurpose;
import retrivr.retrivrspring.domain.entity.rental.PhoneNumber;
import retrivr.retrivrspring.global.error.ApplicationException;
import retrivr.retrivrspring.global.error.ErrorCode;

@Service
@RequiredArgsConstructor
@Transactional
public class PublicLockerBorrowerVerificationService {
  private final PublicPhoneVerificationService phoneVerificationService;
  private final EmailVerificationService emailVerificationService;

  public void verify(String phone, String email, String tokenId, String rawToken, String emailToken) {
    boolean byEmail = hasText(email) && hasText(emailToken)
        && !hasText(phone) && !hasText(tokenId) && !hasText(rawToken);
    boolean byPhone = hasText(phone) && hasText(tokenId) && hasText(rawToken)
        && !hasText(email) && !hasText(emailToken);
    if (byEmail) {
      emailVerificationService.validateAndConsumeBorrowToken(email, emailToken);
    } else if (byPhone) {
      phoneVerificationService.validateAndConsumePhoneVerificationToken(
          tokenId, rawToken, PhoneVerificationPurpose.BORROW, phone);
    } else {
      throw new ApplicationException(ErrorCode.INVALID_VALUE_EXCEPTION);
    }
  }

  public void assertBorrower(LockerBorrowerInfo borrower, String name, String phone, String email) {
    boolean contactMatches = hasText(phone)
        ? Objects.equals(normalizePhone(borrower.getPhone()), normalizePhone(phone))
        : hasText(email) && Objects.equals(normalizeEmail(borrower.getEmail()), normalizeEmail(email));
    if (!Objects.equals(borrower.getName(), name == null ? null : name.strip()) || !contactMatches) {
      throw new ApplicationException(ErrorCode.LOCKER_BORROWER_MISMATCH);
    }
  }

  public String normalizePhone(String phone) {
    return hasText(phone) ? new PhoneNumber(phone).getPhone() : null;
  }

  public String normalizeEmail(String email) {
    return hasText(email) ? email.strip().toLowerCase(Locale.ROOT) : null;
  }

  private boolean hasText(String value) {
    return value != null && !value.isBlank();
  }
}
