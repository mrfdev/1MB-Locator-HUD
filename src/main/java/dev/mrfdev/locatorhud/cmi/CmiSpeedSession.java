package dev.mrfdev.locatorhud.cmi;

import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.LongSupplier;

/**
 * Fail-closed connection authority for one original server entry and one authenticated player.
 * Instances are intentionally connection-scoped and retain no authority across reconnects.
 */
public final class CmiSpeedSession {
    public static final long MAX_AUTHORITY_LIFETIME_MILLIS = 60_000L;
    public static final int MAX_PENDING_REQUESTS = 16;

    private final UUID expectedPlayerId;
    private final Ed25519SnapshotVerifier verifier;
    private final LongSupplier clock;
    private final TreeSet<Long> pendingRequestIds = new TreeSet<>();

    private State state;
    private byte[] expectedNonce;
    private CmiSpeedProtocol.Identity identity;
    private Authority authority;
    private long signedExpiryEpochMillis;
    private long lastIssuedRequestId;
    private long lastAcceptedResultId;
    private long lastAcceptedMessageSequence;

    public CmiSpeedSession(
        String originalServerEntry,
        UUID expectedPlayerId,
        int pinnedKeyId,
        byte[] pinnedX509PublicKey
    ) {
        this(
            originalServerEntry,
            expectedPlayerId,
            new Ed25519SnapshotVerifier(pinnedKeyId, pinnedX509PublicKey),
            System::currentTimeMillis
        );
    }

    CmiSpeedSession(
        String originalServerEntry,
        UUID expectedPlayerId,
        Ed25519SnapshotVerifier verifier,
        LongSupplier clock
    ) {
        this.expectedPlayerId = Objects.requireNonNull(expectedPlayerId, "expectedPlayerId");
        this.verifier = Objects.requireNonNull(verifier, "verifier");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.state = OriginalServerGate.allows(originalServerEntry)
            ? State.READY
            : State.HOST_REJECTED;
    }

    public State state() {
        expireIfNeeded();
        return this.state;
    }

    public boolean hasAuthority() {
        expireIfNeeded();
        return this.state == State.ACTIVE && this.authority != null;
    }

    public Optional<Authority> authority() {
        expireIfNeeded();
        return Optional.ofNullable(this.authority);
    }

    /** Starts the only negotiation allowed for this connection-scoped instance. */
    public byte[] beginHello(byte[] nonce, String clientVersion)
        throws CmiSpeedProtocol.ProtocolException {
        if (this.state != State.READY) {
            throw new IllegalStateException("Session is not ready to negotiate: " + this.state);
        }
        CmiSpeedProtocol.Hello hello = new CmiSpeedProtocol.Hello(
            CmiSpeedProtocol.VERSION,
            nonce,
            clientVersion
        );
        byte[] payload = CmiSpeedProtocol.encode(hello);
        this.expectedNonce = hello.nonce();
        this.state = State.NEGOTIATING;
        return payload;
    }

    /**
     * Accepts an initial or refresh snapshot. Any malformed, unbound, expired, or incorrectly
     * signed payload permanently invalidates this connection-scoped session.
     */
    public boolean acceptSnapshot(byte[] payload) {
        if (this.state != State.NEGOTIATING
            && this.state != State.ACTIVE
            && this.state != State.UNAVAILABLE) {
            invalidate();
            return false;
        }
        try {
            CmiSpeedProtocol.Message decoded = CmiSpeedProtocol.decode(payload);
            if (!(decoded instanceof CmiSpeedProtocol.Snapshot snapshot)
                || !validSignedIdentity(snapshot.identity(), snapshot.expiresAtEpochMillis())
                || !this.verifier.verify(snapshot)
                || this.identity != null && !sameSessionCore(this.identity, snapshot.identity())
                || this.identity != null && snapshot.sequence() <= this.lastAcceptedMessageSequence) {
                invalidate();
                return false;
            }

            boolean initialSnapshot = this.identity == null;
            this.identity = snapshot.identity();
            if (initialSnapshot) {
                this.pendingRequestIds.clear();
                this.lastIssuedRequestId = 0L;
                this.lastAcceptedResultId = 0L;
                this.lastAcceptedMessageSequence = 0L;
            }
            this.lastAcceptedMessageSequence = snapshot.sequence();
            applyAuthority(
                snapshot.identity(),
                snapshot.walkPresetMask(),
                snapshot.flyPresetMask(),
                snapshot.movementType(),
                snapshot.currentMultiplier(),
                snapshot.expiresAtEpochMillis()
            );
            return true;
        } catch (CmiSpeedProtocol.ProtocolException | RuntimeException exception) {
            invalidate();
            return false;
        }
    }

    /** Creates a request only when the signed live capability supports that preset. */
    public byte[] createRequest(long requestId, CmiSpeedProtocol.Preset preset)
        throws CmiSpeedProtocol.ProtocolException {
        expireIfNeeded();
        if (this.state != State.ACTIVE || this.authority == null) {
            throw new IllegalStateException("No active CMI speed authority");
        }
        Objects.requireNonNull(preset, "preset");
        if ((this.identity.capabilityMask() & CmiSpeedProtocol.CAPABILITY_SET) == 0) {
            throw new IllegalStateException("The server did not grant set capability");
        }
        if (!this.authority.supports(preset)) {
            throw new IllegalArgumentException("Preset is unavailable for the current movement type");
        }
        if (requestId <= this.lastIssuedRequestId) {
            throw new IllegalArgumentException("requestId must increase monotonically");
        }
        if (this.pendingRequestIds.size() >= MAX_PENDING_REQUESTS) {
            throw new IllegalStateException("Too many pending CMI speed requests");
        }

        CmiSpeedProtocol.Request request = new CmiSpeedProtocol.Request(
            CmiSpeedProtocol.VERSION,
            this.identity.sessionId(),
            requestId,
            preset
        );
        byte[] payload = CmiSpeedProtocol.encode(request);
        this.pendingRequestIds.add(requestId);
        this.lastIssuedRequestId = requestId;
        return payload;
    }

    /**
     * Accepts a signed result for an actually issued, monotonically newer request. Invalid or
     * replayed payloads clear all authority rather than being treated as harmless status text.
     */
    public Optional<CmiSpeedProtocol.Result> acceptResult(byte[] payload) {
        expireIfNeeded();
        if (this.state != State.ACTIVE || this.authority == null || this.identity == null) {
            invalidate();
            return Optional.empty();
        }
        try {
            CmiSpeedProtocol.Message decoded = CmiSpeedProtocol.decode(payload);
            if (!(decoded instanceof CmiSpeedProtocol.Result result)
                || !sameSessionCore(this.identity, result.identity())
                || !validSignedIdentity(result.identity(), result.expiresAtEpochMillis())
                || !this.verifier.verify(result)
                || result.sequence() <= this.lastAcceptedMessageSequence
                || result.requestId() <= this.lastAcceptedResultId
                || this.pendingRequestIds.isEmpty()
                || result.requestId() != this.pendingRequestIds.first()) {
                invalidate();
                return Optional.empty();
            }

            this.pendingRequestIds.remove(result.requestId());
            this.lastAcceptedResultId = result.requestId();
            this.lastAcceptedMessageSequence = result.sequence();
            this.identity = result.identity();
            if (retainsAuthority(result.status())) {
                applyAuthority(
                    result.identity(),
                    result.walkPresetMask(),
                    result.flyPresetMask(),
                    result.movementType(),
                    result.currentMultiplier(),
                    result.expiresAtEpochMillis()
                );
            } else {
                retireAuthority(result.expiresAtEpochMillis());
            }
            return Optional.of(result);
        } catch (CmiSpeedProtocol.ProtocolException | RuntimeException exception) {
            invalidate();
            return Optional.empty();
        }
    }

    /** Clears connection authority after an ordinary disconnect. */
    public void disconnect() {
        clearAuthority();
        this.state = State.DISCONNECTED;
    }

    /** Applies the bounded expiry immediately and returns whether authority remains active. */
    public boolean expireIfNeeded() {
        if ((this.state == State.ACTIVE || this.state == State.UNAVAILABLE)
            && this.authorityExpiry() <= this.clock.getAsLong()) {
            clearAuthority();
            this.state = State.EXPIRED;
        }
        return this.state == State.ACTIVE;
    }

    private boolean validSignedIdentity(
        CmiSpeedProtocol.Identity candidate,
        long expiresAtEpochMillis
    ) {
        long now = this.clock.getAsLong();
        long lifetime = expiresAtEpochMillis - now;
        return candidate.keyId() == this.verifier.keyId()
            && this.expectedNonce != null
            && Arrays.equals(candidate.nonce(), this.expectedNonce)
            && candidate.playerId().equals(this.expectedPlayerId)
            && lifetime > 0L
            && lifetime <= MAX_AUTHORITY_LIFETIME_MILLIS;
    }

    private void applyAuthority(
        CmiSpeedProtocol.Identity nextIdentity,
        int walkPresetMask,
        int flyPresetMask,
        CmiSpeedProtocol.MovementType movementType,
        double currentMultiplier,
        long expiresAtEpochMillis
    ) {
        this.signedExpiryEpochMillis = expiresAtEpochMillis;
        if ((nextIdentity.capabilityMask() & CmiSpeedProtocol.CAPABILITY_READ) == 0) {
            this.authority = null;
            this.pendingRequestIds.clear();
            this.state = State.UNAVAILABLE;
            return;
        }
        this.authority = new Authority(
            nextIdentity.sessionId(),
            nextIdentity.serverId(),
            nextIdentity.capabilityMask(),
            walkPresetMask,
            flyPresetMask,
            movementType,
            currentMultiplier,
            expiresAtEpochMillis
        );
        this.state = State.ACTIVE;
    }

    private long authorityExpiry() {
        return this.signedExpiryEpochMillis;
    }

    private void retireAuthority(long expiresAtEpochMillis) {
        this.signedExpiryEpochMillis = expiresAtEpochMillis;
        this.authority = null;
        this.pendingRequestIds.clear();
        this.state = State.UNAVAILABLE;
    }

    private static boolean retainsAuthority(CmiSpeedProtocol.ResultStatus status) {
        return status == CmiSpeedProtocol.ResultStatus.APPLIED
            || status == CmiSpeedProtocol.ResultStatus.ALREADY_ACTIVE;
    }

    private static boolean sameSessionCore(
        CmiSpeedProtocol.Identity expected,
        CmiSpeedProtocol.Identity candidate
    ) {
        return expected.protocol() == candidate.protocol()
            && expected.keyId() == candidate.keyId()
            && Arrays.equals(expected.nonce(), candidate.nonce())
            && expected.sessionId() == candidate.sessionId()
            && expected.playerId().equals(candidate.playerId())
            && expected.serverId().equals(candidate.serverId());
    }

    private void invalidate() {
        clearAuthority();
        this.state = State.INVALID;
    }

    private void clearAuthority() {
        this.expectedNonce = null;
        this.identity = null;
        this.authority = null;
        this.signedExpiryEpochMillis = 0L;
        this.pendingRequestIds.clear();
        this.lastIssuedRequestId = 0L;
        this.lastAcceptedResultId = 0L;
        this.lastAcceptedMessageSequence = 0L;
    }

    public enum State {
        HOST_REJECTED,
        READY,
        NEGOTIATING,
        ACTIVE,
        UNAVAILABLE,
        INVALID,
        EXPIRED,
        DISCONNECTED
    }

    public record Authority(
        long sessionId,
        String serverId,
        int capabilityMask,
        int walkPresetMask,
        int flyPresetMask,
        CmiSpeedProtocol.MovementType movementType,
        double currentMultiplier,
        long expiresAtEpochMillis
    ) {
        public Authority {
            serverId = Objects.requireNonNull(serverId, "serverId");
            movementType = Objects.requireNonNull(movementType, "movementType");
        }

        public boolean supports(CmiSpeedProtocol.Preset preset) {
            Objects.requireNonNull(preset, "preset");
            int mask = this.movementType == CmiSpeedProtocol.MovementType.WALK
                ? this.walkPresetMask
                : this.flyPresetMask;
            return (mask & preset.maskBit()) != 0;
        }
    }
}
