package dev.mrfdev.locatorhud;

import dev.mrfdev.locatorhud.cmi.CmiSpeedProtocol;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Environment-neutral composition of one signed CMI speed HUD row. */
public final class CmiSpeedHudRow {
    private static final int FIELD_GAP = 4;
    private static final int PRESET_GAP = 5;

    private CmiSpeedHudRow() {
    }

    public static Model compose(
        CmiSpeedProtocol.MovementType movementType,
        double currentMultiplier,
        int walkPresetMask,
        int flyPresetMask,
        boolean canSet,
        boolean pending
    ) {
        Objects.requireNonNull(movementType, "movementType");
        if (!Double.isFinite(currentMultiplier) || currentMultiplier < 0.0D) {
            throw new IllegalArgumentException("currentMultiplier must be finite and non-negative");
        }
        int presetMask = movementType == CmiSpeedProtocol.MovementType.WALK
            ? walkPresetMask
            : flyPresetMask;
        if ((presetMask & ~CmiSpeedProtocol.KNOWN_PRESET_MASK) != 0) {
            throw new IllegalArgumentException("preset mask contains unknown bits");
        }

        List<HudRowPart> parts = new ArrayList<>();
        parts.add(HudText.of("CMI", HudTextRole.SECONDARY));
        parts.add(new HudGap(FIELD_GAP));
        parts.add(HudText.of(movementType.name(), HudTextRole.ACCENT));
        parts.add(new HudGap(FIELD_GAP));
        parts.add(HudText.of(formatMultiplier(currentMultiplier), HudTextRole.PRIMARY));

        Map<CmiSpeedProtocol.Preset, Integer> buttonPartIndexes = new EnumMap<>(
            CmiSpeedProtocol.Preset.class
        );
        HudTextRole buttonRole = canSet && !pending
            ? HudTextRole.ACCENT
            : HudTextRole.SECONDARY;
        for (CmiSpeedProtocol.Preset preset : CmiSpeedProtocol.Preset.values()) {
            if ((presetMask & preset.maskBit()) == 0) {
                continue;
            }
            parts.add(new HudGap(PRESET_GAP));
            buttonPartIndexes.put(preset, parts.size());
            parts.add(HudText.of('[' + presetLabel(preset) + ']', buttonRole));
        }
        return new Model(
            new HudRow(parts),
            buttonPartIndexes,
            canSet && !pending
        );
    }

    public static String presetLabel(CmiSpeedProtocol.Preset preset) {
        return switch (Objects.requireNonNull(preset, "preset")) {
            case ONE_X -> "1×";
            case TWO_POINT_FIVE_X -> "2.5×";
            case FIVE_X -> "5×";
        };
    }

    public static String formatMultiplier(double multiplier) {
        if (!Double.isFinite(multiplier) || multiplier < 0.0D) {
            throw new IllegalArgumentException("multiplier must be finite and non-negative");
        }
        BigDecimal rounded = BigDecimal.valueOf(multiplier).setScale(2, RoundingMode.HALF_UP);
        return rounded.stripTrailingZeros().toPlainString() + '×';
    }

    public record Model(
        HudRow row,
        Map<CmiSpeedProtocol.Preset, Integer> buttonPartIndexes,
        boolean interactive
    ) {
        public Model {
            row = Objects.requireNonNull(row, "row");
            buttonPartIndexes = Map.copyOf(Objects.requireNonNull(
                buttonPartIndexes,
                "buttonPartIndexes"
            ));
        }
    }
}
