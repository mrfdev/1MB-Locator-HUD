package dev.mrfdev.locatorhud.cmi;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

/** Production-only trust anchor for signed CMI speed authority. */
public final class CmiSpeedTrust {
    private static final int PRODUCTION_KEY_ID = 1;
    private static final String PRODUCTION_PUBLIC_KEY_BASE64 =
        "MCowBQYDK2VwAyEAUKQTDRsijMnnFgtG1EmOGMStVM15biVR8wGa5rQz80Q=";
    private static final String PRODUCTION_FINGERPRINT =
        "c183896bee81ed7600854178736f46e047a354ee0bc21efdbdffb5261e96b5fc";
    private static final TrustAnchor PRODUCTION = loadProduction();

    private CmiSpeedTrust() {
    }

    public static Optional<TrustAnchor> production() {
        return Optional.ofNullable(PRODUCTION);
    }

    private static TrustAnchor loadProduction() {
        try {
            byte[] publicKey = Base64.getDecoder().decode(PRODUCTION_PUBLIC_KEY_BASE64);
            byte[] actualFingerprint = MessageDigest.getInstance("SHA-256").digest(publicKey);
            byte[] expectedFingerprint = HexFormat.of().parseHex(PRODUCTION_FINGERPRINT);
            if (!MessageDigest.isEqual(expectedFingerprint, actualFingerprint)) {
                return null;
            }
            return new TrustAnchor(PRODUCTION_KEY_ID, publicKey);
        } catch (IllegalArgumentException | NoSuchAlgorithmException exception) {
            return null;
        }
    }

    public record TrustAnchor(int keyId, byte[] x509PublicKey) {
        public TrustAnchor {
            if (keyId < 0) {
                throw new IllegalArgumentException("keyId must be non-negative");
            }
            if (x509PublicKey == null || x509PublicKey.length == 0) {
                throw new IllegalArgumentException("x509PublicKey must not be empty");
            }
            x509PublicKey = x509PublicKey.clone();
        }

        @Override
        public byte[] x509PublicKey() {
            return this.x509PublicKey.clone();
        }
    }
}
