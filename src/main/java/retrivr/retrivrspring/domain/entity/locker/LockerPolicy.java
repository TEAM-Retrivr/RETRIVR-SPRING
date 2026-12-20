package retrivr.retrivrspring.domain.entity.locker;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import retrivr.retrivrspring.domain.entity.item.ItemBorrowerField;
import retrivr.retrivrspring.global.error.DomainException;
import retrivr.retrivrspring.global.error.ErrorCode;
import retrivr.retrivrspring.domain.entity.BaseTimeEntity;
import retrivr.retrivrspring.domain.entity.organization.Organization;

@Entity
@Table(name = "locker_policy")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder(access = AccessLevel.PRIVATE)
public class LockerPolicy extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @OneToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "organization_id", nullable = false, unique = true)
  private Organization organization;

  @OneToMany(mappedBy = "policy", fetch = FetchType.LAZY)
  private List<LockerBorrowerField> borrowerFields;

  @Column(nullable = false)
  private int rentalDays;

  @Column(nullable = false)
  private int maxExtensionCount;

  @Column(nullable = false)
  private int extensionDays;

  @Column(nullable = false, columnDefinition = "text")
  private String terms;

  @Column(nullable = false)
  @Builder.Default
  private Long termsVersion = 1L;

  @Version
  private Long version;

  public static LockerPolicy create(Organization organization, int rentalDays, int maxExtensionCount, int extensionDays, String terms) {
    LockerPolicy instance = LockerPolicy.builder()
        .organization(organization)
        .rentalDays(rentalDays)
        .maxExtensionCount(maxExtensionCount)
        .extensionDays(extensionDays)
        .terms(terms)
        .build();
    instance.validateForCreation();
    return instance;
  }

  public boolean isExceededMaxExtensionCount(int count) {
    return maxExtensionCount < count;
  }

  public LocalDate calculateRentalDueDate(LocalDate rentalStartDate) {
    return rentalStartDate.plusDays(this.rentalDays);
  }

  public LocalDate calculateExtendedRentalDueDate(LocalDate currentDueDate) {
    return currentDueDate.plusDays(extensionDays);
  }

  /**
   * 대여자 입력값 검증.
   *
   * 검증 항목:
   * 1. null 여부
   * 2. 정의되지 않은 fieldKey가 포함되었는지
   * 3. 필수값 누락 여부
   * 4. 각 필드 타입이 올바른지
   */
  public void validationLockerBorrowerFieldsWith(Map<String, String> values) {
    if (values == null || values.isEmpty()) {
      return;
    }
    validateLockerBorrowerFieldMapNotNull(values);
    validateNoUnknownBorrowerLabel(values);
    validateRequired(values);
  }

  /**
   * 대여자 입력값 맵이 null인지 검증한다.
   */
  private void validateLockerBorrowerFieldMapNotNull(Map<String, String> values) {
    if (values == null) {
      throw new DomainException(ErrorCode.ILLEGAL_LOCKER_BORROWER_LABEL, "Borrower fields map is null");
    }
  }

  /**
   * 정의되지 않은 borrower field key가 포함되었는지 검증한다.
   */
  private void validateNoUnknownBorrowerLabel(Map<String, String> values) {
    Set<String> allowedKeys = new HashSet<>();
    for (LockerBorrowerField field : borrowerFields) {
      allowedKeys.add(field.getLabel());
    }

    for (String label : values.keySet()) {
      if (!allowedKeys.contains(label)) {
        throw new DomainException(
            ErrorCode.ILLEGAL_LOCKER_BORROWER_LABEL,
            "Unknown borrower label : " + label
        );
      }
    }
  }

  /**
   * 필수값 여부와 타입을 검증한다.
   * optional 필드는 값이 비어 있으면 타입 검증을 생략한다.
   */
  private void validateRequired(Map<String, String> values) {
    for (LockerBorrowerField field : borrowerFields) {
      String label = field.getLabel();
      String value = values.get(label);

      if (field.isRequired() && (value == null || value.isBlank())) {
        throw new DomainException(
            ErrorCode.ILLEGAL_LOCKER_BORROWER_LABEL,
            "Required borrower label missing: " + label
        );
      }
    }
  }

  /**
   * Column Validate Method
   */
  private void validateForCreation() {
    validateOrganization(this.organization);
    validateRentalDays(this.rentalDays);
    validateMaxExtensionCount(this.maxExtensionCount);
    validateExtensionDays(this.extensionDays);
    validateTerms(this.terms);
  }

  private void validateOrganization(Organization organization) {
    if (organization == null) {
      throw new DomainException(ErrorCode.INVALID_LOCKER_POLICY_VALUE, "단체는 필수입니다.");
    }
  }

  private void validateRentalDays(int rentalDays) {
    if (rentalDays <= 0) {
      throw new DomainException(ErrorCode.INVALID_LOCKER_POLICY_VALUE, "대여 일수는 0보다 커야 합니다.");
    }
  }

  private void validateMaxExtensionCount(int maxExtensionCount) {
    if (maxExtensionCount < 0) {
      throw new DomainException(ErrorCode.INVALID_LOCKER_POLICY_VALUE, "최대 연장 횟수는 0 이상이어야 합니다.");
    }
  }

  private void validateExtensionDays(int extensionDays) {
    if (extensionDays <= 0) {
      throw new DomainException(ErrorCode.INVALID_LOCKER_POLICY_VALUE, "연장 일수는 0보다 커야 합니다.");
    }
  }

  private void validateTerms(String terms) {
    if (terms == null || terms.isBlank()) {
      throw new DomainException(ErrorCode.INVALID_LOCKER_POLICY_VALUE, "약관은 필수입니다.");
    }
  }
}
