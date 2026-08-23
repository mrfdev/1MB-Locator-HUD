package dev.mrfdev.locatorhud.cmi;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Objects;

/** Verifies signed protocol messages against one explicitly pinned X.509 Ed25519 key. */
public final class Ed25519SnapshotVerifier {
    private final int keyId;
    private final PublicKey publicKey;

    public Ed25519SnapshotVerifier(int keyId, byte[] x509PublicKey) {
        if (keyId < 0) {
            throw new IllegalArgumentException("keyId must be non-negative");
        }
        Objects.requireNonNull(x509PublicKey, "x509PublicKey");
        try {
            this.publicKey = KeyFactory.getInstance("Ed25519")
                .generatePublic(new X509EncodedKeySpec(x509PublicKey.clone()));
        } catch (GeneralSecurityException exception) {
            throw new IllegalArgumentException("Invalid X.509 Ed25519 public key", exception);
        }
        this.keyId = keyId;
    }

    public int keyId() {
        return this.keyId;
    }

    public boolean verify(CmiSpeedProtocol.SignedMessage message) {
        Objects.requireNonNull(message, "message");
        int messageKeyId = switch (message) {
            case CmiSpeedProtocol.Snapshot snapshot -> snapshot.identity().keyId();
            case CmiSpeedProtocol.Result result -> result.identity().keyId();
        };
        if (messageKeyId != this.keyId) {
            return false;
        }
        try {
            Signature verifier = Signature.getInstance("Ed25519");
            verifier.initVerify(this.publicKey);
            verifier.update(CmiSpeedProtocol.canonicalSigningBytes(message));
            return verifier.verify(message.signature());
        } catch (GeneralSecurityException | CmiSpeedProtocol.ProtocolException exception) {
            return false;
        }
    }
}
