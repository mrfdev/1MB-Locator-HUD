package dev.mrfdev.locatorhud.cmi;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class CmiSpeedProtocolTest {
    private static final UUID PLAYER_ID = UUID.fromString("d0e5e98a-51e6-4a39-8b42-14fb24dfb054");

    @Test
    void roundTripsEveryMessageUsingTheDeclaredWireOrder() throws Exception {
        byte[] nonce = filled(CmiSpeedProtocol.NONCE_BYTES, (byte) 0x2a);
        CmiSpeedProtocol.Identity identity = identity(nonce);
        CmiSpeedProtocol.Message[] messages = {
            new CmiSpeedProtocol.Hello(CmiSpeedProtocol.VERSION, nonce, "1.55.0-test"),
            new CmiSpeedProtocol.Snapshot(
                identity,
                1L,
                CmiSpeedProtocol.KNOWN_PRESET_MASK,
                CmiSpeedProtocol.PRESET_ONE_X,
                CmiSpeedProtocol.MovementType.WALK,
                2.5D,
                1_800_000_000_000L,
                filled(CmiSpeedProtocol.SIGNATURE_BYTES, (byte) 0x31)
            ),
            new CmiSpeedProtocol.Request(
                CmiSpeedProtocol.VERSION,
                identity.sessionId(),
                7L,
                CmiSpeedProtocol.Preset.TWO_POINT_FIVE_X
            ),
            new CmiSpeedProtocol.Result(
                identity,
                2L,
                7L,
                CmiSpeedProtocol.ResultStatus.APPLIED,
                CmiSpeedProtocol.MovementType.FLY,
                2.5D,
                CmiSpeedProtocol.KNOWN_PRESET_MASK,
                CmiSpeedProtocol.KNOWN_PRESET_MASK,
                1_800_000_000_000L,
                filled(CmiSpeedProtocol.SIGNATURE_BYTES, (byte) 0x72)
            )
        };

        for (CmiSpeedProtocol.Message message : messages) {
            byte[] encoded = CmiSpeedProtocol.encode(message);
            CmiSpeedProtocol.Message decoded = CmiSpeedProtocol.decode(encoded);

            assertEquals(message.getClass(), decoded.getClass());
            assertArrayEquals(encoded, CmiSpeedProtocol.encode(decoded));
        }
    }

    @Test
    void signingBytesBindTheMessageTypeAndExcludeOnlyTheSignature() throws Exception {
        CmiSpeedProtocol.Identity identity = identity(filled(32, (byte) 3));
        CmiSpeedProtocol.Snapshot first = new CmiSpeedProtocol.Snapshot(
            identity,
            1L,
            1,
            2,
            CmiSpeedProtocol.MovementType.WALK,
            1.0D,
            2_000L,
            filled(64, (byte) 1)
        );
        CmiSpeedProtocol.Snapshot second = new CmiSpeedProtocol.Snapshot(
            identity,
            1L,
            1,
            2,
            CmiSpeedProtocol.MovementType.WALK,
            1.0D,
            2_000L,
            filled(64, (byte) 2)
        );
        CmiSpeedProtocol.Snapshot nextSequence = new CmiSpeedProtocol.Snapshot(
            identity,
            2L,
            1,
            2,
            CmiSpeedProtocol.MovementType.WALK,
            1.0D,
            2_000L,
            filled(64, (byte) 1)
        );
        CmiSpeedProtocol.Result result = new CmiSpeedProtocol.Result(
            identity,
            2L,
            1L,
            CmiSpeedProtocol.ResultStatus.APPLIED,
            CmiSpeedProtocol.MovementType.WALK,
            1.0D,
            1,
            2,
            2_000L,
            filled(64, (byte) 1)
        );

        byte[] firstCanonical = CmiSpeedProtocol.canonicalSigningBytes(first);
        assertArrayEquals(firstCanonical, CmiSpeedProtocol.canonicalSigningBytes(second));
        assertFalse(Arrays.equals(
            firstCanonical,
            CmiSpeedProtocol.canonicalSigningBytes(nextSequence)
        ));
        assertEquals(
            CmiSpeedProtocol.DOMAIN_SEPARATOR,
            new String(
                firstCanonical,
                0,
                CmiSpeedProtocol.DOMAIN_SEPARATOR.length(),
                StandardCharsets.US_ASCII
            )
        );
        assertEquals(
            CmiSpeedProtocol.SNAPSHOT_MESSAGE,
            Byte.toUnsignedInt(firstCanonical[CmiSpeedProtocol.DOMAIN_SEPARATOR.length()])
        );
        assertFalse(Arrays.equals(
            firstCanonical,
            CmiSpeedProtocol.canonicalSigningBytes(result)
        ));
    }

    @Test
    void rejectsUnknownMasksEnumsNonFiniteValuesAndWrongFixedLengths() {
        byte[] nonce = filled(32, (byte) 4);

        assertThrows(
            IllegalArgumentException.class,
            () -> new CmiSpeedProtocol.Identity(
                1,
                1,
                nonce,
                9L,
                PLAYER_ID,
                "1mb-primary",
                1 << 20
            )
        );
        assertThrows(
            IllegalArgumentException.class,
            () -> new CmiSpeedProtocol.Snapshot(
                identity(nonce),
                1L,
                1,
                2,
                CmiSpeedProtocol.MovementType.WALK,
                Double.NaN,
                100L,
                filled(64, (byte) 0)
            )
        );
        assertThrows(
            IllegalArgumentException.class,
            () -> new CmiSpeedProtocol.Hello(1, new byte[31], "version")
        );
        assertThrows(
            IllegalArgumentException.class,
            () -> new CmiSpeedProtocol.Snapshot(
                identity(nonce),
                1L,
                1,
                2,
                CmiSpeedProtocol.MovementType.WALK,
                1.0D,
                100L,
                new byte[63]
            )
        );
        assertThrows(
            IllegalArgumentException.class,
            () -> new CmiSpeedProtocol.Hello(1, nonce, "x".repeat(65))
        );
        assertThrows(
            IllegalArgumentException.class,
            () -> new CmiSpeedProtocol.Snapshot(
                identity(nonce),
                0L,
                1,
                2,
                CmiSpeedProtocol.MovementType.WALK,
                1.0D,
                100L,
                filled(64, (byte) 0)
            )
        );
    }

    @Test
    void rejectsTrailingBytesUnknownTypesVersionsEnumsAndMalformedUtf8() throws Exception {
        CmiSpeedProtocol.Hello hello = new CmiSpeedProtocol.Hello(
            1,
            filled(32, (byte) 5),
            "client"
        );
        byte[] withTrailing = Arrays.copyOf(
            CmiSpeedProtocol.encode(hello),
            CmiSpeedProtocol.encode(hello).length + 1
        );
        assertThrows(
            CmiSpeedProtocol.ProtocolException.class,
            () -> CmiSpeedProtocol.decode(withTrailing)
        );
        assertThrows(
            CmiSpeedProtocol.ProtocolException.class,
            () -> CmiSpeedProtocol.decode(new byte[] {(byte) 99})
        );

        byte[] wrongVersion = CmiSpeedProtocol.encode(hello);
        wrongVersion[4] = 2;
        assertThrows(
            CmiSpeedProtocol.ProtocolException.class,
            () -> CmiSpeedProtocol.decode(wrongVersion)
        );

        byte[] request = CmiSpeedProtocol.encode(new CmiSpeedProtocol.Request(
            1,
            2L,
            3L,
            CmiSpeedProtocol.Preset.ONE_X
        ));
        request[request.length - 1] = (byte) 99;
        assertThrows(
            CmiSpeedProtocol.ProtocolException.class,
            () -> CmiSpeedProtocol.decode(request)
        );

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream output = new DataOutputStream(bytes);
        output.writeByte(CmiSpeedProtocol.HELLO_MESSAGE);
        output.writeInt(CmiSpeedProtocol.VERSION);
        output.write(new byte[32]);
        output.writeShort(1);
        output.writeByte(0x80);
        assertThrows(
            CmiSpeedProtocol.ProtocolException.class,
            () -> CmiSpeedProtocol.decode(bytes.toByteArray())
        );
    }

    @Test
    void exposesTypedDecodedMessages() throws Exception {
        CmiSpeedProtocol.Request request = assertInstanceOf(
            CmiSpeedProtocol.Request.class,
            CmiSpeedProtocol.decode(CmiSpeedProtocol.encode(new CmiSpeedProtocol.Request(
                1,
                4L,
                5L,
                CmiSpeedProtocol.Preset.FIVE_X
            )))
        );

        assertEquals(5L, request.requestId());
        assertEquals(CmiSpeedProtocol.Preset.FIVE_X, request.preset());
    }

    @Test
    void roundTripsAlreadyActiveWithoutClaimingACommandWasApplied() throws Exception {
        CmiSpeedProtocol.Result result = new CmiSpeedProtocol.Result(
            identity(filled(32, (byte) 6)),
            1L,
            8L,
            CmiSpeedProtocol.ResultStatus.ALREADY_ACTIVE,
            CmiSpeedProtocol.MovementType.WALK,
            2.5D,
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            1_800_000_000_000L,
            filled(CmiSpeedProtocol.SIGNATURE_BYTES, (byte) 7)
        );

        CmiSpeedProtocol.Result decoded = assertInstanceOf(
            CmiSpeedProtocol.Result.class,
            CmiSpeedProtocol.decode(CmiSpeedProtocol.encode(result))
        );

        assertEquals(CmiSpeedProtocol.ResultStatus.ALREADY_ACTIVE, decoded.status());
    }

    private static CmiSpeedProtocol.Identity identity(byte[] nonce) {
        return new CmiSpeedProtocol.Identity(
            CmiSpeedProtocol.VERSION,
            7,
            nonce,
            42L,
            PLAYER_ID,
            "1mb-primary",
            CmiSpeedProtocol.CAPABILITY_READ | CmiSpeedProtocol.CAPABILITY_SET
        );
    }

    private static byte[] filled(int length, byte value) {
        byte[] result = new byte[length];
        Arrays.fill(result, value);
        return result;
    }
}
