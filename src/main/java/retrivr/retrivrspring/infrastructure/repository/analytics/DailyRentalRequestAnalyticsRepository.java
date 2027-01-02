package retrivr.retrivrspring.infrastructure.repository.analytics;

import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import retrivr.retrivrspring.infrastructure.analytics.Ga4MeasurementClient.Result;

@Repository
@RequiredArgsConstructor
public class DailyRentalRequestAnalyticsRepository {

  private final JdbcTemplate jdbcTemplate;

  public record DailyCount(long organizationId, long total) {}

  // Both tables store local KST timestamps (the application Docker image uses Asia/Seoul).
  // Count persisted request rows, independent of their current status or item/unit count.
  @Transactional(readOnly = true)
  public List<DailyCount> countForDate(LocalDate date) {
    return jdbcTemplate.query("""
        select organization_id, sum(request_count)::bigint as total
        from (
          select organization_id, count(*) as request_count from rental
          where created_at >= ? and created_at < ?
          group by organization_id
          union all
          select organization_id, count(*) as request_count from locker_rental
          where created_at >= ? and created_at < ?
          group by organization_id
        ) requests
        group by organization_id
        order by organization_id
        """, (rs, row) -> new DailyCount(rs.getLong("organization_id"), rs.getLong("total")),
        date.atStartOfDay(), date.plusDays(1).atStartOfDay(),
        date.atStartOfDay(), date.plusDays(1).atStartOfDay());
  }

  @Transactional(readOnly = true)
  public boolean alreadyClaimed(LocalDate date, long organizationId) {
    return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
        select exists(select 1 from ga4_daily_rental_request_delivery
          where aggregation_date = ? and organization_id = ?)
        """, Boolean.class, date, organizationId));
  }

  // Commit the unique claim before making the HTTP POST, including across app instances.
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public boolean claim(LocalDate date, DailyCount count) {
    return jdbcTemplate.update("""
        insert into ga4_daily_rental_request_delivery
          (aggregation_date, organization_id, rental_request_total, status)
        values (?, ?, ?, 'SENDING')
        on conflict (aggregation_date, organization_id) do nothing
        """, date, count.organizationId(), count.total()) == 1;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void complete(LocalDate date, long organizationId, Result result) {
    jdbcTemplate.update("""
        update ga4_daily_rental_request_delivery
        set status = ?, finished_at = current_timestamp
        where aggregation_date = ? and organization_id = ? and status = 'SENDING'
        """, result.name(), date, organizationId);
  }
}
