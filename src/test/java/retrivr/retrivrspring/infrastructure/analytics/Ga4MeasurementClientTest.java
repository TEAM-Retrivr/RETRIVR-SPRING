package retrivr.retrivrspring.infrastructure.analytics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.time.LocalDate;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Flow;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import retrivr.retrivrspring.infrastructure.analytics.Ga4MeasurementClient.Result;

class Ga4MeasurementClientTest {
  private final HttpClient http = mock(HttpClient.class);
  private final ObjectMapper mapper = new ObjectMapper();
  private final LocalDate date = LocalDate.of(2027, 1, 1);
  private final Ga4Properties properties =
      new Ga4Properties(Ga4Properties.Mode.SEND, "G-TEST123", "secret+ &", "test-client");
  private final Ga4MeasurementClient client = new Ga4MeasurementClient(properties, mapper, http);

  @SuppressWarnings("unchecked")
  private void respond(int status, String body) throws Exception {
    HttpResponse<String> response = mock(HttpResponse.class);
    when(response.statusCode()).thenReturn(status);
    when(response.body()).thenReturn(body);
    when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);
  }

  @Test
  void debugRequestIsStrictAndHasOnlyExpectedFields() throws Exception {
    respond(200, "{\"validationMessages\":[]}");
    assertThat(client.validate(42L, date, 13L)).isTrue();
    var request = actualRequest();
    assertThat(request.uri().getPath()).isEqualTo("/debug/mp/collect");
    assertThat(request.uri().getRawQuery()).isEqualTo("measurement_id=G-TEST123&api_secret=secret%2B+%26");
    assertThat(request.method()).isEqualTo("POST");
    JsonNode json = readBody(request);
    assertThat(json.path("validation_behavior").asText()).isEqualTo("ENFORCE_RECOMMENDATIONS");
    assertThat(json.path("client_id").asText()).isEqualTo("test-client");
    JsonNode event = json.path("events").get(0);
    assertThat(event.path("name").asText()).isEqualTo("rental_requests_daily_total");
    JsonNode params = event.path("params");
    assertThat(params.size()).isEqualTo(3);
    assertThat(params.path("organization_id").asText()).isEqualTo("42");
    assertThat(params.path("aggregation_date").asText()).isEqualTo("2027-01-01");
    assertThat(params.path("rental_request_total").isIntegralNumber()).isTrue();
    assertThat(params.path("rental_request_total").asLong()).isEqualTo(13L);
    assertThat(json.has("user_id")).isFalse();
  }

  @Test
  void validationMessageRejectsEvent() throws Exception {
    respond(200, "{\"validationMessages\":[{\"validationCode\":\"VALUE_INVALID\"}]}");
    assertThat(client.validate(42L, date, 13L)).isFalse();
  }

  @Test
  void malformedDebugResponseFailsClosed() throws Exception {
    respond(200, "{}");
    assertThat(client.validate(42L, date, 13L)).isFalse();
  }

  @Test
  void collectUsesIngestionEndpointWithoutStrictValidationFlag() throws Exception {
    respond(204, "");
    assertThat(client.collect(42L, date, 13L)).isEqualTo(Result.ACCEPTED);
    var request = actualRequest();
    assertThat(request.uri().getPath()).isEqualTo("/mp/collect");
    assertThat(readBody(request).has("validation_behavior")).isFalse();
  }

  @Test
  void nonSuccessResponseIsRejected() throws Exception {
    respond(503, "");
    assertThat(client.collect(42L, date, 13L)).isEqualTo(Result.REJECTED);
    verify(http, times(1)).send(any(), any());
  }

  @Test
  void transportFailureIsUnknownAndNotRetried() throws Exception {
    when(http.send(any(), any())).thenThrow(new IOException("timeout"));
    assertThat(client.collect(42L, date, 13L)).isEqualTo(Result.UNKNOWN);
    verify(http, times(1)).send(any(), any());
  }

  @Test
  void propertiesDoNotExposeCredentialsInToString() {
    assertThat(properties.toString()).doesNotContain("secret", "test-client", "G-TEST123");
  }

  private HttpRequest actualRequest() throws Exception {
    ArgumentCaptor<HttpRequest> captor = ArgumentCaptor.forClass(HttpRequest.class);
    verify(http).send(captor.capture(), any());
    return captor.getValue();
  }

  private JsonNode readBody(HttpRequest request) throws Exception {
    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
    CompletableFuture<Void> completed = new CompletableFuture<>();
    request.bodyPublisher().orElseThrow().subscribe(new Flow.Subscriber<ByteBuffer>() {
      public void onSubscribe(Flow.Subscription subscription) { subscription.request(Long.MAX_VALUE); }
      public void onNext(ByteBuffer item) {
        byte[] bytes = new byte[item.remaining()];
        item.get(bytes);
        buffer.writeBytes(bytes);
      }
      public void onError(Throwable throwable) { completed.completeExceptionally(throwable); }
      public void onComplete() { completed.complete(null); }
    });
    completed.get();
    return mapper.readTree(buffer.toByteArray());
  }
}
