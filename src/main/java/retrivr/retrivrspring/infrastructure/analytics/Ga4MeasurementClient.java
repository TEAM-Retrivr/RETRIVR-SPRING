package retrivr.retrivrspring.infrastructure.analytics;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class Ga4MeasurementClient {

  private static final String BASE_URL = "https://www.google-analytics.com";
  private static final String EVENT_NAME = "rental_requests_daily_total";
  private final Ga4Properties properties;
  private final ObjectMapper objectMapper;
  private final HttpClient httpClient;

  @Autowired
  public Ga4MeasurementClient(Ga4Properties properties, ObjectMapper objectMapper) {
    this(properties, objectMapper, HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(3))
        .followRedirects(HttpClient.Redirect.NEVER)
        .build());
  }

  Ga4MeasurementClient(Ga4Properties properties, ObjectMapper objectMapper, HttpClient httpClient) {
    this.properties = properties;
    this.objectMapper = objectMapper;
    this.httpClient = httpClient;
  }

  public enum Result {
    ACCEPTED, REJECTED, UNKNOWN
  }

  // Validation requests are not ingested into GA4 reports.
  public boolean validate(long organizationId, LocalDate date, long count) {
    try {
      HttpResponse<String> response = execute(true, organizationId, date, count);
      if (!isSuccessful(response.statusCode())) {
        return false;
      }
      JsonNode messages = objectMapper.readTree(response.body()).path("validationMessages");
      return messages.isArray() && messages.isEmpty();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return false;
    } catch (IOException | RuntimeException e) {
      return false;
    }
  }

  // A 2xx indicates HTTP receipt, not guaranteed ingestion. Do not retry an
  // ambiguous or rejected POST: Measurement Protocol has no per-event idempotency key.
  public Result collect(long organizationId, LocalDate date, long count) {
    try {
      return isSuccessful(execute(false, organizationId, date, count).statusCode())
          ? Result.ACCEPTED : Result.REJECTED;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return Result.UNKNOWN;
    } catch (IOException | RuntimeException e) {
      return Result.UNKNOWN;
    }
  }

  private HttpResponse<String> execute(boolean validation, long organizationId, LocalDate date,
      long count) throws IOException, InterruptedException {
    URI uri = URI.create(BASE_URL + (validation ? "/debug/mp/collect" : "/mp/collect")
        + "?measurement_id=" + encode(properties.measurementId())
        + "&api_secret=" + encode(properties.apiSecret()));
    HttpRequest request = HttpRequest.newBuilder(uri)
        .timeout(Duration.ofSeconds(5))
        .header("Content-Type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(
            objectMapper.writeValueAsString(payload(validation, organizationId, date, count))))
        .build();
    return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
  }

  Map<String, Object> payload(boolean validation, long organizationId, LocalDate date, long count) {
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("client_id", properties.clientId());
    if (validation) {
      payload.put("validation_behavior", "ENFORCE_RECOMMENDATIONS");
    }
    payload.put("events", List.of(Map.of(
        "name", EVENT_NAME,
        "params", Map.of("organization_id", Long.toString(organizationId),
            "aggregation_date", date.toString(), "rental_request_total", count))));
    return payload;
  }

  private static boolean isSuccessful(int code) {
    return code >= 200 && code < 300;
  }

  private static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }
}
