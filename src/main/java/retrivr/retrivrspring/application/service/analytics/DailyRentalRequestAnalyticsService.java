package retrivr.retrivrspring.application.service.analytics;

import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import retrivr.retrivrspring.infrastructure.analytics.Ga4MeasurementClient;
import retrivr.retrivrspring.infrastructure.analytics.Ga4Properties;
import retrivr.retrivrspring.infrastructure.analytics.Ga4Properties.Mode;
import retrivr.retrivrspring.infrastructure.repository.analytics.DailyRentalRequestAnalyticsRepository;
import retrivr.retrivrspring.infrastructure.repository.analytics.DailyRentalRequestAnalyticsRepository.DailyCount;

@Service
@Slf4j
@RequiredArgsConstructor
public class DailyRentalRequestAnalyticsService {

  private final Ga4Properties properties;
  private final DailyRentalRequestAnalyticsRepository repository;
  private final Ga4MeasurementClient client;

  public void process(LocalDate date) {
    if (!properties.isEnabled()) {
      return;
    }
    if (!properties.isConfigured()) {
      log.warn("GA4 daily rental analytics skipped: required configuration missing or invalid");
      return;
    }
    for (DailyCount count : repository.countForDate(date)) {
      if (Thread.currentThread().isInterrupted()) {
        return;
      }
      try {
        processOrganization(date, count);
      } catch (RuntimeException e) {
        // Never log exceptions containing the Measurement Protocol URI (including its secret).
        log.error("GA4 daily rental analytics failed: date={}, organizationId={}, type={}",
            date, count.organizationId(), e.getClass().getSimpleName());
      }
    }
  }

  private void processOrganization(LocalDate date, DailyCount count) {
    long organizationId = count.organizationId();
    boolean validateOnly = properties.mode() == Mode.VALIDATE_ONLY;
    if (!validateOnly && repository.alreadyClaimed(date, organizationId)) {
      return;
    }
    if (!client.validate(organizationId, date, count.total())) {
      log.warn("GA4 daily rental validation failed: date={}, organizationId={}", date, organizationId);
      return;
    }
    if (validateOnly) {
      log.info("GA4 daily rental validation passed: date={}, organizationId={}, total={}",
          date, organizationId, count.total());
      return;
    }
    if (!repository.claim(date, count)) {
      return;
    }
    var result = client.collect(organizationId, date, count.total());
    repository.complete(date, organizationId, result);
    if (result == Ga4MeasurementClient.Result.ACCEPTED) {
      log.info("GA4 daily rental event received: date={}, organizationId={}, total={}",
          date, organizationId, count.total());
    } else {
      log.warn("GA4 daily rental event not confirmed: date={}, organizationId={}, result={}",
          date, organizationId, result);
    }
  }
}
