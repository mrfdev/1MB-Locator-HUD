package dev.mrfdev.locatorhud.config;

import dev.mrfdev.locatorhud.ConfigScreenLayout;
import dev.mrfdev.locatorhud.CoordinateCopyFormat;
import dev.mrfdev.locatorhud.CoordinateDisplayMode;
import dev.mrfdev.locatorhud.CoordinatePrecision;
import dev.mrfdev.locatorhud.DiscreteSliderOptions;
import dev.mrfdev.locatorhud.FpsDisplay;
import dev.mrfdev.locatorhud.HudScale;
import dev.mrfdev.locatorhud.LocatorHudClient;
import dev.mrfdev.locatorhud.PanelGeometry;
import dev.mrfdev.locatorhud.PanelWidth;
import dev.mrfdev.locatorhud.PanelWidthLimits;
import dev.mrfdev.locatorhud.TargetNameMode;
import dev.mrfdev.locatorhud.ViewAnglePrecision;
import dev.mrfdev.locatorhud.ViewDirectionDisplay;
import dev.mrfdev.locatorhud.WorldNameDisplay;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

public final class LocatorHudConfigScreen extends Screen {
    private static final int BUTTON_HEIGHT = 20;
    private static final int HEADING_HEIGHT = 16;
    private static final int CONTROL_SPACING = 4;
    private static final int SECTION_SPACING = 8;
    private static final int FOOTER_BUTTON_WIDTH = 150;
    private static final int FOOTER_GAP = 4;
    private static final int LAYOUT_BUTTON_MAX_WIDTH = 150;
    private static final int HEADER_CONTROL_MARGIN = 6;
    private static final int HEADER_TITLE_GAP = 4;
    private static final int KEY_COLOR = 0xD8D8D8;
    private static final int VALUE_COLOR = 0xFFFFFF;
    private static final int ENABLED_COLOR = 0x55FF55;
    private static final int DISABLED_COLOR = 0xFF7777;
    private static final int SECTION_COLOR = 0xFFD166;
    private static final Duration TOOLTIP_DELAY = Duration.ofSeconds(1);
    private static final DiscreteSliderOptions<HudScale> STANDARD_HUD_SCALE_OPTIONS =
        DiscreteSliderOptions.evenlySpaced(HudScale.choices(false));
    private static final DiscreteSliderOptions<HudScale> ACCESSIBILITY_HUD_SCALE_OPTIONS =
        DiscreteSliderOptions.evenlySpaced(HudScale.choices(true));
    private static final DiscreteSliderOptions<BackgroundOpacity> BACKGROUND_OPTIONS =
        new DiscreteSliderOptions<>(
            List.of(BackgroundOpacity.values()),
            BackgroundOpacity::sliderPosition
        );

    private final Screen parent;
    private LocatorHudPreset selectedPreset = LocatorHudPreset.MINIMAL;
    private ConfigScreenLayout.Style buttonLayout = ConfigScreenLayout.Style.GROUPED;
    private LocatorHudConfig config;
    private LocatorHudSettingsView settings;
    private CycleButton<CoordinatePrecision> precisionButton;
    private CycleButton<ViewAnglePrecision> anglePrecisionButton;
    private CycleButton<Boolean> panelShadowButton;
    private Button saveSetupButton;
    private Button restoreSetupButton;
    private PanelWidthControls mainWidthControls;
    private PanelWidthControls detailsWidthControls;

    public LocatorHudConfigScreen(Screen parent) {
        super(Component.translatable("screen.locatorhud.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.config = LocatorHudClient.instance().config();
        this.settings = this.config.settingsView();
        ConfigScreenLayout.Plan plan = ConfigScreenLayout.forScreenWidth(
            this.width,
            this.buttonLayout
        );
        HeaderAndFooterLayout screenLayout = new HeaderAndFooterLayout(this);
        screenLayout.addTitleHeader(this.title, this.font);

        LinearLayout content = buildContent(this.config, plan);
        ScrollableLayout scrolling = new ScrollableLayout(
            this.minecraft,
            content,
            Math.max(1, screenLayout.getContentHeight()),
            ScrollableLayout.ReserveStrategy.BOTH
        );
        scrolling.setMinWidth(plan.contentWidth());
        screenLayout.addToContents(scrolling);
        screenLayout.addToFooter(buildFooter(this.config));
        screenLayout.arrangeElements();
        addRenderableWidget(buildLayoutButton());
        screenLayout.visitWidgets(this::addRenderableWidget);
        refreshControlStates();
    }

    @Override
    public void onClose() {
        this.config.flushPendingSettingsSave();
        this.minecraft.gui.setScreen(this.parent);
    }

    @Override
    public void tick() {
        super.tick();
        refreshSavedSetupControlStates();
    }

    @Override
    protected Component getUsageNarration() {
        if (this.settings != null && this.settings.accessibilitySettingsEnabled()) {
            return Component.translatable("narration.locatorhud.config_usage");
        }
        return super.getUsageNarration();
    }

    private LinearLayout buildContent(LocatorHudConfig config, ConfigScreenLayout.Plan plan) {
        return switch (this.buttonLayout) {
            case GROUPED -> buildGroupedContent(config, plan, false);
            case PANELS_FIRST -> buildGroupedContent(config, plan, true);
            case SECTION_COLUMNS -> buildSectionColumnsContent(config, plan);
            case SINGLE_COLUMN -> buildSingleColumnContent(config, plan);
        };
    }

    private LinearLayout buildGroupedContent(
        LocatorHudConfig config,
        ConfigScreenLayout.Plan plan,
        boolean panelsFirst
    ) {
        LinearLayout content = LinearLayout.vertical().spacing(SECTION_SPACING);
        content.defaultCellSetting().alignHorizontallyCenter();

        if (plan.twoColumns()) {
            LinearLayout panelRow = buildPanelRow(config, plan.buttonWidth());
            if (panelsFirst) {
                content.addChild(panelRow);
            }
            content.addChild(buildGlobalSection(config, plan));
            content.addChild(buildSetupSection(config, plan));
            if (!panelsFirst) {
                content.addChild(panelRow);
            }
        } else {
            if (panelsFirst) {
                content.addChild(buildMainSection(config, plan.buttonWidth()));
                content.addChild(buildDetailsSection(config, plan.buttonWidth()));
            }
            content.addChild(buildGlobalSection(config, plan));
            content.addChild(buildSetupSection(config, plan));
            if (!panelsFirst) {
                content.addChild(buildMainSection(config, plan.buttonWidth()));
                content.addChild(buildDetailsSection(config, plan.buttonWidth()));
            }
        }
        return content;
    }

    private LinearLayout buildSectionColumnsContent(
        LocatorHudConfig config,
        ConfigScreenLayout.Plan plan
    ) {
        if (!plan.twoColumns()) {
            return buildSingleColumnContent(config, plan);
        }

        ConfigScreenLayout.Plan columnPlan = plan.singleColumn();
        LinearLayout leftColumn = LinearLayout.vertical().spacing(SECTION_SPACING);
        leftColumn.defaultCellSetting().alignHorizontallyCenter();
        leftColumn.addChild(buildGlobalSection(config, columnPlan));
        leftColumn.addChild(buildMainSection(config, columnPlan.buttonWidth()));

        LinearLayout rightColumn = LinearLayout.vertical().spacing(SECTION_SPACING);
        rightColumn.defaultCellSetting().alignHorizontallyCenter();
        rightColumn.addChild(buildSetupSection(config, columnPlan));
        rightColumn.addChild(buildDetailsSection(config, columnPlan.buttonWidth()));

        LinearLayout content = LinearLayout.horizontal().spacing(ConfigScreenLayout.COLUMN_GAP);
        content.defaultCellSetting().alignVerticallyTop();
        content.addChild(leftColumn);
        content.addChild(rightColumn);
        return content;
    }

    private LinearLayout buildSingleColumnContent(
        LocatorHudConfig config,
        ConfigScreenLayout.Plan plan
    ) {
        ConfigScreenLayout.Plan columnPlan = plan.singleColumn();
        LinearLayout content = LinearLayout.vertical().spacing(SECTION_SPACING);
        content.defaultCellSetting().alignHorizontallyCenter();
        content.addChild(buildGlobalSection(config, columnPlan));
        content.addChild(buildSetupSection(config, columnPlan));
        content.addChild(buildMainSection(config, columnPlan.buttonWidth()));
        content.addChild(buildDetailsSection(config, columnPlan.buttonWidth()));
        return content;
    }

    private LinearLayout buildPanelRow(LocatorHudConfig config, int panelWidth) {
        LinearLayout panelRow = LinearLayout.horizontal().spacing(ConfigScreenLayout.COLUMN_GAP);
        panelRow.defaultCellSetting().alignVerticallyTop();
        panelRow.addChild(buildMainSection(config, panelWidth));
        panelRow.addChild(buildDetailsSection(config, panelWidth));
        return panelRow;
    }

    private CycleButton<ConfigScreenLayout.Style> buildLayoutButton() {
        int titleLeft = Math.max(HEADER_CONTROL_MARGIN, (this.width - this.font.width(this.title)) / 2);
        int availableWidth = Math.max(
            1,
            titleLeft - HEADER_CONTROL_MARGIN - HEADER_TITLE_GAP
        );
        int buttonWidth = Math.min(LAYOUT_BUTTON_MAX_WIDTH, availableWidth);
        CycleButton<ConfigScreenLayout.Style> button = cycleButton(
            tooltipBuilder(
                CycleButton.builder(
                    style -> translatedValue(style.translationKey()),
                    this.buttonLayout
                ).withValues(List.of(ConfigScreenLayout.Style.values())),
                "tooltip.locatorhud.config_layout"
            ),
            buttonWidth,
            "option.locatorhud.config_layout",
            (cycleButton, value) -> {
                this.buttonLayout = value;
                rebuildWidgets();
            }
        );
        button.setPosition(HEADER_CONTROL_MARGIN, HEADER_CONTROL_MARGIN);
        return button;
    }

    private LinearLayout buildGlobalSection(LocatorHudConfig config, ConfigScreenLayout.Plan plan) {
        int buttonWidth = plan.buttonWidth();
        List<Integer> shadowWidths = ConfigScreenLayout.equalColumnWidths(
            buttonWidth,
            2,
            CONTROL_SPACING
        );
        CycleButton<Boolean> enabledButton = booleanControl(
            shadowWidths.get(0),
            "option.locatorhud.enabled",
            "tooltip.locatorhud.enabled",
            this.settings.enabled(),
            config::setEnabled
        );
        CycleButton<Boolean> accessibilityButton = booleanControl(
            shadowWidths.get(1),
            "option.locatorhud.accessibility_settings",
            "tooltip.locatorhud.accessibility_settings",
            this.settings.accessibilitySettingsEnabled(),
            enabled -> {
                config.setAccessibilitySettingsEnabled(enabled);
                rebuildWidgets();
            }
        );
        LinearLayout enabledRow = controlRow(enabledButton, accessibilityButton);
        CycleButton<ColorPalette> paletteButton = choiceControl(
            buttonWidth - Checkbox.getBoxSize(this.font) - CONTROL_SPACING,
            "option.locatorhud.palette",
            "tooltip.locatorhud.palette",
            this.settings.palette(),
            value -> translatedValue(value.translationKey()),
            List.of(ColorPalette.values()),
            config::setPalette
        );
        Checkbox biomeThemeOverrideCheckbox = Checkbox.builder(Component.empty(), this.font)
            .maxWidth(Checkbox.getBoxSize(this.font))
            .selected(this.settings.biomeThemeOverrideEnabled())
            .onValueChange((checkbox, enabled) -> config.setBiomeThemeOverrideEnabled(enabled))
            .build();
        biomeThemeOverrideCheckbox.setTooltip(Tooltip.create(
            Component.translatable("tooltip.locatorhud.biome_theme_override"),
            Component.translatable("narration.locatorhud.biome_theme_override")
        ));
        biomeThemeOverrideCheckbox.setTooltipDelay(TOOLTIP_DELAY);
        LinearLayout paletteRow = controlRow(paletteButton, biomeThemeOverrideCheckbox);
        CycleButton<Boolean> textShadowButton = booleanControl(
            shadowWidths.get(0),
            "option.locatorhud.text_shadow",
            "tooltip.locatorhud.text_shadow",
            this.settings.textShadow(),
            config::setTextShadow
        );
        this.panelShadowButton = booleanControl(
            shadowWidths.get(1),
            "option.locatorhud.panel_shadow",
            "tooltip.locatorhud.panel_shadow",
            this.settings.panelShadow(),
            config::setPanelShadow
        );
        LinearLayout shadowRow = controlRow(textShadowButton, this.panelShadowButton);
        CycleButton<CoordinateCopyFormat> coordinateCopyButton = choiceControl(
            buttonWidth,
            "option.locatorhud.coordinate_copy_format",
            "tooltip.locatorhud.coordinate_copy_format",
            this.settings.coordinateCopyFormat(),
            LocatorHudConfigScreen::coordinateCopyFormatValue,
            List.of(CoordinateCopyFormat.values()),
            config::setCoordinateCopyFormat
        );
        CycleButton<FpsDisplay> fpsButton = choiceControl(
            buttonWidth,
            "option.locatorhud.fps_display",
            "tooltip.locatorhud.fps_display",
            this.settings.fpsDisplay(),
            value -> translatedValue(value.translationKey()),
            List.of(FpsDisplay.values()),
            value -> {
                config.setFpsDisplay(value);
                refreshControlStates();
            }
        );

        LinearLayout section = section("section.locatorhud.general", plan.contentWidth());
        if (plan.twoColumns()) {
            GridLayout controls = new GridLayout().columnSpacing(ConfigScreenLayout.COLUMN_GAP)
                .rowSpacing(CONTROL_SPACING);
            GridLayout.RowHelper rows = controls.createRowHelper(2);
            rows.addChild(enabledRow);
            rows.addChild(paletteRow);
            rows.addChild(shadowRow);
            rows.addChild(coordinateCopyButton);
            rows.addChild(fpsButton);
            section.addChild(controls);
        } else {
            section.addChild(enabledRow);
            section.addChild(paletteRow);
            section.addChild(shadowRow);
            section.addChild(coordinateCopyButton);
            section.addChild(fpsButton);
        }
        return section;
    }

    private LinearLayout buildSetupSection(LocatorHudConfig config, ConfigScreenLayout.Plan plan) {
        int buttonWidth = plan.buttonWidth();
        List<Integer> controlWidths = ConfigScreenLayout.equalColumnWidths(
            buttonWidth,
            2,
            CONTROL_SPACING
        );
        CycleButton<LocatorHudPreset> presetButton = choiceControl(
            controlWidths.get(0),
            "option.locatorhud.preset",
            "tooltip.locatorhud.preset",
            this.selectedPreset,
            value -> translatedValue(value.translationKey()),
            List.of(LocatorHudPreset.values()),
            value -> this.selectedPreset = value
        );
        Button applyPresetButton = withTooltip(
            Button.builder(Component.translatable("button.locatorhud.apply_preset"), button -> {
                config.applyPreset(this.selectedPreset);
                rebuildWidgets();
            }).size(controlWidths.get(1), BUTTON_HEIGHT).build(),
            "tooltip.locatorhud.apply_preset"
        );
        LinearLayout presetRow = controlRow(presetButton, applyPresetButton);

        this.saveSetupButton = withTooltip(
            Button.builder(Component.translatable("button.locatorhud.save_setup"), button -> {
                if (config.hasSavedSetup()) {
                    showConfirmation(
                        "confirm.locatorhud.overwrite_setup.title",
                        "confirm.locatorhud.overwrite_setup.message",
                        "button.locatorhud.overwrite",
                        () -> config.saveCurrentSetup()
                    );
                } else {
                    config.saveCurrentSetup();
                    rebuildWidgets();
                }
            }).size(controlWidths.get(0), BUTTON_HEIGHT).build(),
            "tooltip.locatorhud.save_setup"
        );
        this.restoreSetupButton = withTooltip(
            Button.builder(Component.translatable("button.locatorhud.restore_setup"), button ->
                showConfirmation(
                    "confirm.locatorhud.restore_setup.title",
                    "confirm.locatorhud.restore_setup.message",
                    "button.locatorhud.restore",
                    config::restoreSavedSetup
                )
            ).size(controlWidths.get(1), BUTTON_HEIGHT).build(),
            "tooltip.locatorhud.restore_setup"
        );
        this.restoreSetupButton.active = config.hasSavedSetup();
        LinearLayout savedSetupRow = controlRow(this.saveSetupButton, this.restoreSetupButton);
        Button placementButton = withTooltip(
            Button.builder(
                Component.translatable("button.locatorhud.edit_panel_placement"),
                button -> {
                    config.flushPendingSettingsSave();
                    this.minecraft.gui.setScreen(new LocatorHudPanelPlacementScreen(
                        this,
                        config,
                        LocatorHudClient.instance().panelPlacements()
                    ));
                }
            ).size(buttonWidth, BUTTON_HEIGHT).build(),
            "tooltip.locatorhud.edit_panel_placement"
        );

        LinearLayout section = section("section.locatorhud.setup", plan.contentWidth());
        if (plan.twoColumns()) {
            GridLayout controls = new GridLayout().columnSpacing(ConfigScreenLayout.COLUMN_GAP);
            GridLayout.RowHelper rows = controls.createRowHelper(2);
            rows.addChild(presetRow);
            rows.addChild(savedSetupRow);
            section.addChild(controls);
        } else {
            section.addChild(presetRow);
            section.addChild(savedSetupRow);
        }
        section.addChild(placementButton);
        return section;
    }

    private LinearLayout buildMainSection(LocatorHudConfig config, int width) {
        LinearLayout section = section("section.locatorhud.main_panel", width);
        addPanelHeaderControls(
            section,
            width,
            this.settings.mainPanelEnabled(),
            "option.locatorhud.main_panel_enabled_short",
            "tooltip.locatorhud.main_panel_enabled",
            enabled -> {
                config.setMainPanelEnabled(enabled);
                refreshControlStates();
            },
            this.settings.corner(),
            "tooltip.locatorhud.position",
            value -> config.setMainPanelPlacement(value, PanelGeometry.Offset.ZERO)
        );
        section.addChild(choiceControl(
            width,
            "option.locatorhud.coordinate_display",
            "tooltip.locatorhud.coordinate_display",
            this.settings.coordinateDisplay(),
            value -> translatedValue(value.translationKey()),
            List.of(CoordinateDisplayMode.values()),
            value -> {
                config.setCoordinateDisplay(value);
                refreshControlStates();
            }
        ));

        this.precisionButton = choiceControl(
            width,
            "option.locatorhud.decimal_precision",
            "tooltip.locatorhud.decimal_precision",
            this.settings.precision(),
            value -> translatedValue(value.translationKey()),
            List.of(
                CoordinatePrecision.NONE,
                CoordinatePrecision.ONE_DECIMAL,
                CoordinatePrecision.TWO_DECIMALS
            ),
            config::setPrecision
        );
        section.addChild(this.precisionButton);
        section.addChild(booleanControl(
            width,
            "option.locatorhud.coordinate_lens",
            "tooltip.locatorhud.coordinate_lens",
            this.settings.coordinateLensEnabled(),
            enabled -> {
                config.setCoordinateLensEnabled(enabled);
                refreshControlStates();
            }
        ));
        section.addChild(choiceControl(
            width,
            "option.locatorhud.world_name",
            "tooltip.locatorhud.world_name",
            this.settings.worldNameDisplay(),
            LocatorHudConfigScreen::worldNameDisplayValue,
            List.of(WorldNameDisplay.values()),
            config::setWorldNameDisplay
        ));
        List<Integer> viewWidths = ConfigScreenLayout.equalColumnWidths(width, 2, CONTROL_SPACING);
        section.addChild(controlRow(
            choiceControl(
                viewWidths.get(0),
                "option.locatorhud.view_direction_short",
                "tooltip.locatorhud.view_direction",
                this.settings.viewDirectionDisplay(),
                LocatorHudConfigScreen::viewDirectionDisplayValue,
                List.of(ViewDirectionDisplay.values()),
                config::setViewDirectionDisplay
            ),
            booleanControl(
                viewWidths.get(1),
                "option.locatorhud.view_angles_short",
                "tooltip.locatorhud.view_angles",
                this.settings.viewAnglesEnabled(),
                enabled -> {
                    config.setViewAnglesEnabled(enabled);
                    refreshControlStates();
                }
            )
        ));

        this.anglePrecisionButton = choiceControl(
            width,
            "option.locatorhud.angle_decimals",
            "tooltip.locatorhud.angle_decimals",
            this.settings.viewAnglePrecision(),
            LocatorHudConfigScreen::viewAnglePrecisionValue,
            List.of(ViewAnglePrecision.values()),
            config::setViewAnglePrecision
        );
        section.addChild(this.anglePrecisionButton);
        addSizeAndBackgroundControls(
            section,
            width,
            "option.locatorhud.hud_size",
            "tooltip.locatorhud.hud_size",
            this.settings.hudScale(),
            hudScaleOptions(this.settings),
            config::setHudScale,
            "option.locatorhud.background",
            "tooltip.locatorhud.background",
            this.settings.backgroundOpacity(),
            value -> {
                config.setBackgroundOpacity(value);
                refreshControlStates();
            }
        );
        this.mainWidthControls = addPanelWidthControls(
            section,
            width,
            this.settings.mainPanelMinimumWidth(),
            this.settings.mainPanelMaximumWidth(),
            value -> {
                config.setMainPanelMinimumWidth(value);
                refreshPanelWidthControls();
            },
            value -> {
                config.setMainPanelMaximumWidth(value);
                refreshPanelWidthControls();
            }
        );
        return section;
    }

    private LinearLayout buildDetailsSection(LocatorHudConfig config, int width) {
        LinearLayout section = section("section.locatorhud.details_panel", width);
        addPanelHeaderControls(
            section,
            width,
            this.settings.detailsPanelEnabled(),
            "option.locatorhud.details_panel_enabled_short",
            "tooltip.locatorhud.details_panel_enabled",
            enabled -> {
                config.setDetailsPanelEnabled(enabled);
                refreshControlStates();
            },
            this.settings.detailsCorner(),
            "tooltip.locatorhud.details_position",
            value -> config.setDetailsPanelPlacement(value, PanelGeometry.Offset.ZERO)
        );
        List<Integer> detailValueWidths = ConfigScreenLayout.equalColumnWidths(
            width,
            3,
            CONTROL_SPACING
        );
        section.addChild(controlRow(
            booleanControl(
                detailValueWidths.get(0),
                "option.locatorhud.biome",
                "tooltip.locatorhud.biome",
                this.settings.biomeEnabled(),
                config::setBiomeEnabled
            ),
            booleanControl(
                detailValueWidths.get(1),
                "option.locatorhud.biome_transition_short",
                "tooltip.locatorhud.biome_transition",
                this.settings.biomeTransitionEnabled(),
                config::setBiomeTransitionEnabled
            ),
            booleanControl(
                detailValueWidths.get(2),
                "option.locatorhud.movement_speed_short",
                "tooltip.locatorhud.movement_speed",
                this.settings.movementSpeedEnabled(),
                config::setMovementSpeedEnabled
            )
        ));
        List<Integer> targetWidths = ConfigScreenLayout.equalColumnWidths(width, 3, CONTROL_SPACING);
        section.addChild(controlRow(
            booleanControl(
                targetWidths.get(0),
                "option.locatorhud.target_block_short",
                "tooltip.locatorhud.target_block",
                this.settings.targetBlockEnabled(),
                config::setTargetBlockEnabled
            ),
            booleanControl(
                targetWidths.get(1),
                "option.locatorhud.target_fluid_short",
                "tooltip.locatorhud.target_fluid",
                this.settings.targetFluidEnabled(),
                config::setTargetFluidEnabled
            ),
            booleanControl(
                targetWidths.get(2),
                "option.locatorhud.target_entity_short",
                "tooltip.locatorhud.target_entity",
                this.settings.targetEntityEnabled(),
                config::setTargetEntityEnabled
            )
        ));
        section.addChild(choiceControl(
            width,
            "option.locatorhud.target_name_mode",
            "tooltip.locatorhud.target_name_mode",
            this.settings.targetNameMode(),
            LocatorHudConfigScreen::targetNameModeValue,
            List.of(TargetNameMode.FRIENDLY, TargetNameMode.API_ACCURATE),
            config::setTargetNameMode
        ));
        List<Integer> targetBehaviorWidths = ConfigScreenLayout.equalColumnWidths(
            width,
            3,
            CONTROL_SPACING
        );
        section.addChild(controlRow(
            booleanControl(
                targetBehaviorWidths.get(0),
                "option.locatorhud.auto_hide_empty_values_short",
                "tooltip.locatorhud.auto_hide_empty_values",
                this.settings.autoHideEmptyTargetValues(),
                config::setAutoHideEmptyTargetValues
            ),
            booleanControl(
                targetBehaviorWidths.get(1),
                "option.locatorhud.target_linger_short",
                "tooltip.locatorhud.target_linger",
                this.settings.targetLingerEnabled(),
                config::setTargetLingerEnabled
            ),
            booleanControl(
                targetBehaviorWidths.get(2),
                "option.locatorhud.cmi_speed_short",
                "tooltip.locatorhud.cmi_speed",
                this.settings.cmiSpeedControlsEnabled(),
                config::setCmiSpeedControlsEnabled
            )
        ));
        addSizeAndBackgroundControls(
            section,
            width,
            "option.locatorhud.details_size",
            "tooltip.locatorhud.details_size",
            this.settings.detailsHudScale(),
            hudScaleOptions(this.settings),
            config::setDetailsHudScale,
            "option.locatorhud.details_background",
            "tooltip.locatorhud.details_background",
            this.settings.detailsBackgroundOpacity(),
            value -> {
                config.setDetailsBackgroundOpacity(value);
                refreshControlStates();
            }
        );
        this.detailsWidthControls = addPanelWidthControls(
            section,
            width,
            this.settings.detailsPanelMinimumWidth(),
            this.settings.detailsPanelMaximumWidth(),
            value -> {
                config.setDetailsPanelMinimumWidth(value);
                refreshPanelWidthControls();
            },
            value -> {
                config.setDetailsPanelMaximumWidth(value);
                refreshPanelWidthControls();
            }
        );
        return section;
    }

    private void addSizeAndBackgroundControls(
        LinearLayout section,
        int width,
        String sizeOptionKey,
        String sizeTooltipKey,
        HudScale scale,
        DiscreteSliderOptions<HudScale> scaleOptions,
        Consumer<HudScale> onScaleChanged,
        String backgroundOptionKey,
        String backgroundTooltipKey,
        BackgroundOpacity background,
        Consumer<BackgroundOpacity> onBackgroundChanged
    ) {
        if (ConfigScreenLayout.pairsPanelSliders(width)) {
            List<Integer> sliderWidths = ConfigScreenLayout.equalColumnWidths(
                width,
                2,
                CONTROL_SPACING
            );
            section.addChild(controlRow(
                discreteSlider(
                    sliderWidths.get(0),
                    "option.locatorhud.size_short",
                    sizeTooltipKey,
                    scaleOptions,
                    scale,
                    value -> translatedValue(value.translationKey(), value.percentage()),
                    onScaleChanged
                ),
                discreteSlider(
                    sliderWidths.get(1),
                    "option.locatorhud.background_short",
                    backgroundTooltipKey,
                    BACKGROUND_OPTIONS,
                    background,
                    LocatorHudConfigScreen::backgroundOpacityValue,
                    onBackgroundChanged
                )
            ));
            return;
        }

        section.addChild(discreteSlider(
            width,
            sizeOptionKey,
            sizeTooltipKey,
            scaleOptions,
            scale,
            value -> translatedValue(value.translationKey(), value.percentage()),
            onScaleChanged
        ));
        section.addChild(discreteSlider(
            width,
            backgroundOptionKey,
            backgroundTooltipKey,
            BACKGROUND_OPTIONS,
            background,
            LocatorHudConfigScreen::backgroundOpacityValue,
            onBackgroundChanged
        ));
    }

    private LinearLayout buildFooter(LocatorHudConfig config) {
        int availableWidth = Math.max(2, this.width - ConfigScreenLayout.OUTER_MARGIN - FOOTER_GAP);
        int buttonWidth = Math.max(1, Math.min(FOOTER_BUTTON_WIDTH, availableWidth / 2));
        LinearLayout footer = LinearLayout.horizontal().spacing(FOOTER_GAP);
        footer.addChild(withTooltip(
            Button.builder(Component.translatable("controls.reset"), button -> showConfirmation(
                "confirm.locatorhud.reset.title",
                "confirm.locatorhud.reset.message",
                "button.locatorhud.reset",
                config::reset
            )).size(buttonWidth, BUTTON_HEIGHT).build(),
            "tooltip.locatorhud.reset"
        ));
        footer.addChild(withTooltip(
            Button.builder(Component.translatable("gui.done"), button -> onClose())
                .size(buttonWidth, BUTTON_HEIGHT)
                .build(),
            "tooltip.locatorhud.done"
        ));
        return footer;
    }

    private void showConfirmation(
        String titleKey,
        String messageKey,
        String confirmButtonKey,
        Runnable confirmedAction
    ) {
        this.minecraft.gui.setScreen(new ConfirmScreen(
            confirmed -> {
                if (confirmed) {
                    confirmedAction.run();
                }
                this.minecraft.gui.setScreen(this);
            },
            Component.translatable(titleKey),
            Component.translatable(messageKey),
            Component.translatable(confirmButtonKey),
            CommonComponents.GUI_CANCEL
        ));
    }

    private LinearLayout section(String translationKey, int width) {
        LinearLayout section = LinearLayout.vertical().spacing(CONTROL_SPACING);
        section.defaultCellSetting().alignHorizontallyCenter();
        section.addChild(new StringWidget(
            0,
            0,
            width,
            HEADING_HEIGHT,
            Component.translatable(translationKey).withColor(SECTION_COLOR),
            this.font
        ));
        return section;
    }

    private static LinearLayout controlRow(AbstractWidget... controls) {
        LinearLayout row = LinearLayout.horizontal().spacing(CONTROL_SPACING);
        for (AbstractWidget control : controls) {
            row.addChild(control);
        }
        return row;
    }

    private <T> CycleButton<T> cycleButton(
        CycleButton.Builder<T> builder,
        int width,
        String optionKey,
        CycleButton.OnValueChange<T> onValueChange
    ) {
        CycleButton<T> button = builder.create(
            0,
            0,
            width,
            BUTTON_HEIGHT,
            optionName(optionKey),
            onValueChange
        );
        button.setTooltipDelay(TOOLTIP_DELAY);
        return button;
    }

    private CycleButton<Boolean> booleanControl(
        int width,
        String optionKey,
        String tooltipKey,
        boolean initialValue,
        Consumer<Boolean> onValueChanged
    ) {
        return cycleButton(
            tooltipBuilder(onOffBuilder(initialValue), tooltipKey),
            width,
            optionKey,
            (button, value) -> onValueChanged.accept(value)
        );
    }

    private <T> CycleButton<T> choiceControl(
        int width,
        String optionKey,
        String tooltipKey,
        T initialValue,
        Function<T, Component> valueFormatter,
        Collection<T> choices,
        Consumer<T> onValueChanged
    ) {
        return cycleButton(
            tooltipBuilder(
                CycleButton.builder(valueFormatter, initialValue).withValues(choices),
                tooltipKey
            ),
            width,
            optionKey,
            (button, value) -> onValueChanged.accept(value)
        );
    }

    private void addPanelHeaderControls(
        LinearLayout section,
        int width,
        boolean panelEnabled,
        String panelOptionKey,
        String panelTooltipKey,
        Consumer<Boolean> onPanelEnabledChanged,
        HudCorner corner,
        String positionTooltipKey,
        Consumer<HudCorner> onCornerChanged
    ) {
        List<Integer> controlWidths = ConfigScreenLayout.equalColumnWidths(
            width,
            2,
            CONTROL_SPACING
        );
        section.addChild(controlRow(
            booleanControl(
                controlWidths.get(0),
                panelOptionKey,
                panelTooltipKey,
                panelEnabled,
                onPanelEnabledChanged
            ),
            choiceControl(
                controlWidths.get(1),
                "option.locatorhud.position_short",
                positionTooltipKey,
                corner,
                LocatorHudConfigScreen::cornerValue,
                List.of(HudCorner.values()),
                onCornerChanged
            )
        ));
    }

    private CycleButton<PanelWidth> panelWidthButton(
        int width,
        String optionKey,
        String tooltipKey,
        PanelWidth initialValue,
        Consumer<PanelWidth> onValueChanged
    ) {
        return choiceControl(
            width,
            optionKey,
            tooltipKey,
            initialValue,
            LocatorHudConfigScreen::panelWidthValue,
            List.of(PanelWidth.values()),
            onValueChanged
        );
    }

    private PanelWidthControls addPanelWidthControls(
        LinearLayout section,
        int width,
        PanelWidth minimum,
        PanelWidth maximum,
        Consumer<PanelWidth> onMinimumChanged,
        Consumer<PanelWidth> onMaximumChanged
    ) {
        List<Integer> controlWidths = ConfigScreenLayout.equalColumnWidths(
            width,
            2,
            CONTROL_SPACING
        );
        PanelWidthControls controls = new PanelWidthControls(
            panelWidthButton(
                controlWidths.get(0),
                "option.locatorhud.minimum_width",
                "tooltip.locatorhud.minimum_width",
                minimum,
                onMinimumChanged
            ),
            panelWidthButton(
                controlWidths.get(1),
                "option.locatorhud.maximum_width",
                "tooltip.locatorhud.maximum_width",
                maximum,
                onMaximumChanged
            )
        );
        section.addChild(controlRow(controls.minimum(), controls.maximum()));
        return controls;
    }

    private <T> DiscreteOptionSlider<T> discreteSlider(
        int width,
        String optionKey,
        String tooltipKey,
        DiscreteSliderOptions<T> options,
        T initialValue,
        Function<? super T, Component> valueFormatter,
        Consumer<T> onValueChanged
    ) {
        return withTooltip(new DiscreteOptionSlider<>(
            0,
            0,
            width,
            BUTTON_HEIGHT,
            optionName(optionKey),
            options,
            initialValue,
            valueFormatter,
            onValueChanged,
            this.config::flushPendingSettingsSave
        ), tooltipKey);
    }

    private <T extends AbstractWidget> T withTooltip(T widget, String translationKey) {
        widget.setTooltip(tooltip(translationKey));
        widget.setTooltipDelay(TOOLTIP_DELAY);
        return widget;
    }

    private void refreshControlStates() {
        if (this.config == null) {
            return;
        }
        if (this.precisionButton != null) {
            boolean active = this.settings.coordinateDisplay().showsDecimal()
                || this.settings.coordinateLensEnabled();
            this.precisionButton.active = active;
            refreshDependentTooltip(
                this.precisionButton,
                active,
                "tooltip.locatorhud.decimal_precision",
                "tooltip.locatorhud.decimal_precision_disabled"
            );
        }
        if (this.anglePrecisionButton != null) {
            boolean active = this.settings.viewAnglesEnabled();
            this.anglePrecisionButton.active = active;
            refreshDependentTooltip(
                this.anglePrecisionButton,
                active,
                "tooltip.locatorhud.angle_decimals",
                "tooltip.locatorhud.angle_decimals_disabled"
            );
        }
        if (this.panelShadowButton != null) {
            boolean active = hasVisibleBackground(this.settings);
            this.panelShadowButton.active = active;
            refreshDependentTooltip(
                this.panelShadowButton,
                active,
                "tooltip.locatorhud.panel_shadow",
                "tooltip.locatorhud.panel_shadow_disabled"
            );
        }
        refreshSavedSetupControlStates();
        refreshPanelWidthControls();
    }

    private void refreshSavedSetupControlStates() {
        if (this.config == null) {
            return;
        }
        if (this.saveSetupButton != null) {
            boolean active = this.config.canSaveCurrentSetup();
            this.saveSetupButton.active = active;
            this.saveSetupButton.setTooltip(tooltip(
                active
                    ? "tooltip.locatorhud.save_setup"
                    : "tooltip.locatorhud.save_setup_blocked"
            ));
        }
        if (this.restoreSetupButton != null) {
            this.restoreSetupButton.active = this.config.hasSavedSetup();
        }
    }

    private void refreshPanelWidthControls() {
        if (this.config == null) {
            return;
        }
        refreshPanelWidthControls(this.mainWidthControls, this.settings.mainPanelWidthLimits());
        refreshPanelWidthControls(this.detailsWidthControls, this.settings.detailsPanelWidthLimits());
    }

    private static void refreshPanelWidthControls(
        PanelWidthControls controls,
        PanelWidthLimits limits
    ) {
        if (controls != null) {
            controls.minimum().setValue(limits.minimum());
            controls.maximum().setValue(limits.maximum());
        }
    }

    private static <T> CycleButton.Builder<T> tooltipBuilder(
        CycleButton.Builder<T> builder,
        String translationKey
    ) {
        return builder.withTooltip(value -> tooltip(translationKey));
    }

    private static Tooltip tooltip(String translationKey) {
        return Tooltip.create(Component.translatable(translationKey));
    }

    private void refreshDependentTooltip(
        AbstractWidget widget,
        boolean active,
        String standardTooltipKey,
        String disabledTooltipKey
    ) {
        String tooltipKey = this.settings.accessibilitySettingsEnabled() && !active
            ? disabledTooltipKey
            : standardTooltipKey;
        widget.setTooltip(tooltip(tooltipKey));
    }

    private static DiscreteSliderOptions<HudScale> hudScaleOptions(LocatorHudSettingsView settings) {
        return settings.accessibilitySettingsEnabled()
            ? ACCESSIBILITY_HUD_SCALE_OPTIONS
            : STANDARD_HUD_SCALE_OPTIONS;
    }

    private static CycleButton.Builder<Boolean> onOffBuilder(boolean initialValue) {
        return CycleButton.<Boolean>builder(
            LocatorHudConfigScreen::stateValue,
            initialValue
        ).withValues(Boolean.TRUE, Boolean.FALSE);
    }

    private static Component optionName(String translationKey) {
        return Component.translatable(translationKey).withColor(KEY_COLOR);
    }

    private static Component translatedValue(String translationKey, Object... arguments) {
        return Component.translatable(translationKey, arguments).withColor(VALUE_COLOR);
    }

    private static Component cornerValue(HudCorner value) {
        return translatedValue(value.translationKey());
    }

    private static Component targetNameModeValue(TargetNameMode value) {
        return translatedValue(value.translationKey());
    }

    private static Component coordinateCopyFormatValue(CoordinateCopyFormat value) {
        return translatedValue(value.translationKey());
    }

    private static Component panelWidthValue(PanelWidth value) {
        return value.automatic()
            ? translatedValue(value.translationKey())
            : translatedValue(value.translationKey(), value.pixels());
    }

    private static Component worldNameDisplayValue(WorldNameDisplay value) {
        return switch (value) {
            case IN_FRONT, BEHIND -> translatedValue(value.translationKey(), stateValue(true));
            case OFF -> stateValue(false);
        };
    }

    private static Component viewDirectionDisplayValue(ViewDirectionDisplay value) {
        return switch (value) {
            case ON -> stateValue(true);
            case WITH_DETAILS -> translatedValue(value.translationKey(), stateValue(true));
            case OFF -> stateValue(false);
        };
    }

    private static Component viewAnglePrecisionValue(ViewAnglePrecision value) {
        return value == ViewAnglePrecision.WHOLE
            ? Component.translatable(value.translationKey()).withColor(DISABLED_COLOR)
            : translatedValue(value.translationKey());
    }

    private static Component backgroundOpacityValue(BackgroundOpacity value) {
        return value == BackgroundOpacity.OFF
            ? translatedValue(value.translationKey(), stateValue(false))
            : translatedValue(value.translationKey(), value.percentage());
    }

    private static Component stateValue(boolean enabled) {
        return Component.translatable(enabled ? "options.on" : "options.off")
            .withColor(enabled ? ENABLED_COLOR : DISABLED_COLOR);
    }

    private static boolean hasVisibleBackground(LocatorHudSettingsView settings) {
        return (settings.mainPanelEnabled() && settings.backgroundOpacity().drawsPanel())
            || ((settings.detailsPanelEnabled() || settings.fpsDisplay() == FpsDisplay.SEPARATE_PANEL)
                && settings.detailsBackgroundOpacity().drawsPanel());
    }

    private static final class DiscreteOptionSlider<T> extends AbstractSliderButton {
        private final Component option;
        private final DiscreteSliderOptions<T> options;
        private final Function<? super T, Component> valueFormatter;
        private final Consumer<T> onValueChanged;
        private final Runnable onInteractionComplete;
        private T selected;

        private DiscreteOptionSlider(
            int x,
            int y,
            int width,
            int height,
            Component option,
            DiscreteSliderOptions<T> options,
            T initialValue,
            Function<? super T, Component> valueFormatter,
            Consumer<T> onValueChanged,
            Runnable onInteractionComplete
        ) {
            super(x, y, width, height, CommonComponents.EMPTY, options.position(initialValue));
            this.option = Objects.requireNonNull(option, "option");
            this.options = Objects.requireNonNull(options, "options");
            this.selected = Objects.requireNonNull(initialValue, "initialValue");
            this.valueFormatter = Objects.requireNonNull(valueFormatter, "valueFormatter");
            this.onValueChanged = Objects.requireNonNull(onValueChanged, "onValueChanged");
            this.onInteractionComplete = Objects.requireNonNull(
                onInteractionComplete,
                "onInteractionComplete"
            );
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(CommonComponents.optionNameValue(
                this.option,
                this.valueFormatter.apply(this.selected)
            ));
        }

        @Override
        protected void applyValue() {
            T next = this.options.nearest(this.value);
            this.value = this.options.position(next);
            if (!next.equals(this.selected)) {
                this.selected = next;
                this.onValueChanged.accept(next);
            }
        }

        @Override
        public void onRelease(MouseButtonEvent event) {
            super.onRelease(event);
            this.onInteractionComplete.run();
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            if (this.canChangeValue && (event.isLeft() || event.isRight())) {
                T next = this.options.step(this.selected, event.isLeft() ? -1 : 1);
                setValue(this.options.position(next));
                return true;
            }
            return super.keyPressed(event);
        }
    }

    private record PanelWidthControls(
        CycleButton<PanelWidth> minimum,
        CycleButton<PanelWidth> maximum
    ) {
        private PanelWidthControls {
            Objects.requireNonNull(minimum, "minimum");
            Objects.requireNonNull(maximum, "maximum");
        }
    }
}
