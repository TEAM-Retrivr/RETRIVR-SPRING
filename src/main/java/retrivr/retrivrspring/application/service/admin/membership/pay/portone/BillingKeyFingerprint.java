package retrivr.retrivrspring.application.service.admin.membership.pay.portone;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class BillingKeyFingerprint {

  private BillingKeyFingerprint() {
  }

  public static String of(String billingKey) {
    try {
      byte[] hash = MessageDigest.getInstance("SHA-256")
          .digest(billingKey.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(hash);
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 is unavailable", exception);
    }
  }

  public static boolean matches(String expectedFingerprint, String billingKey) {
    return expectedFingerprint != null && billingKey != null && !billingKey.isBlank()
        && expectedFingerprint.equals(of(billingKey));
  }
}
