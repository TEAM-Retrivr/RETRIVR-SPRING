package retrivr.retrivrspring.domain.repository.membership.pass;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import retrivr.retrivrspring.domain.entity.membership.MembershipPass;
import retrivr.retrivrspring.domain.entity.membership.Payment;
import retrivr.retrivrspring.domain.entity.membership.enumerate.MembershipPassStatus;
import retrivr.retrivrspring.domain.entity.membership.enumerate.MembershipPassType;
import retrivr.retrivrspring.domain.entity.organization.Organization;

public interface MembershipPassRepository extends JpaRepository<MembershipPass, String> {

  Optional<MembershipPass> findFirstByOrganizationOrderBySequenceDesc(Organization organization);

  Optional<MembershipPass> findByPayment(Payment payment);

  Optional<MembershipPass> findFirstByOrganizationAndStatusOrderBySequenceDesc(Organization organization, MembershipPassStatus status);

  Optional<MembershipPass> findFirstByOrganizationAndStatusOrderBySequenceAsc(Organization organization, MembershipPassStatus status);

  Optional<MembershipPass> findFirstByOrganizationAndStatusAndSourceTypeOrderBySequenceAsc(Organization organization, MembershipPassStatus status, MembershipPassType sourceType);

  List<MembershipPass> findAllByOrganizationAndSourceTypeAndStatusIsNotOrderBySequenceAsc(Organization organization, MembershipPassType sourceType, MembershipPassStatus status);

  List<MembershipPass> findAllByOrganizationAndStatusInOrderBySequenceAsc(
      Organization organization, List<MembershipPassStatus> statuses
  );

  @Query("""
      select mp.organization.id
      from MembershipPass mp
      where (mp.status in (:activeStatus, :registeredStatus) and mp.endAt <= :now)
         or (mp.status = :registeredStatus and mp.startAt <= :now and mp.endAt > :now
             and not exists (
               select currentPass.id from MembershipPass currentPass
               where currentPass.organization = mp.organization
                 and currentPass.status = :activeStatus and currentPass.endAt > :now
             ))
      group by mp.organization.id
      order by min(mp.endAt) asc
  """)
  List<Long> findOrganizationIdsWithDuePasses(
      @Param("activeStatus") MembershipPassStatus activeStatus,
      @Param("registeredStatus") MembershipPassStatus registeredStatus,
      @Param("now") LocalDateTime now
  );
}
