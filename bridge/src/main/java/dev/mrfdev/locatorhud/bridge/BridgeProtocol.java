package dev.mrfdev.locatorhud.bridge;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.PrivateKey;
import java.security.Signature;
import java.util.Objects;
import java.util.UUID;

/** Server-side implementation of Locator HUD's dependency-free CMI speed wire protocol. */
final class BridgeProtocol {
    static final String CHANNEL = "locatorhud:cmi_speed";
    static final String DOMAIN_SEPARATOR = "LOCATORHUD-CMI-SPEED-V1";
    static final int VERSION = 1;

    static final int NONCE_BYTES = 32;
    static final int SIGNATURE_BYTES = 64;
    static final int MAX_UTF8_BYTES = 64;
    static final int MAX_PAYLOAD_BYTES = 512;

    static final int CAPABILITY_READ = 1;
    static final int CAPABILITY_SET = 1 << 1;
    static final int PRESET_ONE_X = 1;
    static final int PRESET_TWO_POINT_FIVE_X = 1 << 1;
    static final int PRESET_FIVE_X = 1 << 2;

    private static final int HELLO_MESSAGE = 1;
    private static final int SNAPSHOT_MESSAGE = 2;
    private static final int REQUEST_MESSAGE = 3;
    private static final int RESULT_MESSAGE = 4;
    private static final byte[] DOMAIN_BYTES = DOMAIN_SEPARATOR.getBytes(StandardCharsets.US_ASCII);

    private BridgeProtocol() {
    }

    static IncomingMessage decodeIncoming(byte[] payload) throws ProtocolException {
        if (payload == null || payload.length == 0 || payload.length > MAX_PAYLOAD_BYTES) {
            throw new ProtocolException("Payload length is outside the allowed range");
        }
        try {
            DataInputStream input = new DataInputStream(new ByteArrayInputStream(payload));
            IncomingMessage message = switch (input.readUnsignedByte()) {
                case HELLO_MESSAGE -> readHello(input);
                case REQUEST_MESSAGE -> readRequest(input);
                default -> throw new ProtocolException("Unexpected client message type");
            };
            if (input.available() != 0) {
                throw new ProtocolException("Trailing payload bytes are not allowed");
            }
            return message;
        } catch (EOFException exception) {
            throw new ProtocolException("Payload ended early", exception);
        } catch (IllegalArgumentException exception) {
            throw new ProtocolException("Payload field is invalid", exception);
        } catch (IOException exception) {
            throw new ProtocolException("Could not decode payload", exception);
        }
    }

    static byte[] encodeSnapshot(SnapshotFields snapshot, PrivateKey privateKey) {
        try {
            ByteArrayOutputStream fields = new ByteArrayOutputStream(192);
            try (DataOutputStream output = new DataOutputStream(fields)) {
                writeSnapshotFields(output, snapshot);
            }
            return encodeSigned(SNAPSHOT_MESSAGE, fields.toByteArray(), privateKey);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not encode a signed snapshot", exception);
        }
    }

    static byte[] encodeResult(ResultFields result, PrivateKey privateKey) {
        try {
            ByteArrayOutputStream fields = new ByteArrayOutputStream(192);
            try (DataOutputStream output = new DataOutputStream(fields)) {
                writeResultFields(output, result);
            }
            return encodeSigned(RESULT_MESSAGE, fields.toByteArray(), privateKey);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not encode a signed result", exception);
        }
    }

    private static Hello readHello(DataInputStream input) throws IOException, ProtocolException {
        int protocol = input.readInt();
        requireVersion(protocol);
        return new Hello(readExact(input, NONCE_BYTES), readText(input));
    }

    private static SpeedRequest readRequest(DataInputStream input) throws IOException, ProtocolException {
        int protocol = input.readInt();
        requireVersion(protocol);
        long sessionId = input.readLong();
        long requestId = input.readLong();
        if (sessionId == 0L || requestId <= 0L) {
            throw new ProtocolException("Invalid session or request ID");
        }
        return new SpeedRequest(sessionId, requestId, Preset.fromWireCode(input.readUnsignedByte()));
    }

    private static byte[] encodeSigned(int messageType, byte[] fields, PrivateKey privateKey) {
        try {
            ByteArrayOutputStream canonical = new ByteArrayOutputStream(
                    DOMAIN_BYTES.length + 1 + fields.length);
            canonical.writeBytes(DOMAIN_BYTES);
            canonical.write(messageType);
            canonical.writeBytes(fields);

            Signature signer = Signature.getInstance("Ed25519");
            signer.initSign(privateKey);
            signer.update(canonical.toByteArray());
            byte[] signature = signer.sign();
            if (signature.length != SIGNATURE_BYTES) {
                throw new IllegalStateException("Ed25519 provider returned an unexpected signature length");
            }

            ByteArrayOutputStream wire = new ByteArrayOutputStream(1 + fields.length + signature.length);
            wire.write(messageType);
            wire.writeBytes(fields);
            wire.writeBytes(signature);
            byte[] encoded = wire.toByteArray();
            if (encoded.length > MAX_PAYLOAD_BYTES) {
                throw new IllegalStateException("Encoded protocol message exceeds the bridge limit");
            }
            return encoded;
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Could not sign a bridge message", exception);
        }
    }

    private static void writeSnapshotFields(DataOutputStream output, SnapshotFields snapshot)
            throws IOException {
        writeIdentity(output, snapshot.identity());
        output.writeLong(snapshot.sequence());
        output.writeInt(snapshot.walkPresetMask());
        output.writeInt(snapshot.flyPresetMask());
        output.writeByte(snapshot.movementType().wireCode());
        output.writeDouble(snapshot.currentMultiplier());
        output.writeLong(snapshot.expiresAtEpochMillis());
    }

    private static void writeResultFields(DataOutputStream output, ResultFields result)
            throws IOException {
        writeIdentity(output, result.identity());
        output.writeLong(result.sequence());
        output.writeLong(result.requestId());
        output.writeByte(result.status().wireCode());
        output.writeByte(result.movementType().wireCode());
        output.writeDouble(result.currentMultiplier());
        output.writeInt(result.walkPresetMask());
        output.writeInt(result.flyPresetMask());
        output.writeLong(result.expiresAtEpochMillis());
    }

    private static void writeIdentity(DataOutputStream output, Identity identity) throws IOException {
        output.writeInt(VERSION);
        output.writeInt(identity.keyId());
        output.write(identity.helloNonce());
        output.writeLong(identity.sessionId());
        writeUuid(output, identity.playerId());
        writeText(output, identity.serverId());
        output.writeInt(identity.capabilityMask());
    }

    private static void writeUuid(DataOutputStream output, UUID uuid) throws IOException {
        output.writeLong(uuid.getMostSignificantBits());
        output.writeLong(uuid.getLeastSignificantBits());
    }

    private static void writeText(DataOutputStream output, String value) throws IOException {
        byte[] encoded = encodeUtf8(value);
        if (encoded.length == 0 || encoded.length > MAX_UTF8_BYTES) {
            throw new IllegalArgumentException("Protocol text is outside its size bound");
        }
        output.writeShort(encoded.length);
        output.write(encoded);
    }

    private static String readText(DataInputStream input) throws IOException, ProtocolException {
        int length = input.readUnsignedShort();
        if (length == 0 || length > MAX_UTF8_BYTES) {
            throw new ProtocolException("UTF-8 field length is outside the allowed range");
        }
        byte[] encoded = readExact(input, length);
        try {
            String value = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(encoded))
                    .toString();
            validateText(value);
            return value;
        } catch (CharacterCodingException exception) {
            throw new ProtocolException("Malformed UTF-8 field", exception);
        }
    }

    private static byte[] readExact(DataInputStream input, int length) throws IOException {
        byte[] value = input.readNBytes(length);
        if (value.length != length) {
            throw new EOFException("Payload ended early");
        }
        return value;
    }

    private static byte[] encodeUtf8(String value) {
        try {
            ByteBuffer buffer = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(java.nio.CharBuffer.wrap(value));
            byte[] encoded = new byte[buffer.remaining()];
            buffer.get(encoded);
            return encoded;
        } catch (CharacterCodingException exception) {
            throw new IllegalArgumentException("Text is not valid UTF-8", exception);
        }
    }

    private static void validateText(String value) {
        Objects.requireNonNull(value, "value");
        if (value.isBlank()) {
            throw new IllegalArgumentException("Protocol text must not be blank");
        }
        for (int index = 0; index < value.length(); index++) {
            if (Character.isISOControl(value.charAt(index))) {
                throw new IllegalArgumentException("Protocol text contains a control character");
            }
        }
        if (encodeUtf8(value).length > MAX_UTF8_BYTES) {
            throw new IllegalArgumentException("Protocol text exceeds its UTF-8 byte bound");
        }
    }

    private static void requireVersion(int protocol) throws ProtocolException {
        if (protocol != VERSION) {
            throw new ProtocolException("Unsupported protocol version");
        }
    }

    sealed interface IncomingMessage permits Hello, SpeedRequest {
    }

    record Hello(byte[] nonce, String clientVersion) implements IncomingMessage {
        Hello {
            if (nonce.length != NONCE_BYTES) {
                throw new IllegalArgumentException("A hello nonce must be exactly 32 bytes");
            }
            nonce = nonce.clone();
            validateText(clientVersion);
        }

        @Override
        public byte[] nonce() {
            return nonce.clone();
        }
    }

    record SpeedRequest(long sessionId, long requestId, Preset preset) implements IncomingMessage {
    }

    record Identity(
            int keyId,
            byte[] helloNonce,
            long sessionId,
            UUID playerId,
            String serverId,
            int capabilityMask
    ) {
        Identity {
            if (keyId < 0 || helloNonce.length != NONCE_BYTES || sessionId == 0L) {
                throw new IllegalArgumentException("Invalid signed identity");
            }
            if (capabilityMask < 0 || (capabilityMask & ~(CAPABILITY_READ | CAPABILITY_SET)) != 0) {
                throw new IllegalArgumentException("Unknown capability bit");
            }
            if ((capabilityMask & CAPABILITY_SET) != 0
                    && (capabilityMask & CAPABILITY_READ) == 0) {
                throw new IllegalArgumentException("Set capability requires read capability");
            }
            helloNonce = helloNonce.clone();
            Objects.requireNonNull(playerId, "playerId");
            validateText(serverId);
        }

        @Override
        public byte[] helloNonce() {
            return helloNonce.clone();
        }
    }

    record SnapshotFields(
            Identity identity,
            long sequence,
            int walkPresetMask,
            int flyPresetMask,
            MovementType movementType,
            double currentMultiplier,
            long expiresAtEpochMillis
    ) {
        SnapshotFields {
            validateSequence(sequence);
            validateSignedState(identity, walkPresetMask, flyPresetMask, currentMultiplier, expiresAtEpochMillis);
            Objects.requireNonNull(movementType, "movementType");
        }
    }

    record ResultFields(
            Identity identity,
            long sequence,
            long requestId,
            ResultStatus status,
            MovementType movementType,
            double currentMultiplier,
            int walkPresetMask,
            int flyPresetMask,
            long expiresAtEpochMillis
    ) {
        ResultFields {
            validateSequence(sequence);
            if (requestId <= 0L) {
                throw new IllegalArgumentException("Request ID must be positive");
            }
            validateSignedState(identity, walkPresetMask, flyPresetMask, currentMultiplier, expiresAtEpochMillis);
            Objects.requireNonNull(status, "status");
            Objects.requireNonNull(movementType, "movementType");
        }
    }

    enum MovementType {
        WALK(1, "walkspeed", 5.0D, "cmi.command.walkspeed", "cmi.command.walkspeed."),
        FLY(2, "flyspeed", 10.0D, "cmi.command.flyspeed", "cmi.command.flyspeed.");

        private final int wireCode;
        private final String command;
        private final double paperScale;
        private final String commandPermission;
        private final String rangePermissionPrefix;

        MovementType(
                int wireCode,
                String command,
                double paperScale,
                String commandPermission,
                String rangePermissionPrefix
        ) {
            this.wireCode = wireCode;
            this.command = command;
            this.paperScale = paperScale;
            this.commandPermission = commandPermission;
            this.rangePermissionPrefix = rangePermissionPrefix;
        }

        int wireCode() {
            return wireCode;
        }

        String command() {
            return command;
        }

        double toMultiplier(float paperSpeed) {
            return paperSpeed * paperScale;
        }

        String commandPermission() {
            return commandPermission;
        }

        String rangePermissionPrefix() {
            return rangePermissionPrefix;
        }
    }

    enum Preset {
        NORMAL(1, PRESET_ONE_X, 1.0D, "1"),
        FAST(2, PRESET_TWO_POINT_FIVE_X, 2.5D, "2.5"),
        MAXIMUM(3, PRESET_FIVE_X, 5.0D, "5");

        private final int wireCode;
        private final int maskBit;
        private final double multiplier;
        private final String commandValue;

        Preset(int wireCode, int maskBit, double multiplier, String commandValue) {
            this.wireCode = wireCode;
            this.maskBit = maskBit;
            this.multiplier = multiplier;
            this.commandValue = commandValue;
        }

        int maskBit() {
            return maskBit;
        }

        double multiplier() {
            return multiplier;
        }

        String commandValue() {
            return commandValue;
        }

        static Preset fromWireCode(int wireCode) throws ProtocolException {
            return switch (wireCode) {
                case 1 -> NORMAL;
                case 2 -> FAST;
                case 3 -> MAXIMUM;
                default -> throw new ProtocolException("Unknown speed preset");
            };
        }
    }

    enum ResultStatus {
        APPLIED(1),
        DENIED(2),
        UNAVAILABLE(3),
        FAILED(4),
        ALREADY_ACTIVE(5);

        private final int wireCode;

        ResultStatus(int wireCode) {
            this.wireCode = wireCode;
        }

        int wireCode() {
            return wireCode;
        }
    }

    private static void validateSignedState(
            Identity identity,
            int walkPresetMask,
            int flyPresetMask,
            double currentMultiplier,
            long expiresAtEpochMillis
    ) {
        Objects.requireNonNull(identity, "identity");
        int knownPresets = PRESET_ONE_X | PRESET_TWO_POINT_FIVE_X | PRESET_FIVE_X;
        if (walkPresetMask < 0
                || flyPresetMask < 0
                || (walkPresetMask & ~knownPresets) != 0
                || (flyPresetMask & ~knownPresets) != 0) {
            throw new IllegalArgumentException("Unknown preset-mask bit");
        }
        boolean canSet = (identity.capabilityMask() & CAPABILITY_SET) != 0;
        if (!canSet && (walkPresetMask != 0 || flyPresetMask != 0)) {
            throw new IllegalArgumentException("Preset masks require set capability");
        }
        if (canSet && walkPresetMask == 0 && flyPresetMask == 0) {
            throw new IllegalArgumentException("Set capability requires at least one preset");
        }
        if (!Double.isFinite(currentMultiplier) || currentMultiplier < 0.0D || currentMultiplier > 10.0D) {
            throw new IllegalArgumentException("Current multiplier is outside 0..10");
        }
        if (expiresAtEpochMillis <= 0L) {
            throw new IllegalArgumentException("Expiry must be positive");
        }
    }

    private static void validateSequence(long sequence) {
        if (sequence <= 0L) {
            throw new IllegalArgumentException("Signed message sequence must be positive");
        }
    }

    static final class ProtocolException extends Exception {
        private static final long serialVersionUID = 1L;

        ProtocolException(String message) {
            super(message);
        }

        ProtocolException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
