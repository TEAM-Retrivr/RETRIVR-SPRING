package retrivr.retrivrspring.application.scheduler;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import retrivr.retrivrspring.application.service.analytics.DailyRentalRequestAnalyticsService;
import retrivr.retrivrspring.infrastructure.analytics.Ga4Properties;

@Component
@Slf4j
public class Ga4DailyRentalRequestScheduler {

  static final ZoneId KST = ZoneId.of("Asia/Seoul");
  private final Ga4Properties properties;
  private final DailyRentalRequestAnalyticsService service;
  private final AtomicBoolean running = new AtomicBoolean();

  public Ga4DailyRentalRequestScheduler(Ga4Properties properties,
      DailyRentalRequestAnalyticsService service) {
    this.properties = properties;
    this.service = service;
  }

  @Scheduled(cron = "${ga4.cron:0 10 0 * * *}", zone = "Asia/Seoul")
  public void sendPreviousDay() {
    if (!properties.isEnabled() || !running.compareAndSet(false, true)) {
      return;
    }
    LocalDate date = previousDay(Clock.systemUTC());
    // Separate from the main scheduling thread; GA4 calls must not delay rental expiry
    // or scheduled payment recovery.
    Thread.startVirtualThread(() -> {
      try {
        service.process(date);
      } catch (RuntimeException e) {
        log.error("GA4 daily rental job failed: date={}, type={}", date, e.getClass().getSimpleName());
      } finally {
        running.set(false);
      }
    });
  }

  static LocalDate previousDay(Clock clock) {
    return LocalDate.now(clock.withZone(KST)).minusDays(1);
  }
}
