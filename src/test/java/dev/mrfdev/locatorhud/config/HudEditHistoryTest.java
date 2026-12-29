package dev.mrfdev.locatorhud.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mrfdev.locatorhud.ConfigOption;
import dev.mrfdev.locatorhud.PanelGeometry.Offset;
import dev.mrfdev.locatorhud.PanelWidth;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

final class HudEditHistoryTest {
    @Test
    void ignoresNavigationAndTracksWholePresetAndRevertAsSingleEdits() {
        LocatorHudSettings settings = LocatorHudSettings.defaults();
        settings.setPalette(ColorPalette.GOLD);
        HudEditHistory edits = new HudEditHistory(settings);
        settings.setConfigTab(ConfigOption.Tab.SETUP);
        assertFalse(edits.record(settings));
        assertFalse(edits.canUndo());
        settings.setPalette(ColorPalette.OCEAN);
        assertTrue(edits.record(settings));
        LocatorHudSettings builder = LocatorHudPreset.BUILDER.applyTo(settings);
        assertTrue(edits.record(builder));
        builder.setTargetBlockEnabled(false);
        assertTrue(edits.canRevert());
        assertEquals(ColorPalette.GOLD, edits.revert().palette());
        assertFalse(edits.canRevert());
        assertTrue(edits.undo().targetBlockEnabled());
        assertFalse(edits.canUndo());
        assertTrue(edits.canRevert());
    }

    @Test
    void changedFilterIncludesOnlyHudValuesAndUndoReversesPairedWidthRepair() {
        LocatorHudSettings defaults = LocatorHudSettings.defaults();
        LocatorHudSettings settings = defaults.copy();
        settings.setConfigTab(ConfigOption.Tab.LOCATION);
        settings.setMainPanelMaximumWidth(PanelWidth.PX_120);
        HudEditHistory edits = new HudEditHistory(settings);
        settings.setMainPanelMinimumWidth(PanelWidth.PX_320);
        edits.record(settings);
        assertEquals(PanelWidth.PX_320, settings.mainPanelMaximumWidth());
        assertEquals(Map.of(ConfigOption.Group.MAIN, List.of(ConfigOption.MAIN_MIN, ConfigOption.MAIN_MAX)),
            ConfigOption.visible(ConfigOption.Tab.SETUP, "", key -> key, settings, defaults));
        LocatorHudSettings undone = edits.undo();
        assertEquals(PanelWidth.PX_120, undone.mainPanelMaximumWidth());
        assertEquals(PanelWidth.AUTO, undone.mainPanelMinimumWidth());
        assertFalse(edits.canRevert());
        undone.setFpsPanelPlacement(HudCorner.TOP_RIGHT, new Offset(-2, 0));
        assertTrue(edits.record(undone));
        assertTrue(ConfigOption.PLACEMENT.differs(undone, defaults));
        assertFalse(edits.undo().fpsPanelDetached());
    }
}
