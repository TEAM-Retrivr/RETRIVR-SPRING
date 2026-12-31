package retrivr.retrivrspring.infrastructure.payment.portone;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClient.Builder;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import retrivr.retrivrspring.domain.entity.membership.enumerate.PaymentProvider;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneBillingKeyInfoResponse;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneBillingKeyPaymentRequest;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneBillingKeyPaymentResponse;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneCancelScheduledPaymentRequest;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneCancelScheduledPaymentResponse;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneCancelPaymentRequest;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneCancelPaymentResponse;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOnePaymentResponse;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOnePaymentScheduleResponse;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOnePaymentSchedulesResponse;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOnePaymentSchedulesResponse.Schedule;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneScheduleBillingPaymentRequest;
import retrivr.retrivrspring.infrastructure.payment.portone.data.PortOneScheduleBillingPaymentResponse;

@Component
@RequiredArgsConstructor
public class PortOneClientImpl implements PortOneClient {

  private static final String IDEMPOTENCY_KEY = "Idempotency-Key";

  private final Builder restClientBuilder;
  private final PortOneProperties properties;
  private final ObjectMapper objectMapper;

  @Override
  public PortOneBillingKeyPaymentResponse chargeBillingKey(
      PortOneBillingKeyPaymentRequest request,
      PaymentProvider provider
  ) {
    PortOneBillingKeyPaymentRequest body = switch (provider) {
      case KAKAOPAY -> request.withDefaults(
          properties.storeId(),
          properties.kakaoPayProperties().channelKey()
      );
      case TOSSPAY -> request.withDefaults(
          properties.storeId(),
          properties.tossPayProperties().channelKey()
      );
      case KGINICIS -> request.withDefaults(
          properties.storeId(),
          properties.kgInicisProperties().channelKey()
      );
    };

    try {
      return restClient().post()
          .uri("/payments/{paymentId}/billing-key", request.paymentId())
          .headers(this::setAuthorization)
          .header(IDEMPOTENCY_KEY, quoteIdempotencyKey(request.paymentId()))
          .body(body.toPortOneBody())
          .retrieve()
          .body(PortOneBillingKeyPaymentResponse.class);
    } catch (RestClientResponseException e) {
      throw responseException("PortOne billing key payment failed", e);
    } catch (RestClientException e) {
      throw new PortOneException("PortOne billing key payment request failed.", e);
    }
  }

  @Override
  public PortOneScheduleBillingPaymentResponse scheduleBillingPayment(
      PortOneScheduleBillingPaymentRequest request,
      PaymentProvider provider
  ) {
    PortOneScheduleBillingPaymentRequest body = switch (provider) {
      case KAKAOPAY -> request.withDefaults(
          properties.storeId(),
          properties.kakaoPayProperties().channelKey()
      );
      case TOSSPAY -> request.withDefaults(
          properties.storeId(),
          properties.tossPayProperties().channelKey()
      );
      case KGINICIS -> request.withDefaults(
          properties.storeId(),
          properties.kgInicisProperties().channelKey()
      );
    };

    try {
      return restClient().post()
          .uri("/payments/{paymentId}/schedule", request.paymentId())
          .headers(this::setAuthorization)
          .header(IDEMPOTENCY_KEY, quoteIdempotencyKey(request.paymentId()))
          .body(body.toPortOneBody())
          .retrieve()
          .body(PortOneScheduleBillingPaymentResponse.class);
    } catch (RestClientResponseException e) {
      throw responseException("PortOne schedule payment failed", e);
    } catch (RestClientException e) {
      throw new PortOneException("PortOne schedule payment request failed.", e);
    }
  }

  @Override
  public PortOneCancelScheduledPaymentResponse cancelScheduledPayment(
      PortOneCancelScheduledPaymentRequest request
  ) {
    PortOneCancelScheduledPaymentRequest body = request.withDefaultStoreId(properties.storeId());

    try {
      return restClient().method(HttpMethod.DELETE)
          .uri("/payment-schedules")
          .headers(this::setAuthorization)
          .header(
              IDEMPOTENCY_KEY,
              quoteIdempotencyKey(String.join(",", request.scheduleIds()))
          )
          .body(body)
          .retrieve()
          .body(PortOneCancelScheduledPaymentResponse.class);
    } catch (RestClientResponseException e) {
      throw responseException("PortOne cancel scheduled payment failed", e);
    } catch (RestClientException e) {
      throw new PortOneException("PortOne cancel scheduled payment request failed.", e);
    }
  }

  @Override
  public PortOnePaymentScheduleResponse getPaymentSchedule(String scheduleId) {
    try {
      return restClient().get()
          .uri(uriBuilder -> uriBuilder
              .path("/payment-schedules/{paymentScheduleId}")
              .queryParam("storeId", properties.storeId())
              .build(scheduleId))
          .headers(this::setAuthorization)
          .retrieve()
          .body(PortOnePaymentScheduleResponse.class);
    } catch (RestClientResponseException e) {
      throw responseException("PortOne get payment schedule failed", e);
    } catch (RestClientException e) {
      throw new PortOneException("PortOne get payment schedule request failed.", e);
    }
  }

  @Override
  public List<Schedule> getPaymentSchedules(
      String billingKey, OffsetDateTime from, OffsetDateTime until
  ) {
    List<Schedule> schedules = new ArrayList<>();
    int pageNumber = 0;
    while (true) {
      PortOnePaymentSchedulesResponse response = getPaymentSchedulesPage(billingKey, from, until, pageNumber);
      if (response == null || response.items() == null || response.page() == null
          || response.page().number() == null || response.page().number() != pageNumber
          || response.page().size() == null || response.page().size() <= 0
          || response.page().totalCount() == null || response.page().totalCount() < 0) {
        throw new PortOneException("PortOne 결제 예약 다건 조회 응답이 불완전합니다.");
      }
      long expected = Math.min((long) response.page().size(),
          response.page().totalCount() - (long) pageNumber * response.page().size());
      if (expected < 0 || response.items().size() != expected) {
        throw new PortOneException("PortOne 결제 예약 조회 결과의 페이지 정보가 일치하지 않습니다.");
      }
      for (Schedule schedule : response.items()) {
        if (schedule == null || schedule.paymentId() == null || schedule.paymentId().isBlank()) {
          throw new PortOneException("PortOne 결제 예약 응답에 paymentId가 없습니다.");
        }
        schedules.add(schedule);
      }
      if ((long) (pageNumber + 1) * response.page().size() >= response.page().totalCount()) {
        return schedules;
      }
      pageNumber++;
    }
  }

  private PortOnePaymentSchedulesResponse getPaymentSchedulesPage(
      String billingKey, OffsetDateTime from, OffsetDateTime until, int pageNumber
  ) {
    try {
      String requestBody = objectMapper.writeValueAsString(Map.of(
          "page", Map.of("number", pageNumber, "size", 50),
          "filter", Map.of("storeId", properties.storeId(), "billingKey", billingKey,
              "from", from.toInstant().toString(), "until", until.toInstant().toString())
      ));
      return restClient().get()
          .uri(uriBuilder -> uriBuilder.path("/payment-schedules")
              .queryParam("requestBody", "{requestBody}")
              .build(requestBody))
          .headers(this::setAuthorization)
          .retrieve()
          .body(PortOnePaymentSchedulesResponse.class);
    } catch (RestClientResponseException exception) {
      throw responseException("PortOne get payment schedules failed", exception);
    } catch (RestClientException | JsonProcessingException exception) {
      throw new PortOneException("PortOne get payment schedules request failed.", exception);
    }
  }

  @Override
  public PortOnePaymentResponse getPayment(String paymentId) {
    try {
      return restClient().get()
          .uri(uriBuilder -> uriBuilder
              .path("/payments/{paymentId}")
              .queryParam("storeId", properties.storeId())
              .build(paymentId))
          .headers(this::setAuthorization)
          .retrieve()
          .body(PortOnePaymentResponse.class);
    } catch (RestClientResponseException e) {
      throw responseException("PortOne get payment failed", e);
    } catch (RestClientException e) {
      throw new PortOneException("PortOne get payment request failed.", e);
    }
  }

  @Override
  public PortOneBillingKeyInfoResponse getBillingKeyInfo(String billingKey) {
    try {
      return restClient().get()
          .uri("/billing-keys/{billingKey}", billingKey)
          .headers(this::setAuthorization)
          .retrieve()
          .body(PortOneBillingKeyInfoResponse.class);
    } catch (RestClientResponseException exception) {
      throw responseException("PortOne get billing key info failed", exception);
    } catch (RestClientException exception) {
      throw new PortOneException("PortOne get billing key info request failed.", exception);
    }
  }

  private RestClient restClient() {
    return restClientBuilder
        .baseUrl(properties.resolvedBaseUrl())
        .build();
  }

  private PortOneException responseException(String operation, RestClientResponseException exception) {
    int status = exception.getStatusCode().value();
    String errorType = null;
    try {
      JsonNode body = objectMapper.readTree(exception.getResponseBodyAsString());
      if (body != null && body.path("type").isTextual()) {
        errorType = body.path("type").asText();
      }
    } catch (JsonProcessingException ignored) {
      // 오류 본문을 해석하지 못해도 HTTP 상태 코드는 보존한다.
    }
    String detail = operation + ". status=" + status + ", type=" + errorType;
    return new PortOneException(detail, status, errorType, exception);
  }

  private void setAuthorization(HttpHeaders headers) {
    headers.set(HttpHeaders.AUTHORIZATION, "PortOne " + properties.apiSecret());
  }

  private String quoteIdempotencyKey(String key) {
    return "\"" + key + "\"";
  }

  @Override
  public PortOneCancelPaymentResponse cancelPayment(
      String paymentId,
      PortOneCancelPaymentRequest request
  ) {
    try {
      return restClient().post()
          .uri("/payments/{paymentId}/cancel", paymentId)
          .headers(this::setAuthorization)
          .header(IDEMPOTENCY_KEY, quoteIdempotencyKey("refund-" + paymentId))
          .body(request)
          .retrieve()
          .body(PortOneCancelPaymentResponse.class);
    } catch (RestClientResponseException e) {
      throw responseException("PortOne cancel payment failed", e);
    } catch (RestClientException e) {
      throw new PortOneException("PortOne cancel payment request failed.", e);
    }
  }
}
