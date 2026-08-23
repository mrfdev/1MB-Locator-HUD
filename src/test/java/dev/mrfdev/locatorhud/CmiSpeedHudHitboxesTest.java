package dev.mrfdev.locatorhud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mrfdev.locatorhud.CmiSpeedHudHitboxes.LocalPresetSpan;
import dev.mrfdev.locatorhud.CmiSpeedHudHitboxes.PresetHitbox;
import dev.mrfdev.locatorhud.cmi.CmiSpeedProtocol;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

final class CmiSpeedHudHitboxesTest {
    @Test
    void convertsFinalRowSpansToScaledGuiCoordinates() {
        List<PresetHitbox> hitboxes = CmiSpeedHudHitboxes.toGuiSpace(
            new PanelGeometry.Placement(10, 20, 100, 40),
            1.25D,
            6,
            9,
            List.of(
                new LocalPresetSpan(CmiSpeedProtocol.Preset.ONE_X, 12, 18),
                new LocalPresetSpan(CmiSpeedProtocol.Preset.FIVE_X, 40, 16)
            )
        );

        assertEquals(
            new PresetHitbox(CmiSpeedProtocol.Preset.ONE_X, 25.0D, 27.5D, 47.5D, 38.75D),
            hitboxes.getFirst()
        );
        assertEquals(
            new PresetHitbox(CmiSpeedProtocol.Preset.FIVE_X, 60.0D, 27.5D, 80.0D, 38.75D),
            hitboxes.getLast()
        );
    }

    @Test
    void usesHalfOpenEdgesSoAdjacentTargetsCannotBothMatch() {
        PresetHitbox hitbox = new PresetHitbox(
            CmiSpeedProtocol.Preset.TWO_POINT_FIVE_X,
            10.0D,
            20.0D,
            30.0D,
            40.0D
        );

        assertTrue(hitbox.contains(10.0D, 20.0D));
        assertTrue(hitbox.contains(29.999D, 39.999D));
        assertFalse(hitbox.contains(30.0D, 25.0D));
        assertFalse(hitbox.contains(15.0D, 40.0D));
    }

    @Test
    void defensivelyCopiesSpansAndRejectsInvalidGeometry() {
        List<LocalPresetSpan> spans = new ArrayList<>(List.of(
            new LocalPresetSpan(CmiSpeedProtocol.Preset.ONE_X, 1, 2)
        ));
        List<PresetHitbox> hitboxes = CmiSpeedHudHitboxes.toGuiSpace(
            new PanelGeometry.Placement(0, 0, 10, 10),
            1.0D,
            0,
            9,
            spans
        );
        spans.clear();

        assertEquals(1, hitboxes.size());
        assertThrows(UnsupportedOperationException.class, () -> hitboxes.clear());
        assertThrows(
            IllegalArgumentException.class,
            () -> new LocalPresetSpan(CmiSpeedProtocol.Preset.ONE_X, 0, 0)
        );
        assertThrows(
            IllegalArgumentException.class,
            () -> CmiSpeedHudHitboxes.toGuiSpace(
                new PanelGeometry.Placement(0, 0, 10, 10),
                0.0D,
                0,
                9,
                List.of()
            )
        );
    }
}
