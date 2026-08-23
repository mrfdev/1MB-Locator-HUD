package dev.mrfdev.locatorhud.cmi;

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
import java.util.Objects;
import java.util.UUID;

/** Dependency-free, bounded wire protocol for the optional CMI speed integration. */
public final class CmiSpeedProtocol {
    public static final String CHANNEL = "locatorhud:cmi_speed";
    public static final String DOMAIN_SEPARATOR = "LOCATORHUD-CMI-SPEED-V1";
    public static final int VERSION = 1;

    public static final int NONCE_BYTES = 32;
    public static final int SIGNATURE_BYTES = 64;
    public static final int MAX_UTF8_BYTES = 64;
    public static final int MAX_PAYLOAD_BYTES = 512;

    public static final int CAPABILITY_READ = 1;
    public static final int CAPABILITY_SET = 1 << 1;
    public static final int KNOWN_CAPABILITY_MASK = CAPABILITY_READ | CAPABILITY_SET;

    public static final int PRESET_ONE_X = 1;
    public static final int PRESET_TWO_POINT_FIVE_X = 1 << 1;
    public static final int PRESET_FIVE_X = 1 << 2;
    public static final int KNOWN_PRESET_MASK = PRESET_ONE_X
        | PRESET_TWO_POINT_FIVE_X
        | PRESET_FIVE_X;

    public static final int HELLO_MESSAGE = 1;
    public static final int SNAPSHOT_MESSAGE = 2;
    public static final int REQUEST_MESSAGE = 3;
    public static final int RESULT_MESSAGE = 4;

    private static final byte[] DOMAIN_BYTES = DOMAIN_SEPARATOR.getBytes(StandardCharsets.US_ASCII);
    private static final double MAX_MULTIPLIER = 10.0D;

    private CmiSpeedProtocol() {
    }

    public sealed interface Message permits Hello, SignedMessage, Request {
        int protocol();
    }

    public sealed interface SignedMessage extends Message permits Snapshot, Result {
        long sequence();

        byte[] signature();
    }

    public record Hello(int protocol, byte[] nonce, String clientVersion) implements Message {
        public Hello {
            validateProtocol(protocol);
            nonce = copyExact(nonce, NONCE_BYTES, "nonce");
            clientVersion = validateText(clientVersion, "clientVersion");
        }

        @Override
        public byte[] nonce() {
            return this.nonce.clone();
        }
    }

    /** Fields shared by signed snapshots and results and bound to one authenticated session. */
    public record Identity(
        int protocol,
        int keyId,
        byte[] nonce,
        long sessionId,
        UUID playerId,
        String serverId,
        int capabilityMask
    ) {
        public Identity {
            validateProtocol(protocol);
            if (keyId < 0) {
                throw new IllegalArgumentException("keyId must be non-negative");
            }
            nonce = copyExact(nonce, NONCE_BYTES, "nonce");
            if (sessionId == 0L) {
                throw new IllegalArgumentException("sessionId must be non-zero");
            }
            playerId = Objects.requireNonNull(playerId, "playerId");
            serverId = validateText(serverId, "serverId");
            validateMask(capabilityMask, KNOWN_CAPABILITY_MASK, "capabilityMask");
            if ((capabilityMask & CAPABILITY_SET) != 0
                && (capabilityMask & CAPABILITY_READ) == 0) {
                throw new IllegalArgumentException("set capability requires read capability");
            }
        }

        @Override
        public byte[] nonce() {
            return this.nonce.clone();
        }
    }

    public record Snapshot(
        Identity identity,
        long sequence,
        int walkPresetMask,
        int flyPresetMask,
        MovementType movementType,
        double currentMultiplier,
        long expiresAtEpochMillis,
        byte[] signature
    ) implements SignedMessage {
        public Snapshot {
            identity = Objects.requireNonNull(identity, "identity");
            validateSequence(sequence);
            validatePresetState(identity.capabilityMask(), walkPresetMask, flyPresetMask);
            movementType = Objects.requireNonNull(movementType, "movementType");
            validateMultiplier(currentMultiplier);
            validateExpiry(expiresAtEpochMillis);
            signature = copyExact(signature, SIGNATURE_BYTES, "signature");
        }

        @Override
        public int protocol() {
            return this.identity.protocol();
        }

        @Override
        public byte[] signature() {
            return this.signature.clone();
        }
    }

    public record Request(
        int protocol,
        long sessionId,
        long requestId,
        Preset preset
    ) implements Message {
        public Request {
            validateProtocol(protocol);
            if (sessionId == 0L) {
                throw new IllegalArgumentException("sessionId must be non-zero");
            }
            if (requestId <= 0L) {
                throw new IllegalArgumentException("requestId must be positive");
            }
            preset = Objects.requireNonNull(preset, "preset");
        }
    }

    /**
     * Result wire order is identity, sequence, request ID, status, movement type, current
     * multiplier, walk mask, fly mask, expiry, and signature.
     */
    public record Result(
        Identity identity,
        long sequence,
        long requestId,
        ResultStatus status,
        MovementType movementType,
        double currentMultiplier,
        int walkPresetMask,
        int flyPresetMask,
        long expiresAtEpochMillis,
        byte[] signature
    ) implements SignedMessage {
        public Result {
            identity = Objects.requireNonNull(identity, "identity");
            validateSequence(sequence);
            if (requestId <= 0L) {
                throw new IllegalArgumentException("requestId must be positive");
            }
            status = Objects.requireNonNull(status, "status");
            movementType = Objects.requireNonNull(movementType, "movementType");
            validateMultiplier(currentMultiplier);
            validatePresetState(identity.capabilityMask(), walkPresetMask, flyPresetMask);
            validateExpiry(expiresAtEpochMillis);
            signature = copyExact(signature, SIGNATURE_BYTES, "signature");
        }

        @Override
        public int protocol() {
            return this.identity.protocol();
        }

        @Override
        public byte[] signature() {
            return this.signature.clone();
        }
    }

    public enum MovementType {
        WALK(1),
        FLY(2);

        private final int wireId;

        MovementType(int wireId) {
            this.wireId = wireId;
        }

        public int wireId() {
            return this.wireId;
        }

        static MovementType fromWire(int wireId) throws ProtocolException {
            return switch (wireId) {
                case 1 -> WALK;
                case 2 -> FLY;
                default -> throw new ProtocolException("Unknown movement type: " + wireId);
            };
        }
    }

    public enum Preset {
        ONE_X(1, PRESET_ONE_X),
        TWO_POINT_FIVE_X(2, PRESET_TWO_POINT_FIVE_X),
        FIVE_X(3, PRESET_FIVE_X);

        private final int wireId;
        private final int maskBit;

        Preset(int wireId, int maskBit) {
            this.wireId = wireId;
            this.maskBit = maskBit;
        }

        public int wireId() {
            return this.wireId;
        }

        public int maskBit() {
            return this.maskBit;
        }

        static Preset fromWire(int wireId) throws ProtocolException {
            return switch (wireId) {
                case 1 -> ONE_X;
                case 2 -> TWO_POINT_FIVE_X;
                case 3 -> FIVE_X;
                default -> throw new ProtocolException("Unknown preset: " + wireId);
            };
        }
    }

    public enum ResultStatus {
        APPLIED(1),
        DENIED(2),
        UNAVAILABLE(3),
        FAILED(4),
        ALREADY_ACTIVE(5);

        private final int wireId;

        ResultStatus(int wireId) {
            this.wireId = wireId;
        }

        public int wireId() {
            return this.wireId;
        }

        static ResultStatus fromWire(int wireId) throws ProtocolException {
            return switch (wireId) {
                case 1 -> APPLIED;
                case 2 -> DENIED;
                case 3 -> UNAVAILABLE;
                case 4 -> FAILED;
                case 5 -> ALREADY_ACTIVE;
                default -> throw new ProtocolException("Unknown result status: " + wireId);
            };
        }
    }

    public static byte[] encode(Message message) throws ProtocolException {
        Objects.requireNonNull(message, "message");
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream output = new DataOutputStream(bytes);
            switch (message) {
                case Hello hello -> writeHello(output, hello);
                case Snapshot snapshot -> {
                    output.writeByte(SNAPSHOT_MESSAGE);
                    writeSnapshotFields(output, snapshot);
                    output.write(snapshot.signature());
                }
                case Request request -> writeRequest(output, request);
                case Result result -> {
                    output.writeByte(RESULT_MESSAGE);
                    writeResultFields(output, result);
                    output.write(result.signature());
                }
            }
            output.flush();
            byte[] encoded = bytes.toByteArray();
            if (encoded.length > MAX_PAYLOAD_BYTES) {
                throw new ProtocolException("Encoded payload exceeds limit");
            }
            return encoded;
        } catch (IOException exception) {
            throw new ProtocolException("Could not encode payload", exception);
        }
    }

    public static Message decode(byte[] payload) throws ProtocolException {
        if (payload == null || payload.length == 0 || payload.length > MAX_PAYLOAD_BYTES) {
            throw new ProtocolException("Payload length is outside the allowed range");
        }
        try {
            DataInputStream input = new DataInputStream(new ByteArrayInputStream(payload));
            Message message = switch (input.readUnsignedByte()) {
                case HELLO_MESSAGE -> readHello(input);
                case SNAPSHOT_MESSAGE -> readSnapshot(input);
                case REQUEST_MESSAGE -> readRequest(input);
                case RESULT_MESSAGE -> readResult(input);
                default -> throw new ProtocolException("Unknown message type");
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

    /**
     * Returns the exact bytes covered by Ed25519. The message discriminator is included after
     * the ASCII domain separator so a signature cannot be moved between message types.
     */
    public static byte[] canonicalSigningBytes(SignedMessage message) throws ProtocolException {
        Objects.requireNonNull(message, "message");
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            bytes.write(DOMAIN_BYTES);
            DataOutputStream output = new DataOutputStream(bytes);
            switch (message) {
                case Snapshot snapshot -> {
                    output.writeByte(SNAPSHOT_MESSAGE);
                    writeSnapshotFields(output, snapshot);
                }
                case Result result -> {
                    output.writeByte(RESULT_MESSAGE);
                    writeResultFields(output, result);
                }
            }
            output.flush();
            return bytes.toByteArray();
        } catch (IOException exception) {
            throw new ProtocolException("Could not create signing bytes", exception);
        }
    }

    private static void writeHello(DataOutputStream output, Hello hello) throws IOException {
        output.writeByte(HELLO_MESSAGE);
        output.writeInt(hello.protocol());
        output.write(hello.nonce());
        writeText(output, hello.clientVersion());
    }

    private static void writeRequest(DataOutputStream output, Request request) throws IOException {
        output.writeByte(REQUEST_MESSAGE);
        output.writeInt(request.protocol());
        output.writeLong(request.sessionId());
        output.writeLong(request.requestId());
        output.writeByte(request.preset().wireId());
    }

    private static void writeSnapshotFields(DataOutputStream output, Snapshot snapshot)
        throws IOException {
        writeIdentity(output, snapshot.identity());
        output.writeLong(snapshot.sequence());
        output.writeInt(snapshot.walkPresetMask());
        output.writeInt(snapshot.flyPresetMask());
        output.writeByte(snapshot.movementType().wireId());
        output.writeDouble(snapshot.currentMultiplier());
        output.writeLong(snapshot.expiresAtEpochMillis());
    }

    private static void writeResultFields(DataOutputStream output, Result result)
        throws IOException {
        writeIdentity(output, result.identity());
        output.writeLong(result.sequence());
        output.writeLong(result.requestId());
        output.writeByte(result.status().wireId());
        output.writeByte(result.movementType().wireId());
        output.writeDouble(result.currentMultiplier());
        output.writeInt(result.walkPresetMask());
        output.writeInt(result.flyPresetMask());
        output.writeLong(result.expiresAtEpochMillis());
    }

    private static void writeIdentity(DataOutputStream output, Identity identity) throws IOException {
        output.writeInt(identity.protocol());
        output.writeInt(identity.keyId());
        output.write(identity.nonce());
        output.writeLong(identity.sessionId());
        output.writeLong(identity.playerId().getMostSignificantBits());
        output.writeLong(identity.playerId().getLeastSignificantBits());
        writeText(output, identity.serverId());
        output.writeInt(identity.capabilityMask());
    }

    private static Hello readHello(DataInputStream input) throws IOException, ProtocolException {
        return new Hello(input.readInt(), readExact(input, NONCE_BYTES), readText(input));
    }

    private static Snapshot readSnapshot(DataInputStream input)
        throws IOException, ProtocolException {
        Identity identity = readIdentity(input);
        return new Snapshot(
            identity,
            input.readLong(),
            input.readInt(),
            input.readInt(),
            MovementType.fromWire(input.readUnsignedByte()),
            input.readDouble(),
            input.readLong(),
            readExact(input, SIGNATURE_BYTES)
        );
    }

    private static Request readRequest(DataInputStream input) throws IOException, ProtocolException {
        return new Request(
            input.readInt(),
            input.readLong(),
            input.readLong(),
            Preset.fromWire(input.readUnsignedByte())
        );
    }

    private static Result readResult(DataInputStream input) throws IOException, ProtocolException {
        Identity identity = readIdentity(input);
        return new Result(
            identity,
            input.readLong(),
            input.readLong(),
            ResultStatus.fromWire(input.readUnsignedByte()),
            MovementType.fromWire(input.readUnsignedByte()),
            input.readDouble(),
            input.readInt(),
            input.readInt(),
            input.readLong(),
            readExact(input, SIGNATURE_BYTES)
        );
    }

    private static Identity readIdentity(DataInputStream input)
        throws IOException, ProtocolException {
        int protocol = input.readInt();
        int keyId = input.readInt();
        byte[] nonce = readExact(input, NONCE_BYTES);
        long sessionId = input.readLong();
        UUID playerId = new UUID(input.readLong(), input.readLong());
        String serverId = readText(input);
        int capabilityMask = input.readInt();
        return new Identity(
            protocol,
            keyId,
            nonce,
            sessionId,
            playerId,
            serverId,
            capabilityMask
        );
    }

    private static byte[] readExact(DataInputStream input, int length) throws IOException {
        byte[] result = input.readNBytes(length);
        if (result.length != length) {
            throw new EOFException("Expected " + length + " bytes");
        }
        return result;
    }

    private static void validateSequence(long sequence) {
        if (sequence <= 0L) {
            throw new IllegalArgumentException("sequence must be positive");
        }
    }

    private static void writeText(DataOutputStream output, String value) throws IOException {
        byte[] encoded = encodeUtf8(value);
        output.writeShort(encoded.length);
        output.write(encoded);
    }

    private static String readText(DataInputStream input) throws IOException, ProtocolException {
        int length = input.readUnsignedShort();
        if (length == 0 || length > MAX_UTF8_BYTES) {
            throw new ProtocolException("UTF-8 field length is outside the allowed range");
        }
        byte[] bytes = readExact(input, length);
        try {
            return validateText(
                StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString(),
                "text"
            );
        } catch (CharacterCodingException exception) {
            throw new ProtocolException("Malformed UTF-8 field", exception);
        }
    }

    private static String validateText(String value, String field) {
        Objects.requireNonNull(value, field);
        if (value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        for (int index = 0; index < value.length(); index++) {
            if (Character.isISOControl(value.charAt(index))) {
                throw new IllegalArgumentException(field + " contains a control character");
            }
        }
        byte[] encoded = encodeUtf8(value);
        if (encoded.length > MAX_UTF8_BYTES) {
            throw new IllegalArgumentException(field + " exceeds the UTF-8 byte limit");
        }
        return value;
    }

    private static byte[] encodeUtf8(String value) {
        try {
            ByteBuffer buffer = StandardCharsets.UTF_8.newEncoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .encode(java.nio.CharBuffer.wrap(value));
            byte[] bytes = new byte[buffer.remaining()];
            buffer.get(bytes);
            return bytes;
        } catch (CharacterCodingException exception) {
            throw new IllegalArgumentException("Text is not valid UTF-8", exception);
        }
    }

    private static byte[] copyExact(byte[] value, int expectedLength, String field) {
        Objects.requireNonNull(value, field);
        if (value.length != expectedLength) {
            throw new IllegalArgumentException(
                field + " must contain exactly " + expectedLength + " bytes"
            );
        }
        return value.clone();
    }

    private static void validateProtocol(int protocol) {
        if (protocol != VERSION) {
            throw new IllegalArgumentException("Unsupported protocol version: " + protocol);
        }
    }

    private static void validateMask(int value, int knownMask, String field) {
        if (value < 0 || (value & ~knownMask) != 0) {
            throw new IllegalArgumentException(field + " contains unknown bits");
        }
    }

    private static void validatePresetState(
        int capabilityMask,
        int walkPresetMask,
        int flyPresetMask
    ) {
        validateMask(walkPresetMask, KNOWN_PRESET_MASK, "walkPresetMask");
        validateMask(flyPresetMask, KNOWN_PRESET_MASK, "flyPresetMask");
        boolean canSet = (capabilityMask & CAPABILITY_SET) != 0;
        if (!canSet && (walkPresetMask != 0 || flyPresetMask != 0)) {
            throw new IllegalArgumentException("preset masks require the set capability");
        }
        if (canSet && walkPresetMask == 0 && flyPresetMask == 0) {
            throw new IllegalArgumentException("set capability requires at least one preset");
        }
    }

    private static void validateMultiplier(double value) {
        if (!Double.isFinite(value) || value < 0.0D || value > MAX_MULTIPLIER) {
            throw new IllegalArgumentException("currentMultiplier is outside 0..10");
        }
    }

    private static void validateExpiry(long expiresAtEpochMillis) {
        if (expiresAtEpochMillis <= 0L) {
            throw new IllegalArgumentException("expiresAtEpochMillis must be positive");
        }
    }

    public static final class ProtocolException extends Exception {
        private static final long serialVersionUID = 1L;

        public ProtocolException(String message) {
            super(message);
        }

        public ProtocolException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
