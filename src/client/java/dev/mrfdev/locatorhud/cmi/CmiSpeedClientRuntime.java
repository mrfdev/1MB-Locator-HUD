package dev.mrfdev.locatorhud.cmi;

import dev.mrfdev.locatorhud.CmiSpeedResultFeedback;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ServerboundPlayChannelEvents;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Connection-scoped Fabric controller for the optional signed CMI speed bridge.
 * No state is exposed to the HUD until a snapshot has passed Ed25519 verification.
 */
public final class CmiSpeedClientRuntime {
    private static final long NEGOTIATION_TIMEOUT_NANOS = Duration.ofSeconds(10).toNanos();
    private static final long REQUEST_TIMEOUT_NANOS = Duration.ofSeconds(5).toNanos();
    private static final long REQUEST_DEBOUNCE_NANOS = Duration.ofMillis(250).toNanos();

    private final String clientVersion;
    private final BooleanSupplier localPreference;
    private final SecureRandom secureRandom = new SecureRandom();

    private ClientPacketListener connection;
    private String originalServerEntry;
    private CmiSpeedTrust.TrustAnchor trustAnchor;
    private CmiSpeedSession session;
    private boolean joined;
    private boolean receiverInstalled;
    private boolean sendChannelAvailable;
    private boolean retryBlocked;
    private boolean channelWasUnregistered;
    private long negotiationStartedNanos;
    private long nextRequestId = 1L;
    private long pendingRequestId;
    private long pendingStartedNanos;
    private long debounceUntilNanos;

    public CmiSpeedClientRuntime(String clientVersion, BooleanSupplier localPreference) {
        this.clientVersion = requireClientVersion(clientVersion);
        this.localPreference = Objects.requireNonNull(localPreference, "localPreference");
    }

    public void initialize() {
        PayloadTypeRegistry.serverboundPlay().register(CmiSpeedPayload.TYPE, CmiSpeedPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(CmiSpeedPayload.TYPE, CmiSpeedPayload.CODEC);

        ClientPlayConnectionEvents.INIT.register(this::onConnectionInit);
        ClientPlayConnectionEvents.JOIN.register(this::onConnectionJoin);
        ClientPlayConnectionEvents.DISCONNECT.register(this::onDisconnect);
        ServerboundPlayChannelEvents.REGISTER.register(this::onChannelRegister);
        ServerboundPlayChannelEvents.UNREGISTER.register(this::onChannelUnregister);
    }

    public void tick() {
        reconcileLocalPreference(Minecraft.getInstance());
        long now = System.nanoTime();
        CmiSpeedSession currentSession = this.session;
        if (currentSession == null) {
            return;
        }
        currentSession.expireIfNeeded();
        if (currentSession.state() == CmiSpeedSession.State.NEGOTIATING
            && elapsed(now, this.negotiationStartedNanos) >= NEGOTIATION_TIMEOUT_NANOS) {
            failClosed();
            return;
        }
        if (this.pendingRequestId != 0L
            && elapsed(now, this.pendingStartedNanos) >= REQUEST_TIMEOUT_NANOS) {
            failClosed();
        }
    }

    /** Returns only live signed authority, never local or optimistic speed state. */
    public Optional<AuthorityView> authorityView() {
        tick();
        CmiSpeedSession currentSession = this.session;
        if (currentSession == null || !currentSession.hasAuthority()) {
            return Optional.empty();
        }
        return currentSession.authority().map(authority -> new AuthorityView(
            authority.movementType(),
            authority.currentMultiplier(),
            authority.walkPresetMask(),
            authority.flyPresetMask(),
            (authority.capabilityMask() & CmiSpeedProtocol.CAPABILITY_SET) != 0,
            this.pendingRequestId != 0L
        ));
    }

    /** Sends a verified-supported preset request, consuming a strictly increasing request ID. */
    public boolean request(CmiSpeedProtocol.Preset preset) {
        Objects.requireNonNull(preset, "preset");
        tick();
        long now = System.nanoTime();
        CmiSpeedSession currentSession = this.session;
        if (currentSession == null
            || this.pendingRequestId != 0L
            || before(now, this.debounceUntilNanos)
            || !safeCanSend()) {
            return false;
        }
        Optional<CmiSpeedSession.Authority> authority = currentSession.authority();
        if (authority.isEmpty()
            || (authority.get().capabilityMask() & CmiSpeedProtocol.CAPABILITY_SET) == 0
            || !authority.get().supports(preset)
            || this.nextRequestId <= 0L) {
            return false;
        }

        long requestId = this.nextRequestId;
        try {
            byte[] request = currentSession.createRequest(requestId, preset);
            ClientPlayNetworking.send(new CmiSpeedPayload(request));
            this.pendingRequestId = requestId;
            this.pendingStartedNanos = now;
            this.nextRequestId = requestId == Long.MAX_VALUE ? 0L : requestId + 1L;
            return true;
        } catch (CmiSpeedProtocol.ProtocolException | RuntimeException exception) {
            failClosed();
            return false;
        }
    }

    private void onConnectionInit(ClientPacketListener handler, Minecraft client) {
        resetConnection();
        ServerData serverData = handler.getServerData();
        Optional<CmiSpeedTrust.TrustAnchor> productionTrust = CmiSpeedTrust.production();
        if (serverData == null
            || !OriginalServerGate.allows(serverData.ip)
            || productionTrust.isEmpty()) {
            return;
        }

        this.connection = handler;
        this.originalServerEntry = serverData.ip;
        this.trustAnchor = productionTrust.get();
        if (localPreferenceEnabled()) {
            installReceiver(handler);
        }
    }

    private void onConnectionJoin(
        ClientPacketListener handler,
        PacketSender sender,
        Minecraft client
    ) {
        if (handler != this.connection) {
            return;
        }
        this.joined = true;
        if (!localPreferenceEnabled() || !this.receiverInstalled || this.retryBlocked) {
            return;
        }
        this.sendChannelAvailable = queryCanSend();
        if (!this.sendChannelAvailable || !createSession(client)) {
            return;
        }
        beginHello(sender);
    }

    private void onChannelRegister(
        ClientPacketListener handler,
        PacketSender sender,
        Minecraft client,
        List<Identifier> channels
    ) {
        if (handler != this.connection
            || !this.receiverInstalled
            || !localPreferenceEnabled()
            || !channels.contains(CmiSpeedPayload.TYPE.id())) {
            return;
        }
        this.sendChannelAvailable = true;
        if (this.channelWasUnregistered) {
            this.channelWasUnregistered = false;
            this.retryBlocked = false;
        }
        if (this.retryBlocked) {
            return;
        }
        if (this.joined && createSession(client)) {
            beginHello(sender);
        }
    }

    private void onChannelUnregister(
        ClientPacketListener handler,
        PacketSender sender,
        Minecraft client,
        List<Identifier> channels
    ) {
        if (handler != this.connection || !channels.contains(CmiSpeedPayload.TYPE.id())) {
            return;
        }
        this.sendChannelAvailable = false;
        this.retryBlocked = true;
        this.channelWasUnregistered = true;
        discardSession();
    }

    private void onDisconnect(ClientPacketListener handler, Minecraft client) {
        if (handler == this.connection) {
            resetConnection();
        }
    }

    private void reconcileLocalPreference(Minecraft client) {
        ClientPacketListener currentConnection = this.connection;
        if (currentConnection == null) {
            return;
        }
        if (!localPreferenceEnabled()) {
            if (this.receiverInstalled) {
                this.receiverInstalled = !uninstallReceiverIfConnected(client);
            }
            discardSession();
            this.sendChannelAvailable = false;
            this.retryBlocked = false;
            this.channelWasUnregistered = false;
            return;
        }
        if (!this.receiverInstalled) {
            if (!isCurrentConnection(client, currentConnection)
                || !installReceiver(currentConnection)) {
                return;
            }
            this.retryBlocked = false;
        }
        if (!this.joined || this.retryBlocked) {
            return;
        }

        this.sendChannelAvailable = queryCanSend();
        if (!this.sendChannelAvailable) {
            discardSession();
            return;
        }
        if (this.session == null && createSession(client)) {
            beginHello(ClientPlayNetworking::send);
        }
    }

    private boolean installReceiver(ClientPacketListener handler) {
        if (this.receiverInstalled) {
            return true;
        }
        try {
            this.receiverInstalled = ClientPlayNetworking.registerReceiver(
                CmiSpeedPayload.TYPE,
                (payload, context) -> receive(handler, context.player(), payload)
            );
        } catch (IllegalArgumentException | IllegalStateException exception) {
            this.receiverInstalled = false;
        }
        if (!this.receiverInstalled) {
            this.retryBlocked = true;
        }
        return this.receiverInstalled;
    }

    private boolean uninstallReceiverIfConnected(Minecraft client) {
        if (this.connection == null || !isCurrentConnection(client, this.connection)) {
            return false;
        }
        try {
            ClientPlayNetworking.unregisterReceiver(CmiSpeedPayload.TYPE.id());
            return true;
        } catch (IllegalArgumentException | IllegalStateException exception) {
            // Keep the installed marker so the next disabled tick retries on this connection.
            return false;
        }
    }

    private static boolean isCurrentConnection(
        Minecraft client,
        ClientPacketListener expected
    ) {
        return client.getConnection() == expected;
    }

    private boolean createSession(Minecraft client) {
        if (this.session != null) {
            return this.session.state() == CmiSpeedSession.State.READY;
        }
        if (client.player == null
            || this.originalServerEntry == null
            || this.trustAnchor == null) {
            return false;
        }
        this.session = new CmiSpeedSession(
            this.originalServerEntry,
            client.player.getUUID(),
            this.trustAnchor.keyId(),
            this.trustAnchor.x509PublicKey()
        );
        return this.session.state() == CmiSpeedSession.State.READY;
    }

    private void beginHello(PacketSender sender) {
        beginHello(payload -> sender.sendPacket(payload));
    }

    private void beginHello(Consumer<CmiSpeedPayload> sender) {
        if (!safeCanSend() || this.session == null) {
            return;
        }
        byte[] nonce = new byte[CmiSpeedProtocol.NONCE_BYTES];
        this.secureRandom.nextBytes(nonce);
        try {
            byte[] hello = this.session.beginHello(nonce, this.clientVersion);
            sender.accept(new CmiSpeedPayload(hello));
            this.negotiationStartedNanos = System.nanoTime();
        } catch (CmiSpeedProtocol.ProtocolException | RuntimeException exception) {
            failClosed();
        }
    }

    private void receive(
        ClientPacketListener handler,
        LocalPlayer player,
        CmiSpeedPayload payload
    ) {
        CmiSpeedSession currentSession = this.session;
        if (handler != this.connection || !this.joined || currentSession == null) {
            return;
        }
        byte[] data = payload.data();
        try {
            CmiSpeedProtocol.Message message = CmiSpeedProtocol.decode(data);
            switch (message) {
                case CmiSpeedProtocol.Snapshot snapshot -> {
                    if (!currentSession.acceptSnapshot(data)) {
                        failClosed();
                        return;
                    }
                    this.negotiationStartedNanos = 0L;
                    if (!currentSession.hasAuthority()) {
                        clearPending(System.nanoTime());
                    }
                }
                case CmiSpeedProtocol.Result result -> acceptResult(
                    currentSession,
                    player,
                    result,
                    data
                );
                default -> failClosed();
            }
        } catch (CmiSpeedProtocol.ProtocolException | RuntimeException exception) {
            failClosed();
        }
    }

    private void acceptResult(
        CmiSpeedSession currentSession,
        LocalPlayer player,
        CmiSpeedProtocol.Result result,
        byte[] data
    ) {
        if (this.pendingRequestId == 0L || result.requestId() != this.pendingRequestId) {
            failClosed();
            return;
        }
        Optional<CmiSpeedProtocol.Result> accepted = currentSession.acceptResult(data);
        if (accepted.isEmpty()) {
            failClosed();
            return;
        }
        clearPending(System.nanoTime());
        CmiSpeedResultFeedback.Feedback feedback = CmiSpeedResultFeedback.from(accepted.get());
        player.sendOverlayMessage(Component.translatable(
            feedback.resultTranslationKey(),
            Component.translatable(feedback.movementTranslationKey()),
            feedback.multiplier()
        ).withStyle(feedback.success() ? ChatFormatting.GREEN : ChatFormatting.RED));
    }

    private boolean safeCanSend() {
        if (!localPreferenceEnabled()
            || !this.receiverInstalled
            || !this.joined
            || !this.sendChannelAvailable
            || this.connection == null
            || this.retryBlocked) {
            return false;
        }
        return queryCanSend();
    }

    private static boolean queryCanSend() {
        try {
            return ClientPlayNetworking.canSend(CmiSpeedPayload.TYPE);
        } catch (IllegalArgumentException | IllegalStateException exception) {
            return false;
        }
    }

    private void failClosed() {
        discardSession();
        this.sendChannelAvailable = false;
        this.retryBlocked = true;
        this.channelWasUnregistered = false;
    }

    private void discardSession() {
        if (this.session != null) {
            this.session.disconnect();
            this.session = null;
        }
        this.negotiationStartedNanos = 0L;
        clearPending(System.nanoTime());
    }

    private void resetConnection() {
        discardSession();
        this.connection = null;
        this.originalServerEntry = null;
        this.trustAnchor = null;
        this.joined = false;
        this.receiverInstalled = false;
        this.sendChannelAvailable = false;
        this.retryBlocked = false;
        this.channelWasUnregistered = false;
        this.nextRequestId = 1L;
        this.debounceUntilNanos = 0L;
    }

    private void clearPending(long now) {
        if (this.pendingRequestId != 0L) {
            this.debounceUntilNanos = saturatingAdd(now, REQUEST_DEBOUNCE_NANOS);
        }
        this.pendingRequestId = 0L;
        this.pendingStartedNanos = 0L;
    }

    private static long elapsed(long now, long started) {
        return started == 0L ? 0L : Math.max(0L, now - started);
    }

    private static boolean before(long now, long deadline) {
        return deadline != 0L && now - deadline < 0L;
    }

    private static long saturatingAdd(long value, long increment) {
        return value > Long.MAX_VALUE - increment ? Long.MAX_VALUE : value + increment;
    }

    private static String requireClientVersion(String value) {
        Objects.requireNonNull(value, "clientVersion");
        if (value.isBlank()) {
            throw new IllegalArgumentException("clientVersion must not be blank");
        }
        return value;
    }

    private boolean localPreferenceEnabled() {
        try {
            return this.localPreference.getAsBoolean();
        } catch (RuntimeException exception) {
            return false;
        }
    }

    public record AuthorityView(
        CmiSpeedProtocol.MovementType movementType,
        double currentMultiplier,
        int walkPresetMask,
        int flyPresetMask,
        boolean canSet,
        boolean pending
    ) {
        public AuthorityView {
            Objects.requireNonNull(movementType, "movementType");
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
