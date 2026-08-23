package dev.mrfdev.locatorhud.bridge;

import java.util.Locale;
import java.util.regex.Pattern;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachmentInfo;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;

final class CmiSpeedAccess {
    static final String BRIDGE_PERMISSION = "locatorhud.cmi-speed.use";

    private static final String CMI_PLUGIN_NAME = "CMI";
    private static final Pattern SUPPORTED_CMI_VERSION = Pattern.compile("^9\\.8\\.9\\.[0-9]+$");
    private static final double EPSILON = 0.0001D;

    private CmiSpeedAccess() {
    }

    static SupportState supportState(PluginManager pluginManager) {
        Plugin cmi = pluginManager.getPlugin(CMI_PLUGIN_NAME);
        if (cmi == null) {
            return new SupportState(false, "absent");
        }
        if (!cmi.isEnabled()) {
            return new SupportState(false, "disabled");
        }

        String version = cmi.getPluginMeta().getVersion().trim();
        if (!SUPPORTED_CMI_VERSION.matcher(version).matches()) {
            return new SupportState(false, "unsupported-version:" + sanitizeVersion(version));
        }
        return new SupportState(true, "supported:" + sanitizeVersion(version));
    }

    static AccessSnapshot evaluate(
            Player player,
            PluginManager pluginManager,
            BridgeProtocol.MovementType movementType
    ) {
        SupportState support = supportState(pluginManager);
        int walkPresets = 0;
        int flyPresets = 0;
        if (support.supported() && player.hasPermission(BRIDGE_PERMISSION)) {
            walkPresets = presetMask(player, BridgeProtocol.MovementType.WALK);
            flyPresets = presetMask(player, BridgeProtocol.MovementType.FLY);
        }
        int capabilities = walkPresets == 0 && flyPresets == 0
                ? 0
                : BridgeProtocol.CAPABILITY_READ | BridgeProtocol.CAPABILITY_SET;

        return new AccessSnapshot(
                support,
                capabilities,
                walkPresets,
                flyPresets,
                movementType,
                observedMultiplier(player, movementType));
    }

    static boolean mayApply(
            Player player,
            PluginManager pluginManager,
            BridgeProtocol.MovementType movementType,
            BridgeProtocol.Preset preset
    ) {
        return supportState(pluginManager).supported()
                && player.hasPermission(BRIDGE_PERMISSION)
                && hasCommandAccess(player, movementType)
                && isRangeAllowed(player, movementType, preset.multiplier());
    }

    static double observedMultiplier(Player player, BridgeProtocol.MovementType movementType) {
        float paperSpeed = movementType == BridgeProtocol.MovementType.FLY
                ? player.getFlySpeed()
                : player.getWalkSpeed();
        return paperSpeed * movementType.paperScale();
    }

    static boolean approximately(double left, double right) {
        return Math.abs(left - right) <= EPSILON;
    }

    private static int presetMask(Player player, BridgeProtocol.MovementType movementType) {
        if (!hasCommandAccess(player, movementType)) {
            return 0;
        }
        int result = 0;
        for (BridgeProtocol.Preset preset : BridgeProtocol.Preset.values()) {
            if (isRangeAllowed(player, movementType, preset.multiplier())) {
                result |= preset.maskBit();
            }
        }
        return result;
    }

    private static boolean hasCommandAccess(Player player, BridgeProtocol.MovementType movementType) {
        return player.hasPermission(movementType.commandPermission());
    }

    private static boolean isRangeAllowed(
            Player player,
            BridgeProtocol.MovementType movementType,
            double requested
    ) {
        if (requested <= 1.0D + EPSILON) {
            return true;
        }

        String prefix = movementType.rangePermissionPrefix();
        if (player.hasPermission(prefix + "*")) {
            return true;
        }

        double maximum = 1.0D;
        for (PermissionAttachmentInfo permission : player.getEffectivePermissions()) {
            if (!permission.getValue()) {
                continue;
            }
            String node = permission.getPermission().toLowerCase(Locale.ROOT);
            if (!node.startsWith(prefix)) {
                continue;
            }
            String suffix = node.substring(prefix.length());
            try {
                maximum = Math.max(maximum, Double.parseDouble(suffix));
            } catch (NumberFormatException ignored) {
                // CMI itself ignores non-numeric range suffixes other than its wildcard.
            }
        }
        return maximum + EPSILON >= requested;
    }

    private static String sanitizeVersion(String version) {
        String sanitized = version.replaceAll("[^0-9A-Za-z.+_-]", "?");
        return sanitized.substring(0, Math.min(sanitized.length(), 48));
    }

    record SupportState(boolean supported, String description) {
    }

    record AccessSnapshot(
            SupportState support,
            int capabilityMask,
            int walkPresetMask,
            int flyPresetMask,
            BridgeProtocol.MovementType movementType,
            double observedMultiplier
    ) {
    }
}
