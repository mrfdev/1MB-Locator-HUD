package dev.mrfdev.locatorhud.bridge;

import java.util.Locale;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachmentInfo;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;

final class CmiSpeedAccess {
    static final String BRIDGE_PERMISSION = "locatorhud.cmi-speed.use";

    static final String CMI_PLUGIN_NAME = "CMI";
    static final String CMILIB_PLUGIN_NAME = "CMILib";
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
        if (!pluginManager.isPluginEnabled(CMILIB_PLUGIN_NAME)) {
            return new SupportState(false, "cmilib-unavailable");
        }

        String version = cmi.getPluginMeta().getVersion().trim();
        if (!CmiSpeedPolicy.isSupportedVersion(version)) {
            return new SupportState(false, "unsupported-version:" + sanitizeVersion(version));
        }
        return new SupportState(true, "supported:" + sanitizeVersion(version));
    }

    static AccessSnapshot evaluate(Player player, SupportState support) {
        BridgeProtocol.MovementType movementType = player.isFlying()
                ? BridgeProtocol.MovementType.FLY
                : BridgeProtocol.MovementType.WALK;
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

    private static double observedMultiplier(Player player, BridgeProtocol.MovementType movementType) {
        float paperSpeed = movementType == BridgeProtocol.MovementType.FLY
                ? player.getFlySpeed()
                : player.getWalkSpeed();
        return movementType.toMultiplier(paperSpeed);
    }

    private static int presetMask(Player player, BridgeProtocol.MovementType movementType) {
        if (!player.hasPermission(movementType.commandPermission())) {
            return 0;
        }

        String prefix = movementType.rangePermissionPrefix();
        if (player.hasPermission(prefix + "*")) {
            return BridgeProtocol.PRESET_ONE_X | BridgeProtocol.PRESET_TWO_POINT_FIVE_X | BridgeProtocol.PRESET_FIVE_X;
        }

        int mask = BridgeProtocol.PRESET_ONE_X;
        for (PermissionAttachmentInfo permission : player.getEffectivePermissions()) {
            if (!permission.getValue()) {
                continue;
            }
            String node = permission.getPermission().toLowerCase(Locale.ROOT);
            if (!node.startsWith(prefix)) {
                continue;
            }
            mask |= CmiSpeedPolicy.presetMaskForRange(node.substring(prefix.length()));
        }
        return mask;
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
        AccessSnapshot {
            // Paper allows reverse speeds. Protocol v1 cannot express them or a non-finite readback.
            if (!Double.isFinite(observedMultiplier) || observedMultiplier < 0.0D
                    || observedMultiplier > movementType.toMultiplier(1.0F)) {
                support = new SupportState(false, "invalid-paper-speed");
                capabilityMask = 0;
                walkPresetMask = 0;
                flyPresetMask = 0;
                observedMultiplier = 0.0D;
            }
        }

        boolean mayApply(BridgeProtocol.SnapshotFields grant, BridgeProtocol.Preset preset, long nowMillis) {
            // Version 1 requests carry a preset but no movement type. Never retarget a stale click.
            if (grant == null || grant.expiresAtEpochMillis() <= nowMillis || grant.movementType() != movementType) {
                return false;
            }
            int granted = movementType == BridgeProtocol.MovementType.FLY
                    ? grant.flyPresetMask()
                    : grant.walkPresetMask();
            return (granted & preset.maskBit()) != 0 && permits(preset);
        }

        private boolean permits(BridgeProtocol.Preset preset) {
            int presets = movementType == BridgeProtocol.MovementType.FLY ? flyPresetMask : walkPresetMask;
            return support.supported()
                    && (capabilityMask & BridgeProtocol.CAPABILITY_SET) != 0
                    && (presets & preset.maskBit()) != 0;
        }

        boolean matches(BridgeProtocol.Preset preset) {
            return Math.abs(observedMultiplier - preset.multiplier()) <= EPSILON;
        }

        BridgeProtocol.ResultStatus confirmationStatus(
                BridgeProtocol.MovementType requestedMovement,
                BridgeProtocol.Preset preset
        ) {
            if (!support.supported()) {
                return BridgeProtocol.ResultStatus.UNAVAILABLE;
            }
            if (movementType != requestedMovement) {
                return BridgeProtocol.ResultStatus.FAILED;
            }
            if (!permits(preset)) {
                return BridgeProtocol.ResultStatus.DENIED;
            }
            return matches(preset) ? BridgeProtocol.ResultStatus.APPLIED : BridgeProtocol.ResultStatus.FAILED;
        }
    }
}
