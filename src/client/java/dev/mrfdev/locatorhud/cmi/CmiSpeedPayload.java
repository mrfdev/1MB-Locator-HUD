package dev.mrfdev.locatorhud.cmi;

import java.util.Objects;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** The one bounded Fabric play payload used by the optional signed CMI bridge. */
public record CmiSpeedPayload(byte[] data) implements CustomPacketPayload {
    public static final Type<CmiSpeedPayload> TYPE = new Type<>(
        Identifier.parse(CmiSpeedProtocol.CHANNEL)
    );
    public static final StreamCodec<RegistryFriendlyByteBuf, CmiSpeedPayload> CODEC =
        StreamCodec.ofMember(CmiSpeedPayload::write, CmiSpeedPayload::read);

    public CmiSpeedPayload {
        Objects.requireNonNull(data, "data");
        if (data.length == 0 || data.length > CmiSpeedProtocol.MAX_PAYLOAD_BYTES) {
            throw new IllegalArgumentException("CMI speed payload length is outside its bound");
        }
        data = data.clone();
    }

    @Override
    public byte[] data() {
        return this.data.clone();
    }

    @Override
    public Type<CmiSpeedPayload> type() {
        return TYPE;
    }

    private void write(RegistryFriendlyByteBuf buffer) {
        buffer.writeBytes(this.data);
    }

    private static CmiSpeedPayload read(RegistryFriendlyByteBuf buffer) {
        int length = buffer.readableBytes();
        if (length == 0 || length > CmiSpeedProtocol.MAX_PAYLOAD_BYTES) {
            throw new IllegalArgumentException("CMI speed payload length is outside its bound");
        }
        byte[] data = new byte[length];
        buffer.readBytes(data);
        return new CmiSpeedPayload(data);
    }
}
