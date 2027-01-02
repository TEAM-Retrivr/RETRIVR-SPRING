package retrivr.retrivrspring.application.service.analytics;

import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import retrivr.retrivrspring.infrastructure.analytics.Ga4MeasurementClient;
import retrivr.retrivrspring.infrastructure.analytics.Ga4MeasurementClient.Result;
import retrivr.retrivrspring.infrastructure.analytics.Ga4Properties;
import retrivr.retrivrspring.infrastructure.analytics.Ga4Properties.Mode;
import retrivr.retrivrspring.infrastructure.repository.analytics.DailyRentalRequestAnalyticsRepository;
import retrivr.retrivrspring.infrastructure.repository.analytics.DailyRentalRequestAnalyticsRepository.DailyCount;

class DailyRentalRequestAnalyticsServiceTest {

  private final DailyRentalRequestAnalyticsRepository repository = mock(DailyRentalRequestAnalyticsRepository.class);
  private final Ga4MeasurementClient client = mock(Ga4MeasurementClient.class);
  private final LocalDate date = LocalDate.of(2027, 1, 1);
  private final DailyCount first = new DailyCount(3L, 12L);
  private final DailyCount second = new DailyCount(7L, 4L);

  @BeforeEach
  void setup() {
    when(repository.countForDate(date)).thenReturn(List.of(first, second));
    when(client.validate(3L, date, 12L)).thenReturn(true);
    when(client.validate(7L, date, 4L)).thenReturn(true);
    when(repository.claim(date, first)).thenReturn(true);
    when(repository.claim(date, second)).thenReturn(true);
    when(client.collect(3L, date, 12L)).thenReturn(Result.ACCEPTED);
    when(client.collect(7L, date, 4L)).thenReturn(Result.ACCEPTED);
  }

  private DailyRentalRequestAnalyticsService service(Mode mode) {
    return new DailyRentalRequestAnalyticsService(
        new Ga4Properties(mode, "G-TEST123", "test-secret", "dedicated-client"), repository, client);
  }

  @Test
  void offDoesNotQueryOrSend() {
    service(Mode.OFF).process(date);
    verifyNoInteractions(repository, client);
  }

  @Test
  void missingCredentialsDoNotQueryOrSend() {
    new DailyRentalRequestAnalyticsService(
        new Ga4Properties(Mode.SEND, "G-TEST123", "", "dedicated-client"), repository, client).process(date);
    verifyNoInteractions(repository, client);
  }

  @Test
  void validateOnlyDoesNotClaimOrCollect() {
    service(Mode.VALIDATE_ONLY).process(date);
    verify(client).validate(3L, date, 12L);
    verify(client).validate(7L, date, 4L);
    verifyNoMoreInteractions(client);
    verify(repository).countForDate(date);
    verifyNoMoreInteractions(repository);
  }

  @Test
  void validatesClaimsThenCollectsEachOrganization() {
    service(Mode.SEND).process(date);
    InOrder order = inOrder(repository, client);
    order.verify(repository).countForDate(date);
    order.verify(repository).alreadyClaimed(date, 3L);
    order.verify(client).validate(3L, date, 12L);
    order.verify(repository).claim(date, first);
    order.verify(client).collect(3L, date, 12L);
    order.verify(repository).complete(date, 3L, Result.ACCEPTED);
    order.verify(repository).alreadyClaimed(date, 7L);
    order.verify(client).validate(7L, date, 4L);
    order.verify(repository).claim(date, second);
    order.verify(client).collect(7L, date, 4L);
    order.verify(repository).complete(date, 7L, Result.ACCEPTED);
  }

  @Test
  void existingClaimSkipsBothValidationAndCollect() {
    when(repository.alreadyClaimed(date, 3L)).thenReturn(true);
    service(Mode.SEND).process(date);
    verify(client, never()).validate(3L, date, 12L);
    verify(client, never()).collect(3L, date, 12L);
    verify(repository, never()).claim(date, first);
    verify(client).collect(7L, date, 4L);
  }

  @Test
  void lostConcurrentClaimSkipsCollect() {
    when(repository.claim(date, first)).thenReturn(false);
    service(Mode.SEND).process(date);
    verify(client, never()).collect(3L, date, 12L);
    verify(client).collect(7L, date, 4L);
  }

  @Test
  void invalidEventDoesNotClaimOrCollectAndOtherOrganizationsContinue() {
    when(client.validate(3L, date, 12L)).thenReturn(false);
    service(Mode.SEND).process(date);
    verify(repository, never()).claim(date, first);
    verify(client, never()).collect(3L, date, 12L);
    verify(client).collect(7L, date, 4L);
  }

  @Test
  void ambiguousPostIsRecordedWithoutRetryAndOtherOrganizationsContinue() {
    when(client.collect(3L, date, 12L)).thenReturn(Result.UNKNOWN);
    service(Mode.SEND).process(date);
    verify(repository).complete(date, 3L, Result.UNKNOWN);
    verify(client, times(1)).collect(3L, date, 12L);
    verify(client).collect(7L, date, 4L);
  }

  @Test
  void rejectedPostIsRecordedWithoutRetry() {
    when(client.collect(3L, date, 12L)).thenReturn(Result.REJECTED);
    service(Mode.SEND).process(date);
    verify(repository).complete(date, 3L, Result.REJECTED);
    verify(client, times(1)).collect(3L, date, 12L);
  }

  @Test
  void failingRepositoryForOneOrganizationDoesNotStopOthers() {
    when(repository.claim(date, first)).thenThrow(new IllegalStateException("DB unavailable"));
    service(Mode.SEND).process(date);
    verify(client, never()).collect(3L, date, 12L);
    verify(client).collect(7L, date, 4L);
  }

  @Test
  void emptyAggregationSendsNothing() {
    when(repository.countForDate(date)).thenReturn(List.of());
    service(Mode.SEND).process(date);
    verifyNoInteractions(client);
  }
}
