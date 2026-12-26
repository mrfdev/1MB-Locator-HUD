package dev.mrfdev.locatorhud.bridge;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mrfdev.locatorhud.cmi.CmiSpeedProtocol;
import dev.mrfdev.locatorhud.cmi.CmiSpeedSession;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Arrays;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class BridgeProtocolCompatibilityTest {
    private static final UUID PLAYER_ID = UUID.fromString("8ef35678-dfad-490b-ab90-42af611136ce");

    @Test
    void decodesClientHelloAndRequestExactly() throws Exception {
        byte[] nonce = filled(BridgeProtocol.NONCE_BYTES, (byte) 0x2a);
        byte[] helloBytes = CmiSpeedProtocol.encode(new CmiSpeedProtocol.Hello(
                CmiSpeedProtocol.VERSION,
                nonce,
                "1.58.0-test"));
        BridgeProtocol.Hello hello = assertInstanceOf(
                BridgeProtocol.Hello.class,
                BridgeProtocol.decodeIncoming(helloBytes));
        assertArrayEquals(nonce, hello.nonce());
        assertEquals("1.58.0-test", hello.clientVersion());

        byte[] requestBytes = CmiSpeedProtocol.encode(new CmiSpeedProtocol.Request(
                CmiSpeedProtocol.VERSION,
                42L,
                7L,
                CmiSpeedProtocol.Preset.TWO_POINT_FIVE_X));
        BridgeProtocol.SpeedRequest request = assertInstanceOf(
                BridgeProtocol.SpeedRequest.class,
                BridgeProtocol.decodeIncoming(requestBytes));
        assertEquals(42L, request.sessionId());
        assertEquals(7L, request.requestId());
        assertEquals(BridgeProtocol.Preset.FAST, request.preset());
    }

    @Test
    void clientDecodesAndVerifiesBridgeSnapshotAndResult() throws Exception {
        KeyPair keyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        byte[] nonce = filled(BridgeProtocol.NONCE_BYTES, (byte) 0x51);
        BridgeProtocol.Identity identity = new BridgeProtocol.Identity(
                1,
                nonce,
                42L,
                PLAYER_ID,
                "1mb-test",
                BridgeProtocol.CAPABILITY_READ | BridgeProtocol.CAPABILITY_SET);
        BridgeProtocol.SnapshotFields snapshotFields = new BridgeProtocol.SnapshotFields(
                identity,
                1L,
                BridgeProtocol.PRESET_ONE_X | BridgeProtocol.PRESET_TWO_POINT_FIVE_X,
                BridgeProtocol.PRESET_ONE_X | BridgeProtocol.PRESET_FIVE_X,
                BridgeProtocol.MovementType.WALK,
                2.5D,
                1_800_000_000_000L);

        byte[] snapshotBytes = BridgeProtocol.encodeSnapshot(snapshotFields, keyPair.getPrivate());
        CmiSpeedProtocol.Snapshot snapshot = assertInstanceOf(
                CmiSpeedProtocol.Snapshot.class,
                CmiSpeedProtocol.decode(snapshotBytes));
        assertEquals(1, snapshot.identity().keyId());
        assertArrayEquals(nonce, snapshot.identity().nonce());
        assertEquals(42L, snapshot.identity().sessionId());
        assertEquals(PLAYER_ID, snapshot.identity().playerId());
        assertEquals("1mb-test", snapshot.identity().serverId());
        assertEquals(1L, snapshot.sequence());
        assertEquals(CmiSpeedProtocol.MovementType.WALK, snapshot.movementType());
        assertEquals(2.5D, snapshot.currentMultiplier());
        assertTrue(verify(snapshot, keyPair));

        BridgeProtocol.ResultFields resultFields = new BridgeProtocol.ResultFields(
                identity,
                2L,
                7L,
                BridgeProtocol.ResultStatus.ALREADY_ACTIVE,
                BridgeProtocol.MovementType.FLY,
                5.0D,
                snapshotFields.walkPresetMask(),
                snapshotFields.flyPresetMask(),
                1_800_000_000_000L);
        byte[] resultBytes = BridgeProtocol.encodeResult(resultFields, keyPair.getPrivate());
        CmiSpeedProtocol.Result result = assertInstanceOf(
                CmiSpeedProtocol.Result.class,
                CmiSpeedProtocol.decode(resultBytes));
        assertEquals(CmiSpeedProtocol.ResultStatus.ALREADY_ACTIVE, result.status());
        assertEquals(2L, result.sequence());
        assertEquals(CmiSpeedProtocol.MovementType.FLY, result.movementType());
        assertEquals(7L, result.requestId());
        assertEquals(5.0D, result.currentMultiplier());
        assertTrue(verify(result, keyPair));
    }

    @Test
    void clientVerifiesZeroCapabilityAndRejectsAnOlderGrantAfterRevocation() throws Exception {
        KeyPair keys = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        CmiSpeedSession client = new CmiSpeedSession(
                "1moreblock.com", PLAYER_ID, 1, keys.getPublic().getEncoded());
        byte[] request = client.beginHello(filled(BridgeProtocol.NONCE_BYTES, (byte) 7), "1.58.0");
        BridgeProtocol.Hello hello = assertInstanceOf(BridgeProtocol.Hello.class, BridgeProtocol.decodeIncoming(request));
        long expiry = System.currentTimeMillis() + 15_000L;
        BridgeProtocol.Identity granted = new BridgeProtocol.Identity(
                1, hello.nonce(), 42L, PLAYER_ID, "1mb-test",
                BridgeProtocol.CAPABILITY_READ | BridgeProtocol.CAPABILITY_SET);
        BridgeProtocol.Identity revoked = new BridgeProtocol.Identity(1, hello.nonce(), 42L, PLAYER_ID, "1mb-test", 0);
        byte[] active = BridgeProtocol.encodeSnapshot(
                new BridgeProtocol.SnapshotFields(granted, 1L, 7, 7, BridgeProtocol.MovementType.WALK, 1.0D, expiry),
                keys.getPrivate());
        assertTrue(client.acceptSnapshot(active));
        assertTrue(client.hasAuthority());

        byte[] unavailable = BridgeProtocol.encodeSnapshot(
                new BridgeProtocol.SnapshotFields(revoked, 2L, 0, 0, BridgeProtocol.MovementType.WALK, 0.0D, expiry),
                keys.getPrivate());
        assertTrue(client.acceptSnapshot(unavailable));
        assertEquals(CmiSpeedSession.State.UNAVAILABLE, client.state());
        assertFalse(client.hasAuthority());
        assertFalse(client.acceptSnapshot(active));
        assertFalse(client.hasAuthority());
    }

    @Test
    void rejectsNonPositiveSignedMessageSequences() {
        byte[] nonce = filled(BridgeProtocol.NONCE_BYTES, (byte) 0x19);
        BridgeProtocol.Identity identity = new BridgeProtocol.Identity(
                1,
                nonce,
                42L,
                PLAYER_ID,
                "1mb-test",
                BridgeProtocol.CAPABILITY_READ | BridgeProtocol.CAPABILITY_SET);

        assertThrows(
                IllegalArgumentException.class,
                () -> new BridgeProtocol.SnapshotFields(
                        identity,
                        0L,
                        BridgeProtocol.PRESET_ONE_X,
                        BridgeProtocol.PRESET_ONE_X,
                        BridgeProtocol.MovementType.WALK,
                        1.0D,
                        1_800_000_000_000L));
        assertThrows(
                IllegalArgumentException.class,
                () -> new BridgeProtocol.ResultFields(
                        identity,
                        -1L,
                        1L,
                        BridgeProtocol.ResultStatus.APPLIED,
                        BridgeProtocol.MovementType.WALK,
                        1.0D,
                        BridgeProtocol.PRESET_ONE_X,
                        BridgeProtocol.PRESET_ONE_X,
                        1_800_000_000_000L));
    }

    private static boolean verify(CmiSpeedProtocol.SignedMessage message, KeyPair keyPair)
            throws Exception {
        Signature verifier = Signature.getInstance("Ed25519");
        verifier.initVerify(keyPair.getPublic());
        verifier.update(CmiSpeedProtocol.canonicalSigningBytes(message));
        return verifier.verify(message.signature());
    }

    private static byte[] filled(int length, byte value) {
        byte[] result = new byte[length];
        Arrays.fill(result, value);
        return result;
    }
}
