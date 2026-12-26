package dev.mrfdev.locatorhud.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mrfdev.locatorhud.FpsDisplay;
import dev.mrfdev.locatorhud.PanelGeometry.Offset;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class FpsSettingsTest {
    @TempDir
    Path directory;

    @Test
    void oldMissingNullAndUnknownFpsSettingsDefaultToOff() throws IOException {
        Path path = this.directory.resolve("locator-hud.json");
        LocatorHudConfigStore store = new LocatorHudConfigStore(path);
        assertSame(FpsDisplay.OFF, store.load().settings().fpsDisplay());
        for (String field : new String[] {"", ", \"fpsDisplay\": null", ", \"fpsDisplay\": \"NEW_MODE\""}) {
            Files.writeString(path, "{\"schemaVersion\": 2, \"biomeEnabled\": true" + field + "}");
            LocatorHudSettings settings = store.load().settings();
            assertSame(FpsDisplay.OFF, settings.fpsDisplay());
            assertTrue(settings.biomeEnabled());
            assertFalse(settings.fpsPanelDetached());
        }
    }

    @Test
    void everyFpsModeSurvivesCopyPersistenceAndSavedSetupRestore() {
        LocatorHudConfigStore store = new LocatorHudConfigStore(this.directory.resolve("config.json"));
        LocatorHudSavedSetupStore savedStore = new LocatorHudSavedSetupStore(
            this.directory.resolve("saved.json")
        );
        for (FpsDisplay mode : FpsDisplay.values()) {
            LocatorHudSettings settings = LocatorHudSettings.defaults();
            settings.setFpsDisplay(mode);
            settings.setFpsPanelPlacement(HudCorner.BOTTOM_LEFT, new Offset(20, -12));
            assertTrue(store.save(settings.copy()).wasSaved());
            assertTrue(savedStore.save(settings.copy()).wasSaved());

            LocatorHudSettings restored = LocatorHudSettings.defaults();
            restored.replaceWith(savedStore.load().settings().orElseThrow());
            for (LocatorHudSettings result : new LocatorHudSettings[] {
                settings.copy(), store.load().settings(), restored
            }) {
                assertSame(mode, result.fpsDisplay());
                assertTrue(result.fpsPanelDetached());
                assertSame(HudCorner.BOTTOM_LEFT, result.fpsCorner());
                assertEquals(new Offset(20, -12), result.fpsPanelOffset());
            }
        }
    }

    @Test
    void resetRedocksFpsWithoutChangingItsDisplayChoiceOrTheSavedCopy() {
        LocatorHudSettings settings = LocatorHudSettings.defaults();
        settings.setFpsDisplay(FpsDisplay.SEPARATE_PANEL);
        settings.setFpsPanelPlacement(HudCorner.BOTTOM_RIGHT, new Offset(500, -500));
        LocatorHudSettings saved = settings.copy();

        assertEquals(new Offset(64, -64), settings.fpsPanelOffset());
        settings.resetFpsPanelPlacement();

        assertFalse(settings.fpsPanelDetached());
        assertSame(FpsDisplay.SEPARATE_PANEL, settings.fpsDisplay());
        assertEquals(Offset.ZERO, settings.fpsPanelOffset());
        assertTrue(saved.fpsPanelDetached());
        assertEquals(new Offset(64, -64), saved.fpsPanelOffset());
    }

    @Test
    void invalidSavedCornerRedocksThePanelAndExcessiveOffsetsAreClamped() throws IOException {
        Path path = this.directory.resolve("config.json");
        Files.writeString(path, """
            {"schemaVersion": 2, "fpsDisplay": "SEPARATE_PANEL", "fpsPanelDetached": true,
             "fpsCorner": "INVALID", "fpsPanelOffsetX": 500, "fpsPanelOffsetY": -500}
            """);
        LocatorHudSettings settings = new LocatorHudConfigStore(path).load().settings();
        assertSame(FpsDisplay.SEPARATE_PANEL, settings.fpsDisplay());
        assertFalse(settings.fpsPanelDetached());
        assertSame(HudCorner.TOP_RIGHT, settings.fpsCorner());
        assertEquals(Offset.ZERO, settings.fpsPanelOffset());
    }
}
