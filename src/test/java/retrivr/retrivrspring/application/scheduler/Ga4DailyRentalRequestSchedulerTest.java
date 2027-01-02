package retrivr.retrivrspring.application.scheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import retrivr.retrivrspring.application.service.analytics.DailyRentalRequestAnalyticsService;
import retrivr.retrivrspring.infrastructure.analytics.Ga4Properties;

class Ga4DailyRentalRequestSchedulerTest {

  @Test
  void previousDayUsesKoreanMidnightRatherThanUtc() {
    Clock before = Clock.fixed(Instant.parse("2027-01-01T14:59:59Z"), ZoneOffset.UTC);
    Clock after = Clock.fixed(Instant.parse("2027-01-01T15:00:00Z"), ZoneOffset.UTC);
    assertThat(Ga4DailyRentalRequestScheduler.previousDay(before)).isEqualTo(LocalDate.of(2026, 12, 31));
    assertThat(Ga4DailyRentalRequestScheduler.previousDay(after)).isEqualTo(LocalDate.of(2027, 1, 1));
  }

  @Test
  void disabledSchedulerDoesNotRunService() {
    var service = mock(DailyRentalRequestAnalyticsService.class);
    var scheduler = new Ga4DailyRentalRequestScheduler(
        new Ga4Properties(Ga4Properties.Mode.OFF, "", "", ""), service);
    scheduler.sendPreviousDay();
    verifyNoInteractions(service);
  }
}
