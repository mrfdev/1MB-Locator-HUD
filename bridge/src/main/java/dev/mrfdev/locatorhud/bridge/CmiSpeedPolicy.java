package dev.mrfdev.locatorhud.bridge;

final class CmiSpeedPolicy {
    private static final String SUPPORTED_CMI_VERSION = "9.8.12.3";

    private CmiSpeedPolicy() {
    }

    static boolean isSupportedVersion(String version) {
        return SUPPORTED_CMI_VERSION.equals(version);
    }

    static int presetMaskForRange(String suffix) {
        // CMI grants 1x with the command permission. Higher limits are exact, never rounded.
        double limit;
        try {
            limit = Double.parseDouble(suffix);
        } catch (NumberFormatException ignored) {
            return BridgeProtocol.PRESET_ONE_X;
        }
        int mask = BridgeProtocol.PRESET_ONE_X;
        if (Double.isFinite(limit)) {
            for (BridgeProtocol.Preset preset : BridgeProtocol.Preset.values()) {
                if (preset.multiplier() <= limit) {
                    mask |= preset.maskBit();
                }
            }
        }
        return mask;
    }
}
