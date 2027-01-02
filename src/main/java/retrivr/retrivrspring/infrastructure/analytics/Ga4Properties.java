package retrivr.retrivrspring.infrastructure.analytics;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "ga4")
public record Ga4Properties(Mode mode, String measurementId, String apiSecret, String clientId) {

  public enum Mode {
    OFF, VALIDATE_ONLY, SEND
  }

  public boolean isEnabled() {
    return mode != null && mode != Mode.OFF;
  }

  public boolean isConfigured() {
    return measurementId != null && measurementId.matches("G-[A-Z0-9]+")
        && apiSecret != null && !apiSecret.isBlank()
        && clientId != null && !clientId.isBlank();
  }

  // Never include the API secret or the analytics client identifier in logs.
  @Override
  public String toString() {
    return "Ga4Properties[mode=" + mode + "]";
  }
}
