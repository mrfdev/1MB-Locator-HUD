package dev.mrfdev.locatorhud;

import com.mojang.blaze3d.platform.InputConstants;
import dev.mrfdev.locatorhud.PanelGeometry.Offset;
import dev.mrfdev.locatorhud.PanelGeometry.Placement;
import dev.mrfdev.locatorhud.config.BackgroundOpacity;
import dev.mrfdev.locatorhud.config.ColorPalette;
import dev.mrfdev.locatorhud.config.HudCorner;
import dev.mrfdev.locatorhud.config.LocatorHudConfig;
import dev.mrfdev.locatorhud.config.LocatorHudConfigScreen;
import dev.mrfdev.locatorhud.config.LocatorHudPanelPlacementScreen;
import dev.mrfdev.locatorhud.config.LocatorHudSettings;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

/** Exercises real HUD bounds and FPS dragging in an isolated singleplayer world. */
public final class LocatorHudFpsSmokeTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        LocatorHudConfig config = context.computeOnClient(client -> LocatorHudClient.instance().config());
        LocatorHudSettings original = context.computeOnClient(client -> config.snapshot());
        try (var world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            context.runOnClient(client -> {
                config.applySettings(LocatorHudSettings.defaults());
                config.setMainPanelPlacement(HudCorner.TOP_LEFT, Offset.ZERO);
                config.setDetailsPanelPlacement(HudCorner.TOP_LEFT, Offset.ZERO);
                config.setDetailsHudScale(HudScale.NORMAL);
                config.setDetailsBackgroundOpacity(BackgroundOpacity.BALANCED);
                config.setPalette(ColorPalette.EMBER);
                config.setWorldNameDisplay(WorldNameDisplay.IN_FRONT);
                config.setPrecision(CoordinatePrecision.NONE);
                config.setViewAnglesEnabled(true);
                config.setBiomeEnabled(true);
            });

            for (FpsDisplay mode : FpsDisplay.values()) {
                context.runOnClient(client -> config.setFpsDisplay(mode));
                context.waitTicks(5);
                context.runOnClient(client -> {
                    HudPanelPlacements.Snapshot panels = LocatorHudClient.instance().panelPlacements().snapshot();
                    require(panels.main() != null && panels.details() != null, "Main/details did not render");
                    require((panels.fps() != null) == (mode == FpsDisplay.SEPARATE_PANEL),
                        "Separate FPS panel visibility disagreed with " + mode);
                    if (panels.fps() != null) {
                        require(panels.fps().x() + panels.fps().width() + PanelGeometry.STACKED_PANEL_GAP
                            == panels.details().x(), "FPS was not immediately before details");
                        require(panels.fps().y() == panels.details().y(), "FPS/details were not aligned");
                        require(panels.fps().y() >= panels.main().y() + panels.main().height(),
                            "FPS overlapped the main panel");
                    }
                });
                context.takeScreenshot("fps-" + mode.name().toLowerCase(java.util.Locale.ROOT));
            }

            context.runOnClient(client -> {
                HudPanelPlacements placements = LocatorHudClient.instance().panelPlacements();
                Placement fps = placements.snapshot().fps();
                LocatorHudPanelPlacementScreen editor = new LocatorHudPanelPlacementScreen(
                    new LocatorHudConfigScreen(null), config, placements
                );
                client.gui.setScreen(editor);
                MouseButtonInfo left = new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0);
                MouseButtonEvent grab = new MouseButtonEvent(fps.x() + 3, fps.y() + 3, left);
                MouseButtonEvent drop = new MouseButtonEvent(fps.x() + 23, fps.y() + 13, left);
                require(editor.mouseClicked(grab, false), "FPS panel could not be selected");
                require(editor.mouseDragged(drop, 20, 10), "FPS panel could not be dragged");
                require(editor.mouseReleased(drop), "FPS panel drag did not end");
                require(config.settingsView().fpsPanelDetached(), "Dragging did not detach FPS");
                require(config.settingsView().detailsPanelOffset().equals(Offset.ZERO),
                    "Dragging FPS changed the details placement setting");
                config.resetPanelPlacements();
                require(!config.settingsView().fpsPanelDetached(), "Reset positions did not redock FPS");
                client.gui.setScreen(null);
                config.setMainPanelEnabled(false);
                config.setDetailsPanelEnabled(false);
            });
            context.waitTicks(5);
            context.runOnClient(client -> {
                HudPanelPlacements.Snapshot panels = LocatorHudClient.instance().panelPlacements().snapshot();
                require(panels.main() == null && panels.details() == null && panels.fps() != null,
                    "Separate FPS did not work with both other panels disabled");
                config.setFpsDisplay(FpsDisplay.OFF);
            });
            context.waitTicks(5);
            context.runOnClient(client -> require(
                LocatorHudClient.instance().panelPlacements().snapshot().fps() == null,
                "Off did not hide the FPS panel"
            ));
        } finally {
            context.runOnClient(client -> config.applySettings(original));
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
