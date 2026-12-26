package dev.mrfdev.locatorhud;

import com.terraformersmc.modmenu.ModMenu;
import com.terraformersmc.modmenu.api.ModMenuApi;
import dev.mrfdev.locatorhud.config.BackgroundOpacity;
import dev.mrfdev.locatorhud.config.ColorPalette;
import dev.mrfdev.locatorhud.config.HudCorner;
import dev.mrfdev.locatorhud.config.LocatorHudConfig;
import dev.mrfdev.locatorhud.config.LocatorHudConfigScreen;
import dev.mrfdev.locatorhud.config.LocatorHudPanelPlacementScreen;
import dev.mrfdev.locatorhud.config.LocatorHudPreset;
import dev.mrfdev.locatorhud.config.LocatorHudSettingsView;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.LockSupport;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluids;

public final class LocatorHudClientSmokeTest implements FabricClientGameTest {
    private static final String UI_SOAK_ITERATIONS_PROPERTY = "locatorhud.uiSoakIterations";
    private static final int MAX_UI_SOAK_ITERATIONS = 10_000;
    private static final int UI_SOAK_GC_ATTEMPTS = 20;
    private static final long UI_SOAK_GC_PAUSE_NANOS = 25_000_000L;

    @Override
    public void runTest(ClientGameTestContext context) {
        FabricLoader loader = FabricLoader.getInstance();
        require(loader.isModLoaded("locatorhud"), "Locator HUD was not loaded");
        require(loader.isModLoaded("fabric-api"), "Fabric API was not loaded");

        boolean expectedModMenu = Boolean.getBoolean("locatorhud.expectModMenu");
        boolean actualModMenu = loader.isModLoaded("modmenu");
        require(
            actualModMenu == expectedModMenu,
            "Expected Mod Menu loaded=" + expectedModMenu + ", found " + actualModMenu
        );
        int uiSoakIterations = uiSoakIterations();

        context.runOnClient(client -> {
            require(client != null, "Minecraft client was unavailable");
            verifyOptionValueTranslations();
            verifyFluidTarget(Fluids.WATER, "water");
            verifyFluidTarget(Fluids.LAVA, "lava");
            require(!CrosshairTargetSampler.describeFluid(Fluids.EMPTY.defaultFluidState()).hasValue(),
                "Empty fluid produced a target");
            Screen previousScreen = client.gui.screen();
            try {
                if (actualModMenu) {
                    verifyModMenuSettings(client, previousScreen);
                    client.gui.setScreen(previousScreen);
                }
                KeyMapping settingsKey = KeyMapping.get("key.locatorhud.open_settings");
                require(settingsKey != null, "Open-settings key mapping was not registered");
                require(settingsKey.isUnbound(), "Open-settings key did not default to unbound");

                LocatorHudConfig config = LocatorHudClient.instance().config();
                LocatorHudSettingsView settings = config.settingsView();
                config.setBiomeThemeOverrideEnabled(false);
                config.setAccessibilitySettingsEnabled(false);
                config.setMainPanelMinimumWidth(PanelWidth.AUTO);
                config.setMainPanelMaximumWidth(PanelWidth.AUTO);
                config.setDetailsPanelMinimumWidth(PanelWidth.AUTO);
                config.setDetailsPanelMaximumWidth(PanelWidth.AUTO);
                config.setFpsDisplay(FpsDisplay.OFF);
                LocatorHudKeyMappings.openSettings(client);
                require(
                    client.gui.screen() instanceof LocatorHudConfigScreen,
                    "Open-settings action did not show the configuration screen"
                );
                LocatorHudConfigScreen screen = (LocatorHudConfigScreen) client.gui.screen();
                CycleButton<FpsDisplay> fpsButton = findFpsButton(screen);
                require(fpsButton.getValue() == FpsDisplay.OFF, "FPS did not start Off");
                for (FpsDisplay expected : List.of(
                    FpsDisplay.BEFORE_DIRECTION, FpsDisplay.BEFORE_DETAILS,
                    FpsDisplay.SEPARATE_PANEL, FpsDisplay.OFF
                )) {
                    cycleForward(fpsButton, 1);
                    require(settings.fpsDisplay() == expected, "FPS choice did not persist: " + expected);
                }
                LocatorHudKeyMappings.openSettings(client);
                require(
                    client.gui.screen() == screen,
                    "Open-settings action nested another configuration screen"
                );

                CycleButton<ConfigScreenLayout.Style> layoutButton = findLayoutButton(screen);
                require(
                    layoutButton.getValue() == ConfigScreenLayout.Style.GROUPED,
                    "Configuration screen did not default to the existing Grouped layout"
                );
                require(
                    layoutButton.getX() == 6 && layoutButton.getY() == 6,
                    "Layout selector was not positioned in the top-left"
                );
                boolean wideLayout = screen.width >= ConfigScreenLayout.TWO_COLUMN_THRESHOLD;
                if (wideLayout) {
                    require(
                        findCoordinateDisplayButton(screen).getY()
                            > findBooleanButton(screen, "option.locatorhud.enabled").getY(),
                        "Grouped layout did not keep General ahead of the panel controls"
                    );
                }

                cycleForward(layoutButton, 1);
                layoutButton = findLayoutButton(screen);
                require(
                    layoutButton.getValue() == ConfigScreenLayout.Style.PANELS_FIRST,
                    "Layout selector did not switch to Panels first"
                );
                if (wideLayout) {
                    require(
                        findCoordinateDisplayButton(screen).getY()
                            < findBooleanButton(screen, "option.locatorhud.enabled").getY(),
                        "Panels-first layout did not move panel controls ahead of General"
                    );
                }

                cycleForward(layoutButton, 1);
                layoutButton = findLayoutButton(screen);
                require(
                    layoutButton.getValue() == ConfigScreenLayout.Style.SECTION_COLUMNS,
                    "Layout selector did not switch to Section columns"
                );
                if (wideLayout) {
                    require(
                        findBooleanButton(screen, "option.locatorhud.enabled").getX()
                            < findPresetButton(screen).getX(),
                        "Section-columns layout did not split General and Setup"
                    );
                }

                cycleForward(layoutButton, 1);
                layoutButton = findLayoutButton(screen);
                require(
                    layoutButton.getValue() == ConfigScreenLayout.Style.SINGLE_COLUMN,
                    "Layout selector did not switch to Single column"
                );
                if (wideLayout) {
                    CycleButton<CoordinateDisplayMode> mainControl =
                        findCoordinateDisplayButton(screen);
                    CycleButton<TargetNameMode> detailsControl = findTargetNameModeButton(screen);
                    require(
                        mainControl.getX() == detailsControl.getX()
                            && mainControl.getWidth() == detailsControl.getWidth(),
                        "Single-column layout did not align the panel sections"
                    );
                }

                cycleForward(layoutButton, 1);
                require(
                    findLayoutButton(screen).getValue() == ConfigScreenLayout.Style.GROUPED,
                    "Layout selector did not cycle back to Grouped"
                );

                CycleButton<Boolean> accessibilityButton = findBooleanButton(
                    screen,
                    "option.locatorhud.accessibility_settings"
                );
                require(!accessibilityButton.getValue(), "Accessibility did not default to off");
                cycleForward(accessibilityButton, 1);
                require(
                    settings.accessibilitySettingsEnabled(),
                    "Accessibility control did not update the configuration"
                );
                config.setHudScale(HudScale.HUGE);
                accessibilityButton = findBooleanButton(
                    screen,
                    "option.locatorhud.accessibility_settings"
                );
                cycleForward(accessibilityButton, 1);
                require(
                    !settings.accessibilitySettingsEnabled(),
                    "Accessibility control did not turn off"
                );
                require(
                    settings.hudScale() == HudScale.NORMAL,
                    "Turning off accessibility did not return an oversized panel to 100%"
                );

                Checkbox magicCheckbox = findMagicCheckbox(screen);
                require(!magicCheckbox.selected(), "Biome-aware colors did not default to off");
                magicCheckbox.onPress(null);
                require(
                    settings.biomeThemeOverrideEnabled(),
                    "Biome-aware colors checkbox did not update the configuration"
                );

                List<CycleButton<PanelWidth>> widthButtons = findPanelWidthButtons(screen);
                CycleButton<PanelWidth> mainMinimumWidth = widthButtons.get(0);
                CycleButton<PanelWidth> mainMaximumWidth = widthButtons.get(1);
                cycleForward(mainMaximumWidth, 2);
                cycleForward(mainMinimumWidth, 4);
                require(
                    settings.mainPanelWidthLimits().equals(
                        new PanelWidthLimits(PanelWidth.PX_240, PanelWidth.PX_240)
                    ),
                    "Crossed main width controls did not repair the companion bound"
                );
                require(
                    mainMinimumWidth.getValue() == PanelWidth.PX_240
                        && mainMaximumWidth.getValue() == PanelWidth.PX_240,
                    "Repaired main width bounds were not reflected by both controls"
                );

                CycleButton<LocatorHudPreset> presetButton = findPresetButton(screen);
                presetButton.mouseScrolled(0.0, 0.0, 0.0, -1.0);
                presetButton.mouseScrolled(0.0, 0.0, 0.0, -1.0);
                require(
                    presetButton.getValue() == LocatorHudPreset.BUILDER,
                    "Two forward preset choices did not select Builder"
                );
                findButton(screen, "button.locatorhud.apply_preset").onPress(null);

                require(
                    findPresetButton(screen).getValue() == LocatorHudPreset.BUILDER,
                    "Applying Builder reset the preset selector instead of preserving Builder"
                );
                require(
                    findMagicCheckbox(screen).selected(),
                    "Applying a preset unexpectedly disabled biome-aware colors"
                );
                List<CycleButton<PanelWidth>> rebuiltWidthButtons = findPanelWidthButtons(screen);
                require(
                    rebuiltWidthButtons.get(0).getValue() == PanelWidth.PX_240
                        && rebuiltWidthButtons.get(1).getValue() == PanelWidth.PX_240,
                    "Applying a preset unexpectedly changed the main panel width limits"
                );

                findButton(screen, "button.locatorhud.edit_panel_placement").onPress(null);
                require(
                    client.gui.screen() instanceof LocatorHudPanelPlacementScreen,
                    "Place panels did not open the direct placement editor"
                );
                ((LocatorHudPanelPlacementScreen) client.gui.screen()).onClose();
                require(
                    client.gui.screen() == screen,
                    "Closing the placement editor did not return to configuration"
                );
                runUiSoak(client, previousScreen, uiSoakIterations);
            } finally {
                client.gui.setScreen(previousScreen);
            }
        });
    }

    private static void verifyModMenuSettings(Minecraft client, Screen parent) {
        Screen mods = ModMenuApi.createModsScreen(parent);
        client.gui.setScreen(mods);
        require(ModMenu.hasConfigScreen("locatorhud"), "Mod Menu did not discover HUD settings");
        Screen settings = ModMenu.getConfigScreen("locatorhud", mods);
        require(settings instanceof LocatorHudConfigScreen, "Mod Menu returned the wrong screen");
        client.gui.setScreen(settings);
        findLayoutButton(settings);
        settings.onClose();
        require(client.gui.screen() == mods, "Closing HUD settings did not return to Mod Menu");
    }

    private static void verifyFluidTarget(FlowingFluid fluid, String name) {
        TargetDescriptor expected = new TargetDescriptor(
            "minecraft:" + name, Component.translatable("block.minecraft." + name).getString()
        );
        require(expected.equals(CrosshairTargetSampler.describeFluid(fluid.getSource())),
            "Incorrect source fluid label for " + name);
        require(expected.equals(CrosshairTargetSampler.describeFluid(fluid.getFlowing(3))),
            "Incorrect flowing fluid label for " + name);
    }

    private static void runUiSoak(Minecraft client, Screen parent, int iterations) {
        if (iterations == 0) {
            return;
        }

        LocatorHudConfig config = LocatorHudClient.instance().config();
        LocatorHudSettingsView settings = config.settingsView();
        List<WeakReference<Screen>> closedScreens = new ArrayList<>(iterations * 2);
        client.gui.setScreen(parent);
        for (int iteration = 0; iteration < iterations; iteration++) {
            closedScreens.addAll(runUiSoakCycle(
                client,
                parent,
                config,
                settings,
                iteration
            ));
        }
        verifyClosedScreensCollected(closedScreens);
    }

    private static List<WeakReference<Screen>> runUiSoakCycle(
        Minecraft client,
        Screen parent,
        LocatorHudConfig config,
        LocatorHudSettingsView settings,
        int iteration
    ) {
        config.setAccessibilitySettingsEnabled(false);
        LocatorHudKeyMappings.openSettings(client);
        require(
            client.gui.screen() instanceof LocatorHudConfigScreen,
            soakMessage(iteration, "settings screen did not open")
        );
        LocatorHudConfigScreen screen = (LocatorHudConfigScreen) client.gui.screen();

        CycleButton<Boolean> accessibilityButton = findBooleanButton(
            screen,
            "option.locatorhud.accessibility_settings"
        );
        cycleForward(accessibilityButton, 1);
        require(
            settings.accessibilitySettingsEnabled(),
            soakMessage(iteration, "accessibility did not turn on")
        );
        accessibilityButton = findBooleanButton(
            screen,
            "option.locatorhud.accessibility_settings"
        );
        cycleForward(accessibilityButton, 1);
        require(
            !settings.accessibilitySettingsEnabled(),
            soakMessage(iteration, "accessibility did not turn off")
        );

        CycleButton<LocatorHudPreset> presetButton = findPresetButton(screen);
        cycleForward(presetButton, iteration % (LocatorHudPreset.values().length - 1) + 1);
        LocatorHudPreset selectedPreset = presetButton.getValue();
        findButton(screen, "button.locatorhud.apply_preset").onPress(null);
        require(
            findPresetButton(screen).getValue() == selectedPreset,
            soakMessage(iteration, "preset selection changed during rebuild")
        );

        findButton(screen, "button.locatorhud.edit_panel_placement").onPress(null);
        require(
            client.gui.screen() instanceof LocatorHudPanelPlacementScreen,
            soakMessage(iteration, "placement screen did not open")
        );
        LocatorHudPanelPlacementScreen placement =
            (LocatorHudPanelPlacementScreen) client.gui.screen();
        List<WeakReference<Screen>> references = List.of(
            new WeakReference<>(screen),
            new WeakReference<>(placement)
        );
        placement.onClose();
        require(
            client.gui.screen() == screen,
            soakMessage(iteration, "placement screen did not return to settings")
        );
        screen.onClose();
        require(
            client.gui.screen() == parent,
            soakMessage(iteration, "settings screen did not return to its parent")
        );
        return references;
    }

    private static void verifyClosedScreensCollected(
        List<WeakReference<Screen>> closedScreens
    ) {
        for (int attempt = 0; attempt < UI_SOAK_GC_ATTEMPTS; attempt++) {
            System.gc();
            LockSupport.parkNanos(UI_SOAK_GC_PAUSE_NANOS);
            if (retainedScreenCount(closedScreens) == 0) {
                return;
            }
        }

        long retained = retainedScreenCount(closedScreens);
        throw new AssertionError(
            "UI soak retained " + retained + " of " + closedScreens.size()
                + " closed settings or placement screens after "
                + UI_SOAK_GC_ATTEMPTS + " full-GC attempts"
        );
    }

    private static long retainedScreenCount(List<WeakReference<Screen>> closedScreens) {
        return closedScreens.stream().filter(reference -> reference.get() != null).count();
    }

    private static int uiSoakIterations() {
        String configured = System.getProperty(UI_SOAK_ITERATIONS_PROPERTY, "0");
        int iterations;
        try {
            iterations = Integer.parseInt(configured);
        } catch (NumberFormatException exception) {
            throw new AssertionError(
                UI_SOAK_ITERATIONS_PROPERTY + " must be an integer: " + configured,
                exception
            );
        }
        require(
            iterations >= 0 && iterations <= MAX_UI_SOAK_ITERATIONS,
            UI_SOAK_ITERATIONS_PROPERTY + " must be between 0 and " + MAX_UI_SOAK_ITERATIONS
        );
        return iterations;
    }

    private static String soakMessage(int iteration, String message) {
        return "UI soak iteration " + (iteration + 1) + ": " + message;
    }

    private static Checkbox findMagicCheckbox(Screen screen) {
        for (GuiEventListener child : descendants(screen)) {
            if (child instanceof Checkbox checkbox) {
                return checkbox;
            }
        }
        throw new AssertionError("Biome-aware colors checkbox was unavailable");
    }

    @SuppressWarnings("unchecked")
    private static CycleButton<LocatorHudPreset> findPresetButton(Screen screen) {
        for (GuiEventListener child : descendants(screen)) {
            if (child instanceof CycleButton<?> cycleButton
                && cycleButton.getValue() instanceof LocatorHudPreset) {
                return (CycleButton<LocatorHudPreset>) cycleButton;
            }
        }
        throw new AssertionError("Preset selector was unavailable");
    }

    @SuppressWarnings("unchecked")
    private static CycleButton<ConfigScreenLayout.Style> findLayoutButton(Screen screen) {
        for (GuiEventListener child : descendants(screen)) {
            if (child instanceof CycleButton<?> cycleButton
                && cycleButton.getValue() instanceof ConfigScreenLayout.Style) {
                return (CycleButton<ConfigScreenLayout.Style>) cycleButton;
            }
        }
        throw new AssertionError("Configuration layout selector was unavailable");
    }

    @SuppressWarnings("unchecked")
    private static CycleButton<FpsDisplay> findFpsButton(Screen screen) {
        for (GuiEventListener child : descendants(screen)) {
            if (child instanceof CycleButton<?> cycleButton
                && cycleButton.getValue() instanceof FpsDisplay) {
                return (CycleButton<FpsDisplay>) cycleButton;
            }
        }
        throw new AssertionError("FPS selector was unavailable");
    }

    @SuppressWarnings("unchecked")
    private static CycleButton<CoordinateDisplayMode> findCoordinateDisplayButton(Screen screen) {
        for (GuiEventListener child : descendants(screen)) {
            if (child instanceof CycleButton<?> cycleButton
                && cycleButton.getValue() instanceof CoordinateDisplayMode) {
                return (CycleButton<CoordinateDisplayMode>) cycleButton;
            }
        }
        throw new AssertionError("Coordinate-display control was unavailable");
    }

    @SuppressWarnings("unchecked")
    private static CycleButton<TargetNameMode> findTargetNameModeButton(Screen screen) {
        for (GuiEventListener child : descendants(screen)) {
            if (child instanceof CycleButton<?> cycleButton
                && cycleButton.getValue() instanceof TargetNameMode) {
                return (CycleButton<TargetNameMode>) cycleButton;
            }
        }
        throw new AssertionError("Target-name control was unavailable");
    }

    @SuppressWarnings("unchecked")
    private static CycleButton<Boolean> findBooleanButton(Screen screen, String optionKey) {
        String prefix = Component.translatable(optionKey).getString() + ": ";
        for (GuiEventListener child : descendants(screen)) {
            if (child instanceof CycleButton<?> cycleButton
                && cycleButton.getValue() instanceof Boolean
                && cycleButton.getMessage().getString().startsWith(prefix)) {
                return (CycleButton<Boolean>) cycleButton;
            }
        }
        throw new AssertionError("Boolean setting was unavailable: " + prefix);
    }

    @SuppressWarnings("unchecked")
    private static List<CycleButton<PanelWidth>> findPanelWidthButtons(Screen screen) {
        List<CycleButton<PanelWidth>> buttons = new ArrayList<>();
        for (GuiEventListener child : descendants(screen)) {
            if (child instanceof CycleButton<?> cycleButton
                && cycleButton.getValue() instanceof PanelWidth) {
                buttons.add((CycleButton<PanelWidth>) cycleButton);
            }
        }
        require(buttons.size() == 4, "Expected four panel width controls, found " + buttons.size());
        return List.copyOf(buttons);
    }

    private static void cycleForward(CycleButton<?> button, int steps) {
        for (int step = 0; step < steps; step++) {
            button.mouseScrolled(0.0, 0.0, 0.0, -1.0);
        }
    }

    private static Button findButton(Screen screen, String translationKey) {
        String label = Component.translatable(translationKey).getString();
        for (GuiEventListener child : descendants(screen)) {
            if (child instanceof Button button && button.getMessage().getString().equals(label)) {
                return button;
            }
        }
        throw new AssertionError("Button was unavailable: " + label);
    }

    private static void verifyOptionValueTranslations() {
        for (FpsDisplay value : FpsDisplay.values()) {
            requireTranslated(value.translationKey());
        }
        for (CoordinateDisplayMode value : CoordinateDisplayMode.values()) {
            requireTranslated(value.translationKey());
        }
        for (CoordinatePrecision value : CoordinatePrecision.values()) {
            requireTranslated(value.translationKey());
        }
        for (HudScale value : HudScale.values()) {
            requireTranslated(value.translationKey(), value.percentage());
        }
        for (WorldNameDisplay value : WorldNameDisplay.values()) {
            if (value.showsWorld()) {
                requireTranslated(value.translationKey(), Component.translatable("options.on"));
            } else {
                requireTranslated(value.translationKey());
            }
        }
        for (ViewDirectionDisplay value : ViewDirectionDisplay.values()) {
            if (value == ViewDirectionDisplay.WITH_DETAILS) {
                requireTranslated(value.translationKey(), Component.translatable("options.on"));
            } else {
                requireTranslated(value.translationKey());
            }
        }
        for (ViewAnglePrecision value : ViewAnglePrecision.values()) {
            requireTranslated(value.translationKey());
        }
        for (BackgroundOpacity value : BackgroundOpacity.values()) {
            if (value == BackgroundOpacity.OFF) {
                requireTranslated(value.translationKey(), Component.translatable("options.off"));
            } else {
                requireTranslated(value.translationKey(), value.percentage());
            }
        }
        for (ColorPalette value : ColorPalette.values()) {
            requireTranslated(value.translationKey());
        }
        for (HudCorner value : HudCorner.values()) {
            requireTranslated(value.translationKey());
        }
        for (TargetNameMode value : TargetNameMode.values()) {
            requireTranslated(value.translationKey());
        }
        for (CoordinateCopyFormat value : CoordinateCopyFormat.values()) {
            requireTranslated(value.translationKey());
        }
        for (PanelWidth value : PanelWidth.values()) {
            if (value.automatic()) {
                requireTranslated(value.translationKey());
            } else {
                requireTranslated(value.translationKey(), value.pixels());
            }
        }
        for (LocatorHudPreset value : LocatorHudPreset.values()) {
            requireTranslated(value.translationKey());
        }
        for (ConfigScreenLayout.Style value : ConfigScreenLayout.Style.values()) {
            requireTranslated(value.translationKey());
        }
    }

    private static void requireTranslated(String translationKey, Object... arguments) {
        String resolved = Component.translatable(translationKey, arguments).getString();
        require(!resolved.equals(translationKey), "Missing translation: " + translationKey);
        require(
            !resolved.contains("%s") && !resolved.contains("%%"),
            "Unresolved translation placeholder: " + translationKey
        );
    }

    private static List<GuiEventListener> descendants(ContainerEventHandler container) {
        List<GuiEventListener> descendants = new ArrayList<>();
        collectDescendants(container, descendants);
        return List.copyOf(descendants);
    }

    private static void collectDescendants(
        ContainerEventHandler container,
        List<GuiEventListener> descendants
    ) {
        for (GuiEventListener child : container.children()) {
            descendants.add(child);
            if (child instanceof ContainerEventHandler nestedContainer) {
                collectDescendants(nestedContainer, descendants);
            }
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
