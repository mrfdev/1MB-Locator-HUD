package dev.mrfdev.locatorhud.bridge;

import java.security.PrivateKey;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.regex.Pattern;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerUnregisterChannelEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.bukkit.plugin.messaging.Messenger;
import org.bukkit.plugin.java.JavaPlugin;

public final class CmiSpeedBridgePlugin extends JavaPlugin implements PluginMessageListener, Listener {
    private static final Pattern SERVER_ID_PATTERN = Pattern.compile("^[0-9A-Za-z._:-]{1,64}$");
    private static final long MESSAGE_VALIDITY_MILLIS = 15_000L;
    private static final long HEARTBEAT_TICKS = 100L;
    private static final long MINIMUM_HELLO_INTERVAL_NANOS = 1_000_000_000L;
    private static final long MINIMUM_REQUEST_INTERVAL_NANOS = 750_000_000L;

    private final SecureRandom secureRandom = new SecureRandom();
    private final Map<UUID, Session> sessions = new HashMap<>();
    private final Map<UUID, Long> lastHelloNanos = new HashMap<>();
    private final Map<UUID, RequestAdmissionState.RateWindow> requestRateWindows = new HashMap<>();

    private PrivateKey privateKey;
    private int keyId;
    private String serverId;
    private String lastCmiState;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        try {
            serverId = loadServerId();
            keyId = loadKeyId();
            SigningKeyLoader.LoadedKey loadedKey = SigningKeyLoader.load(this);
            privateKey = loadedKey.privateKey();
            getLogger().info("Loaded the Ed25519 signing key from the configured " + loadedKey.source() + '.');
        } catch (IllegalArgumentException | SigningKeyLoader.KeyLoadException exception) {
            getLogger().severe("CMI speed bridge is fail-closed and will be disabled: " + exception.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        Messenger messenger = getServer().getMessenger();
        messenger.registerIncomingPluginChannel(this, BridgeProtocol.CHANNEL, this);
        messenger.registerOutgoingPluginChannel(this, BridgeProtocol.CHANNEL);
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getScheduler().runTaskTimer(this, this::heartbeat, 20L, HEARTBEAT_TICKS);

        reportCmiStateIfChanged();
        getLogger().info("Signed CMI speed bridge enabled for server ID '" + serverId + "'.");
    }

    @Override
    public void onDisable() {
        sendRevocations();
        sessions.clear();
        lastHelloNanos.clear();
        requestRateWindows.clear();
        privateKey = null;

        Messenger messenger = getServer().getMessenger();
        messenger.unregisterIncomingPluginChannel(this);
        messenger.unregisterOutgoingPluginChannel(this);
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (!BridgeProtocol.CHANNEL.equals(channel)
                || message == null
                || message.length > BridgeProtocol.MAX_PAYLOAD_BYTES
                || !isEnabled()) {
            return;
        }

        byte[] safeCopy = message.clone();
        if (!Bukkit.isPrimaryThread()) {
            getServer().getScheduler().runTask(this, () -> handleMessage(player, safeCopy));
            return;
        }
        handleMessage(player, safeCopy);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        sessions.remove(playerId);
        lastHelloNanos.remove(playerId);
    }

    @EventHandler
    public void onChannelUnregister(PlayerUnregisterChannelEvent event) {
        if (BridgeProtocol.CHANNEL.equals(event.getChannel())) {
            sessions.remove(event.getPlayer().getUniqueId());
        }
    }

    @EventHandler
    public void onPluginDisable(PluginDisableEvent event) {
        String name = event.getPlugin().getName();
        if (CmiSpeedAccess.CMI_PLUGIN_NAME.equals(name) || CmiSpeedAccess.CMILIB_PLUGIN_NAME.equals(name)) {
            sendRevocations();
            sessions.clear();
        }
    }

    private void handleMessage(Player player, byte[] message) {
        if (!isEnabled() || !player.isOnline()) {
            return;
        }

        BridgeProtocol.IncomingMessage incoming;
        try {
            incoming = BridgeProtocol.decodeIncoming(message);
        } catch (BridgeProtocol.ProtocolException | IllegalArgumentException ignored) {
            return;
        }

        switch (incoming) {
            case BridgeProtocol.Hello hello -> handleHello(player, hello);
            case BridgeProtocol.SpeedRequest request -> handleSpeedRequest(player, request);
        }
    }

    private void handleHello(Player player, BridgeProtocol.Hello hello) {
        UUID playerId = player.getUniqueId();
        long nowNanos = System.nanoTime();
        Long previousHello = lastHelloNanos.get(playerId);
        if (previousHello != null && nowNanos - previousHello < MINIMUM_HELLO_INTERVAL_NANOS) {
            return;
        }
        lastHelloNanos.put(playerId, nowNanos);

        long nowMillis = System.currentTimeMillis();
        long sessionId;
        do {
            sessionId = secureRandom.nextLong();
        } while (sessionId == 0L);
        Session session = new Session(
                sessionId,
                hello.nonce(),
                requestRateWindows.computeIfAbsent(
                        playerId,
                        ignored -> new RequestAdmissionState.RateWindow(MINIMUM_REQUEST_INTERVAL_NANOS)));
        sessions.put(playerId, session);
        sendSnapshot(player, session, nowMillis);
    }

    private void handleSpeedRequest(Player player, BridgeProtocol.SpeedRequest request) {
        UUID playerId = player.getUniqueId();
        Session session = sessions.get(playerId);
        long nowMillis = System.currentTimeMillis();
        if (session == null
                || session.sessionId != request.sessionId()) {
            return;
        }
        if (!session.requestAdmission.consumeRequestId(request.requestId())) {
            return;
        }

        long nowNanos = System.nanoTime();
        if (session.pendingRequestId != 0L) {
            if (session.deferredFailure == null
                    && session.requestAdmission.reserveSignedFailure()) {
                session.deferredFailure = request;
            }
            return;
        }
        RequestAdmissionState.Decision admission = session.requestAdmission.decide(nowNanos);
        if (admission == RequestAdmissionState.Decision.DROP) {
            return;
        }
        CmiSpeedAccess.AccessSnapshot access = liveAccess(player);
        if (admission == RequestAdmissionState.Decision.REJECT_WITH_SIGNED_FAILURE) {
            sendResult(player, session, access, request, BridgeProtocol.ResultStatus.FAILED, nowMillis);
            return;
        }

        if (!access.support().supported()) {
            sendResult(player, session, access, request, BridgeProtocol.ResultStatus.UNAVAILABLE, nowMillis);
            return;
        }
        if (!access.mayApply(session.lastGrant, request.preset(), nowMillis)) {
            BridgeProtocol.ResultStatus status = session.lastGrant != null
                    && session.lastGrant.movementType() != access.movementType()
                    ? BridgeProtocol.ResultStatus.FAILED
                    : BridgeProtocol.ResultStatus.DENIED;
            sendResult(player, session, access, request, status, nowMillis);
            return;
        }

        if (access.matches(request.preset())) {
            sendResult(
                    player,
                    session,
                    access,
                    request,
                    BridgeProtocol.ResultStatus.ALREADY_ACTIVE,
                    nowMillis);
            return;
        }

        BridgeProtocol.MovementType movementType = access.movementType();
        String command = "cmi " + movementType.command() + ' ' + request.preset().commandValue();
        if (player.hasPermission("cmi.command.silent")) {
            command += " -s";
        }

        boolean accepted;
        try {
            accepted = player.performCommand(command);
        } catch (RuntimeException exception) {
            getLogger().log(
                    Level.WARNING,
                    "CMI speed dispatch threw for player UUID " + player.getUniqueId()
                            + "; success was not acknowledged.",
                    exception);
            accepted = false;
        }
        if (!accepted) {
            sendResult(
                    player,
                    session,
                    liveAccess(player),
                    request,
                    BridgeProtocol.ResultStatus.FAILED,
                    System.currentTimeMillis());
            return;
        }

        session.pendingRequestId = request.requestId();
        getServer().getScheduler().runTask(
                this,
                () -> confirmResult(playerId, session, movementType, request));
    }

    private void confirmResult(
            UUID playerId,
            Session expectedSession,
            BridgeProtocol.MovementType movementType,
            BridgeProtocol.SpeedRequest request
    ) {
        Session currentSession = sessions.get(playerId);
        if (currentSession != expectedSession || currentSession.pendingRequestId != request.requestId()) {
            return;
        }
        currentSession.pendingRequestId = 0L;

        Player player = getServer().getPlayer(playerId);
        long nowMillis = System.currentTimeMillis();
        if (player == null || !player.isOnline()) {
            sessions.remove(playerId, currentSession);
            return;
        }

        CmiSpeedAccess.AccessSnapshot access = liveAccess(player);
        BridgeProtocol.ResultStatus status = currentSession.lastGrant.expiresAtEpochMillis() <= nowMillis
                ? BridgeProtocol.ResultStatus.FAILED
                : access.confirmationStatus(movementType, request.preset());
        sendResult(player, currentSession, access, request, status, nowMillis);
        flushDeferredFailures(player, currentSession);
    }

    private void flushDeferredFailures(Player player, Session session) {
        BridgeProtocol.SpeedRequest deferred = session.deferredFailure;
        session.deferredFailure = null;
        if (deferred == null || sessions.get(player.getUniqueId()) != session) {
            return;
        }
        sendResult(
                player,
                session,
                liveAccess(player),
                deferred,
                BridgeProtocol.ResultStatus.FAILED,
                System.currentTimeMillis());
    }

    private void heartbeat() {
        reportCmiStateIfChanged();
        long nowMillis = System.currentTimeMillis();
        sessions.entrySet().removeIf(entry -> {
            Session session = entry.getValue();
            Player player = getServer().getPlayer(entry.getKey());
            if (player == null || !player.isOnline()) {
                return true;
            }
            if (session.pendingRequestId == 0L) {
                sendSnapshot(player, session, nowMillis);
            }
            return false;
        });
        long nowNanos = System.nanoTime();
        lastHelloNanos.entrySet().removeIf(entry ->
                !sessions.containsKey(entry.getKey())
                        && nowNanos - entry.getValue() >= MINIMUM_HELLO_INTERVAL_NANOS);
        requestRateWindows.entrySet().removeIf(entry ->
                !sessions.containsKey(entry.getKey())
                        && entry.getValue().isExpired(nowNanos));
    }

    private CmiSpeedAccess.AccessSnapshot liveAccess(Player player) {
        return CmiSpeedAccess.evaluate(player, CmiSpeedAccess.supportState(getServer().getPluginManager()));
    }

    private void sendSnapshot(Player player, Session session, long nowMillis) {
        BridgeProtocol.SnapshotFields snapshot = createSnapshot(player, session, liveAccess(player), nowMillis);
        session.lastGrant = send(player, BridgeProtocol.encodeSnapshot(snapshot, privateKey)) ? snapshot : null;
    }

    private void sendRevocations() {
        if (privateKey == null) {
            return;
        }
        long nowMillis = System.currentTimeMillis();
        for (Map.Entry<UUID, Session> entry : sessions.entrySet()) {
            Player player = getServer().getPlayer(entry.getKey());
            Session session = entry.getValue();
            if (player == null || !player.isOnline()) {
                continue;
            }
            CmiSpeedAccess.AccessSnapshot revoked = CmiSpeedAccess.evaluate(
                    player, new CmiSpeedAccess.SupportState(false, "revoked"));
            BridgeProtocol.SnapshotFields unavailable = createSnapshot(player, session, revoked, nowMillis);
            send(player, BridgeProtocol.encodeSnapshot(unavailable, privateKey));
        }
    }

    private void sendResult(
            Player player,
            Session session,
            CmiSpeedAccess.AccessSnapshot access,
            BridgeProtocol.SpeedRequest request,
            BridgeProtocol.ResultStatus status,
            long nowMillis
    ) {
        BridgeProtocol.SnapshotFields snapshot = createSnapshot(player, session, access, nowMillis);
        BridgeProtocol.ResultFields result = new BridgeProtocol.ResultFields(
                snapshot.identity(),
                snapshot.sequence(),
                request.requestId(),
                status,
                snapshot.movementType(),
                snapshot.currentMultiplier(),
                snapshot.walkPresetMask(),
                snapshot.flyPresetMask(),
                snapshot.expiresAtEpochMillis());
        boolean sent = send(player, BridgeProtocol.encodeResult(result, privateKey));
        boolean retainsGrant = status == BridgeProtocol.ResultStatus.APPLIED
                || status == BridgeProtocol.ResultStatus.ALREADY_ACTIVE;
        session.lastGrant = sent && retainsGrant ? snapshot : null;
    }

    private BridgeProtocol.SnapshotFields createSnapshot(
            Player player,
            Session session,
            CmiSpeedAccess.AccessSnapshot access,
            long nowMillis
    ) {
        long messageExpiry = nowMillis + MESSAGE_VALIDITY_MILLIS;
        BridgeProtocol.Identity identity = new BridgeProtocol.Identity(
                keyId,
                session.helloNonce,
                session.sessionId,
                player.getUniqueId(),
                serverId,
                access.capabilityMask());
        return new BridgeProtocol.SnapshotFields(
                identity,
                session.nextSignedSequence(),
                access.walkPresetMask(),
                access.flyPresetMask(),
                access.movementType(),
                access.observedMultiplier(),
                messageExpiry);
    }

    private boolean send(Player player, byte[] message) {
        if (!player.getListeningPluginChannels().contains(BridgeProtocol.CHANNEL)) {
            return false;
        }
        try {
            player.sendPluginMessage(this, BridgeProtocol.CHANNEL, message);
            return true;
        } catch (IllegalArgumentException exception) {
            getLogger().log(
                    Level.FINE,
                    "A bounded bridge response could not be sent for player UUID " + player.getUniqueId(),
                    exception);
            return false;
        }
    }

    private String loadServerId() {
        String configured = getConfig().getString("server-id", "").trim();
        if (!SERVER_ID_PATTERN.matcher(configured).matches()) {
            throw new IllegalArgumentException(
                    "server-id must contain 1-64 ASCII letters, digits, dots, underscores, colons, or hyphens");
        }
        return configured;
    }

    private int loadKeyId() {
        int configured = getConfig().getInt("key-id", -1);
        if (configured < 0) {
            throw new IllegalArgumentException("key-id must be a non-negative integer pinned by the client");
        }
        return configured;
    }

    private void reportCmiStateIfChanged() {
        String current = CmiSpeedAccess.supportState(getServer().getPluginManager()).description();
        if (current.equals(lastCmiState)) {
            return;
        }
        lastCmiState = current;
        if (current.startsWith("supported:")) {
            getLogger().info("CMI speed capability is available (" + current.substring("supported:".length()) + ").");
        } else {
            getLogger().warning("CMI speed capability is unavailable (" + current + ").");
        }
    }

    private static final class Session {
        private final long sessionId;
        private final byte[] helloNonce;
        private final RequestAdmissionState requestAdmission;
        private long pendingRequestId;
        private long lastSignedSequence;
        private BridgeProtocol.SnapshotFields lastGrant;
        private BridgeProtocol.SpeedRequest deferredFailure;

        private Session(
                long sessionId,
                byte[] helloNonce,
                RequestAdmissionState.RateWindow requestRateWindow
        ) {
            this.sessionId = sessionId;
            this.helloNonce = helloNonce.clone();
            this.requestAdmission = new RequestAdmissionState(requestRateWindow);
        }

        private long nextSignedSequence() {
            if (lastSignedSequence == Long.MAX_VALUE) {
                throw new IllegalStateException("Signed message sequence exhausted");
            }
            return ++lastSignedSequence;
        }
    }
}
