package dev.mrfdev.locatorhud.cmi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Signature;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class CmiSpeedSessionTest {
    private static final int KEY_ID = 12;
    private static final UUID PLAYER_ID = UUID.fromString("836a06c5-b266-49b6-b86f-5f035403abfb");
    private static final byte[] NONCE = filled(32, (byte) 0x45);

    private KeyPair keyPair;
    private AtomicLong clock;

    @BeforeEach
    void setUp() throws Exception {
        this.keyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        this.clock = new AtomicLong(1_000_000L);
    }

    @Test
    void hostGatePreventsNegotiationBeforeAnyPayloadCanBeCreated() {
        CmiSpeedSession session = session("play.1moreblock.com");

        assertEquals(CmiSpeedSession.State.HOST_REJECTED, session.state());
        assertThrows(
            IllegalStateException.class,
            () -> session.beginHello(NONCE, "test-client")
        );
        assertFalse(session.hasAuthority());
    }

    @Test
    void establishesAuthorityAndAcceptsOnlyBoundMonotonicResults() throws Exception {
        CmiSpeedSession session = negotiatedSession();
        CmiSpeedProtocol.Identity identity = identity(NONCE, PLAYER_ID, 91L);
        CmiSpeedProtocol.Snapshot snapshot = signedSnapshot(
            identity,
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            CmiSpeedProtocol.PRESET_ONE_X | CmiSpeedProtocol.PRESET_TWO_POINT_FIVE_X,
            CmiSpeedProtocol.MovementType.WALK,
            1.0D,
            this.clock.get() + 10_000L
        );

        assertTrue(session.acceptSnapshot(CmiSpeedProtocol.encode(snapshot)));
        assertEquals(CmiSpeedSession.State.ACTIVE, session.state());
        assertTrue(session.hasAuthority());
        assertEquals(1.0D, session.authority().orElseThrow().currentMultiplier());

        CmiSpeedProtocol.Request request = assertInstanceOf(
            CmiSpeedProtocol.Request.class,
            CmiSpeedProtocol.decode(session.createRequest(
                1L,
                CmiSpeedProtocol.Preset.TWO_POINT_FIVE_X
            ))
        );
        assertEquals(91L, request.sessionId());
        assertEquals(1L, request.requestId());

        CmiSpeedProtocol.Result result = signedResult(
            identity,
            1L,
            CmiSpeedProtocol.ResultStatus.APPLIED,
            CmiSpeedProtocol.MovementType.WALK,
            2.5D,
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            CmiSpeedProtocol.PRESET_ONE_X | CmiSpeedProtocol.PRESET_TWO_POINT_FIVE_X,
            this.clock.get() + 20_000L
        );
        Optional<CmiSpeedProtocol.Result> accepted = session.acceptResult(
            CmiSpeedProtocol.encode(result)
        );

        assertEquals(CmiSpeedProtocol.ResultStatus.APPLIED, accepted.orElseThrow().status());
        assertEquals(2.5D, session.authority().orElseThrow().currentMultiplier());
        assertTrue(session.hasAuthority());
    }

    @Test
    void invalidSignatureClearsPreviouslyNegotiatedAuthority() throws Exception {
        CmiSpeedSession session = activeSession();
        byte[] payload = CmiSpeedProtocol.encode(signedSnapshot(
            identity(NONCE, PLAYER_ID, 91L),
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            CmiSpeedProtocol.MovementType.WALK,
            1.0D,
            this.clock.get() + 10_000L
        ));
        payload[payload.length - 1] ^= 1;

        assertFalse(session.acceptSnapshot(payload));
        assertEquals(CmiSpeedSession.State.INVALID, session.state());
        assertFalse(session.hasAuthority());
        assertTrue(session.authority().isEmpty());
    }

    @Test
    void rejectsWrongPinnedKeyIdAndWrongSigningKey() throws Exception {
        CmiSpeedSession wrongKeyId = negotiatedSession();
        CmiSpeedProtocol.Identity wrongIdentity = new CmiSpeedProtocol.Identity(
            CmiSpeedProtocol.VERSION,
            KEY_ID + 1,
            NONCE,
            91L,
            PLAYER_ID,
            "1mb-primary",
            CmiSpeedProtocol.CAPABILITY_READ | CmiSpeedProtocol.CAPABILITY_SET
        );

        assertFalse(wrongKeyId.acceptSnapshot(CmiSpeedProtocol.encode(signedSnapshot(
            wrongIdentity,
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            CmiSpeedProtocol.MovementType.WALK,
            1.0D,
            this.clock.get() + 10_000L
        ))));
        assertEquals(CmiSpeedSession.State.INVALID, wrongKeyId.state());
        assertFalse(wrongKeyId.hasAuthority());

        CmiSpeedSession wrongSigner = negotiatedSession();
        KeyPair untrustedKeyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        CmiSpeedProtocol.Snapshot unsigned = unsignedSnapshot(
            identity(NONCE, PLAYER_ID, 91L),
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            CmiSpeedProtocol.MovementType.WALK,
            1.0D,
            this.clock.get() + 10_000L
        );
        CmiSpeedProtocol.Snapshot forged = new CmiSpeedProtocol.Snapshot(
            unsigned.identity(),
            unsigned.sequence(),
            unsigned.walkPresetMask(),
            unsigned.flyPresetMask(),
            unsigned.movementType(),
            unsigned.currentMultiplier(),
            unsigned.expiresAtEpochMillis(),
            sign(untrustedKeyPair.getPrivate(), unsigned)
        );

        assertFalse(wrongSigner.acceptSnapshot(CmiSpeedProtocol.encode(forged)));
        assertEquals(CmiSpeedSession.State.INVALID, wrongSigner.state());
        assertFalse(wrongSigner.hasAuthority());
    }

    @Test
    void noncePlayerSessionExpiryAndRequestAreAllBound() throws Exception {
        assertSnapshotRejected(identity(filled(32, (byte) 1), PLAYER_ID, 91L), 10_000L);
        assertSnapshotRejected(
            identity(NONCE, UUID.fromString("207dbf9f-a15a-480f-a26e-f14f0dce2d50"), 91L),
            10_000L
        );
        assertSnapshotRejected(identity(NONCE, PLAYER_ID, 91L), -1L);
        assertSnapshotRejected(
            identity(NONCE, PLAYER_ID, 91L),
            CmiSpeedSession.MAX_AUTHORITY_LIFETIME_MILLIS + 1L
        );

        CmiSpeedSession wrongSession = activeSession();
        wrongSession.createRequest(1L, CmiSpeedProtocol.Preset.ONE_X);
        CmiSpeedProtocol.Result result = signedResult(
            identity(NONCE, PLAYER_ID, 92L),
            1L,
            CmiSpeedProtocol.ResultStatus.APPLIED,
            CmiSpeedProtocol.MovementType.WALK,
            1.0D,
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            this.clock.get() + 10_000L
        );
        assertTrue(wrongSession.acceptResult(CmiSpeedProtocol.encode(result)).isEmpty());
        assertEquals(CmiSpeedSession.State.INVALID, wrongSession.state());

        CmiSpeedSession unissuedRequest = activeSession();
        CmiSpeedProtocol.Result unissued = signedResult(
            identity(NONCE, PLAYER_ID, 91L),
            99L,
            CmiSpeedProtocol.ResultStatus.APPLIED,
            CmiSpeedProtocol.MovementType.WALK,
            1.0D,
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            this.clock.get() + 10_000L
        );
        assertTrue(unissuedRequest.acceptResult(CmiSpeedProtocol.encode(unissued)).isEmpty());
        assertEquals(CmiSpeedSession.State.INVALID, unissuedRequest.state());
    }

    @Test
    void rejectsReplayAndNonIncreasingLocalRequestIds() throws Exception {
        CmiSpeedSession session = activeSession();
        session.createRequest(4L, CmiSpeedProtocol.Preset.ONE_X);
        assertThrows(
            IllegalArgumentException.class,
            () -> session.createRequest(4L, CmiSpeedProtocol.Preset.ONE_X)
        );
        assertThrows(
            IllegalArgumentException.class,
            () -> session.createRequest(3L, CmiSpeedProtocol.Preset.ONE_X)
        );

        CmiSpeedProtocol.Result result = signedResult(
            identity(NONCE, PLAYER_ID, 91L),
            4L,
            CmiSpeedProtocol.ResultStatus.APPLIED,
            CmiSpeedProtocol.MovementType.WALK,
            1.0D,
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            this.clock.get() + 10_000L
        );
        byte[] payload = CmiSpeedProtocol.encode(result);
        assertTrue(session.acceptResult(payload).isPresent());
        assertTrue(session.acceptResult(payload).isEmpty());
        assertEquals(CmiSpeedSession.State.INVALID, session.state());
    }

    @Test
    void rejectsReplayAndRollbackAcrossAllSignedMessageTypes() throws Exception {
        CmiSpeedSession replayedSnapshot = negotiatedSession();
        CmiSpeedProtocol.Identity identity = identity(NONCE, PLAYER_ID, 91L);
        CmiSpeedProtocol.Snapshot sequenceFive = signedSnapshot(
            identity,
            5L,
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            CmiSpeedProtocol.MovementType.WALK,
            1.0D,
            this.clock.get() + 10_000L
        );
        byte[] sequenceFivePayload = CmiSpeedProtocol.encode(sequenceFive);

        assertTrue(replayedSnapshot.acceptSnapshot(sequenceFivePayload));
        assertFalse(replayedSnapshot.acceptSnapshot(sequenceFivePayload));
        assertEquals(CmiSpeedSession.State.INVALID, replayedSnapshot.state());
        assertFalse(replayedSnapshot.hasAuthority());

        CmiSpeedSession rollbackAfterResult = activeSession();
        rollbackAfterResult.createRequest(1L, CmiSpeedProtocol.Preset.ONE_X);
        CmiSpeedProtocol.Result sequenceThree = signedResult(
            identity,
            3L,
            1L,
            CmiSpeedProtocol.ResultStatus.APPLIED,
            CmiSpeedProtocol.MovementType.WALK,
            1.0D,
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            this.clock.get() + 10_000L
        );
        assertTrue(rollbackAfterResult.acceptResult(CmiSpeedProtocol.encode(sequenceThree)).isPresent());

        CmiSpeedProtocol.Snapshot rolledBackHeartbeat = signedSnapshot(
            identity,
            2L,
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            CmiSpeedProtocol.MovementType.WALK,
            1.0D,
            this.clock.get() + 10_000L
        );
        assertFalse(rollbackAfterResult.acceptSnapshot(CmiSpeedProtocol.encode(rolledBackHeartbeat)));
        assertEquals(CmiSpeedSession.State.INVALID, rollbackAfterResult.state());
        assertFalse(rollbackAfterResult.hasAuthority());
    }

    @Test
    void negativeSignedResultsReturnFeedbackButRetireAuthorityUntilANewerSnapshot() throws Exception {
        for (CmiSpeedProtocol.ResultStatus status : new CmiSpeedProtocol.ResultStatus[] {
            CmiSpeedProtocol.ResultStatus.DENIED,
            CmiSpeedProtocol.ResultStatus.UNAVAILABLE,
            CmiSpeedProtocol.ResultStatus.FAILED
        }) {
            CmiSpeedSession session = activeSession();
            CmiSpeedProtocol.Identity identity = identity(NONCE, PLAYER_ID, 91L);
            session.createRequest(1L, CmiSpeedProtocol.Preset.ONE_X);
            CmiSpeedProtocol.Result negative = signedResult(
                identity,
                2L,
                1L,
                status,
                CmiSpeedProtocol.MovementType.WALK,
                1.0D,
                CmiSpeedProtocol.KNOWN_PRESET_MASK,
                CmiSpeedProtocol.KNOWN_PRESET_MASK,
                this.clock.get() + 10_000L
            );

            Optional<CmiSpeedProtocol.Result> feedback = session.acceptResult(
                CmiSpeedProtocol.encode(negative)
            );
            assertEquals(status, feedback.orElseThrow().status());
            assertEquals(CmiSpeedSession.State.UNAVAILABLE, session.state());
            assertFalse(session.hasAuthority());
            assertTrue(session.authority().isEmpty());
            assertThrows(
                IllegalStateException.class,
                () -> session.createRequest(2L, CmiSpeedProtocol.Preset.ONE_X)
            );

            CmiSpeedProtocol.Snapshot freshGrant = signedSnapshot(
                identity,
                3L,
                CmiSpeedProtocol.KNOWN_PRESET_MASK,
                CmiSpeedProtocol.KNOWN_PRESET_MASK,
                CmiSpeedProtocol.MovementType.WALK,
                1.0D,
                this.clock.get() + 10_000L
            );
            assertTrue(session.acceptSnapshot(CmiSpeedProtocol.encode(freshGrant)));
            assertEquals(CmiSpeedSession.State.ACTIVE, session.state());
            assertTrue(session.hasAuthority());
        }
    }

    @Test
    void outOfOrderResultInvalidatesWithoutApplyingNewerAuthority() throws Exception {
        CmiSpeedSession session = activeSession();
        session.createRequest(1L, CmiSpeedProtocol.Preset.ONE_X);
        session.createRequest(2L, CmiSpeedProtocol.Preset.TWO_POINT_FIVE_X);
        CmiSpeedProtocol.Result result = signedResult(
            identity(NONCE, PLAYER_ID, 91L),
            2L,
            CmiSpeedProtocol.ResultStatus.APPLIED,
            CmiSpeedProtocol.MovementType.WALK,
            2.5D,
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            this.clock.get() + 10_000L
        );

        assertTrue(session.acceptResult(CmiSpeedProtocol.encode(result)).isEmpty());
        assertEquals(CmiSpeedSession.State.INVALID, session.state());
        assertFalse(session.hasAuthority());
        assertTrue(session.authority().isEmpty());
    }

    @Test
    void unsupportedCapabilityMaskInvalidatesAtTheCodecBoundary() throws Exception {
        CmiSpeedSession session = activeSession();
        byte[] payload = CmiSpeedProtocol.encode(signedSnapshot(
            identity(NONCE, PLAYER_ID, 91L),
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            CmiSpeedProtocol.MovementType.WALK,
            1.0D,
            this.clock.get() + 10_000L
        ));
        int capabilityOffset = 1 + Integer.BYTES + Integer.BYTES + 32
            + Long.BYTES + Long.BYTES + Long.BYTES
            + Short.BYTES + "1mb-primary".length();
        payload[capabilityOffset] |= 0x40;

        assertFalse(session.acceptSnapshot(payload));
        assertEquals(CmiSpeedSession.State.INVALID, session.state());
        assertFalse(session.hasAuthority());
        assertTrue(session.authority().isEmpty());
    }

    @Test
    void unavailableSignedSnapshotNeverCreatesAuthority() throws Exception {
        CmiSpeedSession session = negotiatedSession();
        CmiSpeedProtocol.Identity unavailableIdentity = new CmiSpeedProtocol.Identity(
            1,
            KEY_ID,
            NONCE,
            93L,
            PLAYER_ID,
            "1mb-primary",
            0
        );
        CmiSpeedProtocol.Snapshot snapshot = signedSnapshot(
            unavailableIdentity,
            0,
            0,
            CmiSpeedProtocol.MovementType.WALK,
            1.0D,
            this.clock.get() + 10_000L
        );

        assertTrue(session.acceptSnapshot(CmiSpeedProtocol.encode(snapshot)));
        assertEquals(CmiSpeedSession.State.UNAVAILABLE, session.state());
        assertFalse(session.hasAuthority());
        assertTrue(session.authority().isEmpty());
    }

    @Test
    void expiryAndDisconnectEraseEveryAuthoritativeField() throws Exception {
        CmiSpeedSession session = activeSession();
        this.clock.addAndGet(10_001L);

        assertFalse(session.expireIfNeeded());
        assertEquals(CmiSpeedSession.State.EXPIRED, session.state());
        assertTrue(session.authority().isEmpty());

        CmiSpeedSession disconnected = activeSession();
        disconnected.disconnect();
        assertEquals(CmiSpeedSession.State.DISCONNECTED, disconnected.state());
        assertFalse(disconnected.hasAuthority());
    }

    @Test
    void malformedPayloadInvalidatesInsteadOfFallingBackToStaleState() throws Exception {
        CmiSpeedSession session = activeSession();

        assertFalse(session.acceptSnapshot(new byte[] {2, 0, 0}));
        assertEquals(CmiSpeedSession.State.INVALID, session.state());
        assertTrue(session.authority().isEmpty());
    }

    private CmiSpeedSession negotiatedSession() throws Exception {
        CmiSpeedSession session = session("1MOREBLOCK.COM.:25565");
        CmiSpeedProtocol.Hello hello = assertInstanceOf(
            CmiSpeedProtocol.Hello.class,
            CmiSpeedProtocol.decode(session.beginHello(NONCE, "1.55.0-test"))
        );
        assertTrue(Arrays.equals(NONCE, hello.nonce()));
        return session;
    }

    private CmiSpeedSession activeSession() throws Exception {
        CmiSpeedSession session = negotiatedSession();
        CmiSpeedProtocol.Snapshot snapshot = signedSnapshot(
            identity(NONCE, PLAYER_ID, 91L),
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            CmiSpeedProtocol.MovementType.WALK,
            1.0D,
            this.clock.get() + 10_000L
        );
        assertTrue(session.acceptSnapshot(CmiSpeedProtocol.encode(snapshot)));
        return session;
    }

    private CmiSpeedSession session(String originalEntry) {
        return new CmiSpeedSession(
            originalEntry,
            PLAYER_ID,
            new Ed25519SnapshotVerifier(KEY_ID, this.keyPair.getPublic().getEncoded()),
            this.clock::get
        );
    }

    private void assertSnapshotRejected(CmiSpeedProtocol.Identity identity, long lifetime)
        throws Exception {
        CmiSpeedSession session = negotiatedSession();
        CmiSpeedProtocol.Snapshot snapshot = signedSnapshot(
            identity,
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            CmiSpeedProtocol.MovementType.WALK,
            1.0D,
            this.clock.get() + lifetime
        );

        assertFalse(session.acceptSnapshot(CmiSpeedProtocol.encode(snapshot)));
        assertEquals(CmiSpeedSession.State.INVALID, session.state());
        assertFalse(session.hasAuthority());
    }

    private static CmiSpeedProtocol.Identity identity(
        byte[] nonce,
        UUID playerId,
        long sessionId
    ) {
        return new CmiSpeedProtocol.Identity(
            1,
            KEY_ID,
            nonce,
            sessionId,
            playerId,
            "1mb-primary",
            CmiSpeedProtocol.CAPABILITY_READ | CmiSpeedProtocol.CAPABILITY_SET
        );
    }

    private CmiSpeedProtocol.Snapshot signedSnapshot(
        CmiSpeedProtocol.Identity identity,
        int walkMask,
        int flyMask,
        CmiSpeedProtocol.MovementType movementType,
        double multiplier,
        long expiresAt
    ) throws Exception {
        return signedSnapshot(
            identity,
            1L,
            walkMask,
            flyMask,
            movementType,
            multiplier,
            expiresAt
        );
    }

    private CmiSpeedProtocol.Snapshot signedSnapshot(
        CmiSpeedProtocol.Identity identity,
        long sequence,
        int walkMask,
        int flyMask,
        CmiSpeedProtocol.MovementType movementType,
        double multiplier,
        long expiresAt
    ) throws Exception {
        CmiSpeedProtocol.Snapshot unsigned = unsignedSnapshot(
            identity,
            sequence,
            walkMask,
            flyMask,
            movementType,
            multiplier,
            expiresAt
        );
        return new CmiSpeedProtocol.Snapshot(
            identity,
            sequence,
            walkMask,
            flyMask,
            movementType,
            multiplier,
            expiresAt,
            sign(this.keyPair.getPrivate(), unsigned)
        );
    }

    private static CmiSpeedProtocol.Snapshot unsignedSnapshot(
        CmiSpeedProtocol.Identity identity,
        int walkMask,
        int flyMask,
        CmiSpeedProtocol.MovementType movementType,
        double multiplier,
        long expiresAt
    ) {
        return unsignedSnapshot(
            identity,
            1L,
            walkMask,
            flyMask,
            movementType,
            multiplier,
            expiresAt
        );
    }

    private static CmiSpeedProtocol.Snapshot unsignedSnapshot(
        CmiSpeedProtocol.Identity identity,
        long sequence,
        int walkMask,
        int flyMask,
        CmiSpeedProtocol.MovementType movementType,
        double multiplier,
        long expiresAt
    ) {
        return new CmiSpeedProtocol.Snapshot(
            identity,
            sequence,
            walkMask,
            flyMask,
            movementType,
            multiplier,
            expiresAt,
            new byte[64]
        );
    }

    private CmiSpeedProtocol.Result signedResult(
        CmiSpeedProtocol.Identity identity,
        long requestId,
        CmiSpeedProtocol.ResultStatus status,
        CmiSpeedProtocol.MovementType movementType,
        double multiplier,
        int walkMask,
        int flyMask,
        long expiresAt
    ) throws Exception {
        return signedResult(
            identity,
            2L,
            requestId,
            status,
            movementType,
            multiplier,
            walkMask,
            flyMask,
            expiresAt
        );
    }

    private CmiSpeedProtocol.Result signedResult(
        CmiSpeedProtocol.Identity identity,
        long sequence,
        long requestId,
        CmiSpeedProtocol.ResultStatus status,
        CmiSpeedProtocol.MovementType movementType,
        double multiplier,
        int walkMask,
        int flyMask,
        long expiresAt
    ) throws Exception {
        CmiSpeedProtocol.Result unsigned = new CmiSpeedProtocol.Result(
            identity,
            sequence,
            requestId,
            status,
            movementType,
            multiplier,
            walkMask,
            flyMask,
            expiresAt,
            new byte[64]
        );
        return new CmiSpeedProtocol.Result(
            identity,
            sequence,
            requestId,
            status,
            movementType,
            multiplier,
            walkMask,
            flyMask,
            expiresAt,
            sign(this.keyPair.getPrivate(), unsigned)
        );
    }

    private static byte[] sign(PrivateKey privateKey, CmiSpeedProtocol.SignedMessage message)
        throws Exception {
        Signature signer = Signature.getInstance("Ed25519");
        signer.initSign(privateKey);
        signer.update(CmiSpeedProtocol.canonicalSigningBytes(message));
        return signer.sign();
    }

    private static byte[] filled(int length, byte value) {
        byte[] result = new byte[length];
        Arrays.fill(result, value);
        return result;
    }
}
