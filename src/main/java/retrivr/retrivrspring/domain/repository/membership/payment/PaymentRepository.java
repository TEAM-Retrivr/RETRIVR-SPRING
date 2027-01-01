package retrivr.retrivrspring.domain.repository.membership.payment;

import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import retrivr.retrivrspring.domain.entity.membership.Payment;
import retrivr.retrivrspring.domain.entity.membership.enumerate.PaymentStatus;
import retrivr.retrivrspring.domain.entity.membership.enumerate.SubscriptionStatus;
import retrivr.retrivrspring.domain.entity.organization.Organization;

public interface PaymentRepository extends JpaRepository<Payment, String> {

  Optional<Payment> findByIdAndOrganization(String id, Organization organization);

  @Query("select p.organization.id from Payment p where p.id = :paymentId")
  Optional<Long> findOrganizationIdByPaymentId(@Param("paymentId") String paymentId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from Payment p where p.id = :paymentId")
  Optional<Payment> findWithLockById(@Param("paymentId") String paymentId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from Payment p where p.id = :paymentId and p.status = :status")
  Optional<Payment> findByIdAndStatus(
      @Param("paymentId") String paymentId,
      @Param("status") PaymentStatus status
  );

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from Payment p where p.organization = :organization and p.status = :status")
  Optional<Payment> findByOrganizationAndStatus(
      @Param("organization") Organization organization,
      @Param("status") PaymentStatus status
  );

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from Payment p where p.organization = :organization and p.status in :statuses")
  List<Payment> findWithLockByOrganizationAndStatusIn(
      @Param("organization") Organization organization,
      @Param("statuses") List<PaymentStatus> statuses
  );

  Optional<Payment> findFirstByOrganizationAndStatusInOrderByCreatedAtDesc(
      Organization organization,
      List<PaymentStatus> statuses
  );

  Optional<Payment> findFirstByOrganizationOrderByCreatedAtDescIdDesc(Organization organization);

  @Query("""
      select p.id
      from Payment p
      where p.status = :status
        and p.failedAt <= :retryBefore
      order by p.failedAt asc
      """)
  List<String> findIdsForReconciliation(
      @Param("status") PaymentStatus status,
      @Param("retryBefore") LocalDateTime retryBefore,
      Pageable pageable
  );

  @Query("""
      select p.id
      from Payment p
      where p.status in :statuses
        and p.failedAt <= :retryBefore
      order by p.failedAt asc
      """)
  List<String> findIdsForCompensation(
      @Param("statuses") List<PaymentStatus> statuses,
      @Param("retryBefore") LocalDateTime retryBefore,
      Pageable pageable
  );

  @Query("""
      select p.id
      from Payment p
      where p.status in :statuses
        and p.failedAt <= :retryBefore
      order by p.failedAt asc
      """)
  List<String> findIdsForScheduleRetry(
      @Param("statuses") List<PaymentStatus> statuses,
      @Param("retryBefore") LocalDateTime retryBefore,
      Pageable pageable
  );

  @Query("""
      select p.id from Payment p
      where p.status = :status and p.scheduledBillingAt <= :retryBefore
      order by p.scheduledBillingAt asc
      """)
  List<String> findDueScheduledIdsForRecovery(
      @Param("status") PaymentStatus status,
      @Param("retryBefore") LocalDateTime retryBefore,
      Pageable pageable
  );

  @Query("""
      select p.id
      from Payment p
      where p.status = :status
        and p.createdAt <= :retryBefore
      order by p.createdAt asc
      """)
  List<String> findPendingIdsForRecovery(
      @Param("status") PaymentStatus status,
      @Param("retryBefore") LocalDateTime retryBefore,
      Pageable pageable
  );

  @Query("""
      select p.id
      from Payment p
      where p.status = :paymentStatus
        and p.scheduledBillingAt is null
        and p.paidAt <= :retryBefore
        and exists (
          select s.id from Subscription s
          where s.organization = p.organization and s.status = :subscriptionStatus
        )
        and not exists (
          select mp.id from MembershipPass mp where mp.payment = p
        )
        and not exists (
          select newer.id from Payment newer
          where newer.organization = p.organization
            and (newer.createdAt > p.createdAt
              or (newer.createdAt = p.createdAt and newer.id > p.id))
        )
      order by p.paidAt asc
      """)
  List<String> findSuccessfulStartIdsForRecovery(
      @Param("paymentStatus") PaymentStatus paymentStatus,
      @Param("subscriptionStatus") SubscriptionStatus subscriptionStatus,
      @Param("retryBefore") LocalDateTime retryBefore,
      Pageable pageable
  );
}
