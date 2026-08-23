package dev.mrfdev.locatorhud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mrfdev.locatorhud.cmi.CmiSpeedProtocol;
import java.util.List;
import org.junit.jupiter.api.Test;

final class CmiSpeedHudRowTest {
    @Test
    void composesOnlySignedWalkPresetsInProtocolOrder() {
        CmiSpeedHudRow.Model model = CmiSpeedHudRow.compose(
            CmiSpeedProtocol.MovementType.WALK,
            2.5D,
            CmiSpeedProtocol.PRESET_ONE_X | CmiSpeedProtocol.PRESET_FIVE_X,
            CmiSpeedProtocol.PRESET_TWO_POINT_FIVE_X,
            true,
            false
        );

        assertEquals(
            List.of("CMI", "WALK", "2.5×", "[1×]", "[5×]"),
            texts(model.row())
        );
        assertEquals(6, model.buttonPartIndexes().get(CmiSpeedProtocol.Preset.ONE_X));
        assertEquals(8, model.buttonPartIndexes().get(CmiSpeedProtocol.Preset.FIVE_X));
        assertFalse(model.buttonPartIndexes().containsKey(
            CmiSpeedProtocol.Preset.TWO_POINT_FIVE_X
        ));
        assertTrue(model.interactive());
    }

    @Test
    void selectsFlyMaskAndRoundsSignedCurrentValueForDisplay() {
        CmiSpeedHudRow.Model model = CmiSpeedHudRow.compose(
            CmiSpeedProtocol.MovementType.FLY,
            2.345D,
            CmiSpeedProtocol.KNOWN_PRESET_MASK,
            CmiSpeedProtocol.PRESET_TWO_POINT_FIVE_X,
            true,
            false
        );

        assertEquals(List.of("CMI", "FLY", "2.35×", "[2.5×]"), texts(model.row()));
        assertEquals(
            List.of(CmiSpeedProtocol.Preset.TWO_POINT_FIVE_X),
            List.copyOf(model.buttonPartIndexes().keySet())
        );
    }

    @Test
    void keepsPendingAndReadOnlyPresetsNonInteractiveWithoutChangingCurrentState() {
        CmiSpeedHudRow.Model pending = CmiSpeedHudRow.compose(
            CmiSpeedProtocol.MovementType.WALK,
            1.0D,
            CmiSpeedProtocol.PRESET_ONE_X,
            0,
            true,
            true
        );
        CmiSpeedHudRow.Model readOnly = CmiSpeedHudRow.compose(
            CmiSpeedProtocol.MovementType.WALK,
            1.0D,
            0,
            0,
            false,
            false
        );

        assertEquals(List.of("CMI", "WALK", "1×", "[1×]"), texts(pending.row()));
        assertFalse(pending.interactive());
        assertEquals(List.of("CMI", "WALK", "1×"), texts(readOnly.row()));
        assertFalse(readOnly.interactive());
    }

    @Test
    void rejectsUnknownPresetBitsAndInvalidCurrentValues() {
        assertThrows(
            IllegalArgumentException.class,
            () -> CmiSpeedHudRow.compose(
                CmiSpeedProtocol.MovementType.WALK,
                1.0D,
                1 << 10,
                0,
                true,
                false
            )
        );
        assertThrows(
            IllegalArgumentException.class,
            () -> CmiSpeedHudRow.compose(
                CmiSpeedProtocol.MovementType.WALK,
                Double.NaN,
                0,
                0,
                false,
                false
            )
        );
    }

    private static List<String> texts(HudRow row) {
        return row.parts().stream()
            .filter(HudText.class::isInstance)
            .map(HudText.class::cast)
            .map(HudText::text)
            .toList();
    }
}
