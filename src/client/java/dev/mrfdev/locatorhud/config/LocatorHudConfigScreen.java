package dev.mrfdev.locatorhud.config;

import com.mojang.blaze3d.platform.InputConstants;
import dev.mrfdev.locatorhud.ConfigOption;
import dev.mrfdev.locatorhud.ConfigOption.Group;
import dev.mrfdev.locatorhud.ConfigScreenLayout;
import dev.mrfdev.locatorhud.CoordinateCopyFormat;
import dev.mrfdev.locatorhud.CoordinateCopyFormatter;
import dev.mrfdev.locatorhud.CoordinateDisplayMode;
import dev.mrfdev.locatorhud.CoordinatePrecision;
import dev.mrfdev.locatorhud.DiscreteSliderOptions;
import dev.mrfdev.locatorhud.FpsDisplay;
import dev.mrfdev.locatorhud.HudScale;
import dev.mrfdev.locatorhud.LocatorHudClient;
import dev.mrfdev.locatorhud.PanelGeometry;
import dev.mrfdev.locatorhud.PanelWidth;
import dev.mrfdev.locatorhud.TargetNameMode;
import dev.mrfdev.locatorhud.ViewAnglePrecision;
import dev.mrfdev.locatorhud.ViewDirectionDisplay;
import dev.mrfdev.locatorhud.WorldNameDisplay;
import java.time.Duration;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LayoutElement;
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
    private HudEditHistory edits;
    private Button undo;
    private Button revert;
    private boolean restricted;
    private HeaderAndFooterLayout screenLayout;
    private MultiLineTextWidget copyExample;
    private LocatorHudConfig config;
    private LocatorHudSettingsView settings;
    private CycleButton<ViewAnglePrecision> anglePrecisionButton;
    private AbstractWidget panelShadowButton;
    private Button saveSetupButton;
    private Button restoreSetupButton;
    private final Map<ConfigOption, CycleButton<PanelWidth>> widthButtons = new EnumMap<>(ConfigOption.class);
    private TabbedConfigLayout tabs;

    public LocatorHudConfigScreen(Screen parent) {
        super(Component.translatable("screen.locatorhud.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.config = LocatorHudClient.instance().config();
        this.settings = this.config.settingsView();
        this.restricted = reducedDebug();
        if (this.edits == null) {
            this.edits = new HudEditHistory(this.config.snapshot());
        } else {
            // Includes confirmed restores, presets and a completed visit to Place panels.
            this.edits.record(this.config.snapshot());
        }
        this.copyExample = null;
        ConfigScreenLayout.Plan plan = ConfigScreenLayout.forScreenWidth(
            this.width,
            this.settings.configLayout()
        );
        this.screenLayout = new HeaderAndFooterLayout(this);
        addRenderableWidget(buildLayoutButton());
        if (this.settings.configLayout() == ConfigScreenLayout.Style.TABBED) {
            if (this.tabs == null) {
                this.tabs = new TabbedConfigLayout(this.config);
            }
            this.tabs.build(this.minecraft, this.title, screenLayout, plan,
                searchButton(52, "button.locatorhud.clear_search", this::clearSearch),
                option -> control(option, plan.buttonWidth(), false),
                (section, groups) -> addHints(section, plan.contentWidth(), groups));
        } else {
            this.tabs = null;
            screenLayout.addTitleHeader(this.title, this.font);
            int width = Math.min(90, headerButtonSpace());
            Button search = searchButton(width, "button.locatorhud.search", this::focusSearch);
            search.setPosition(this.width - HEADER_CONTROL_MARGIN - width, HEADER_CONTROL_MARGIN);
            addRenderableWidget(withTooltip(search, "tooltip.locatorhud.search"));
            ScrollableLayout scrolling = new ScrollableLayout(
                this.minecraft,
                buildContent(plan),
                Math.max(1, screenLayout.getContentHeight())
            );
            scrolling.setMinWidth(plan.contentWidth());
            screenLayout.addToContents(scrolling);
        }
        screenLayout.addToFooter(buildFooter(this.config));
        screenLayout.arrangeElements();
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
        if (this.restricted != reducedDebug()) {
            rebuildWidgets();
        }
        refreshSavedSetupControlStates();
    }

    @Override
    protected Component getUsageNarration() {
        if (this.settings != null && this.settings.accessibilitySettingsEnabled()) {
            return Component.translatable("narration.locatorhud.config_usage");
        }
        return super.getUsageNarration();
    }

    private LinearLayout buildContent(ConfigScreenLayout.Plan plan) {
        return switch (this.settings.configLayout()) {
            case GROUPED -> buildGroupedContent(plan, false);
            case PANELS_FIRST -> buildGroupedContent(plan, true);
            case SECTION_COLUMNS -> buildSectionColumnsContent(plan);
            case SINGLE_COLUMN -> buildSingleColumnContent(plan);
            case TABBED -> throw new IllegalStateException("Tabbed layout has its own header");
        };
    }

    private LinearLayout buildGroupedContent(
        ConfigScreenLayout.Plan plan,
        boolean panelsFirst
    ) {
        LinearLayout content = LinearLayout.vertical().spacing(SECTION_SPACING);
        content.defaultCellSetting().alignHorizontallyCenter();

        if (plan.twoColumns()) {
            LinearLayout panelRow = buildPanelRow(plan.buttonWidth());
            if (panelsFirst) {
                content.addChild(panelRow);
            }
            content.addChild(buildGlobalSection(plan));
            content.addChild(buildSetupSection(plan));
            if (!panelsFirst) {
                content.addChild(panelRow);
            }
        } else {
            if (panelsFirst) {
                content.addChild(buildMainSection(plan.buttonWidth()));
                content.addChild(buildDetailsSection(plan.buttonWidth()));
            }
            content.addChild(buildGlobalSection(plan));
            content.addChild(buildSetupSection(plan));
            if (!panelsFirst) {
                content.addChild(buildMainSection(plan.buttonWidth()));
                content.addChild(buildDetailsSection(plan.buttonWidth()));
            }
        }
        return content;
    }

    private LinearLayout buildSectionColumnsContent(
        ConfigScreenLayout.Plan plan
    ) {
        if (!plan.twoColumns()) {
            return buildSingleColumnContent(plan);
        }

        ConfigScreenLayout.Plan columnPlan = plan.singleColumn();
        LinearLayout leftColumn = LinearLayout.vertical().spacing(SECTION_SPACING);
        leftColumn.defaultCellSetting().alignHorizontallyCenter();
        leftColumn.addChild(buildGlobalSection(columnPlan));
        leftColumn.addChild(buildMainSection(columnPlan.buttonWidth()));

        LinearLayout rightColumn = LinearLayout.vertical().spacing(SECTION_SPACING);
        rightColumn.defaultCellSetting().alignHorizontallyCenter();
        rightColumn.addChild(buildSetupSection(columnPlan));
        rightColumn.addChild(buildDetailsSection(columnPlan.buttonWidth()));

        LinearLayout content = LinearLayout.horizontal().spacing(ConfigScreenLayout.COLUMN_GAP);
        content.defaultCellSetting().alignVerticallyTop();
        content.addChild(leftColumn);
        content.addChild(rightColumn);
        return content;
    }

    private LinearLayout buildSingleColumnContent(
        ConfigScreenLayout.Plan plan
    ) {
        ConfigScreenLayout.Plan columnPlan = plan.singleColumn();
        LinearLayout content = LinearLayout.vertical().spacing(SECTION_SPACING);
        content.defaultCellSetting().alignHorizontallyCenter();
        content.addChild(buildGlobalSection(columnPlan));
        content.addChild(buildSetupSection(columnPlan));
        content.addChild(buildMainSection(columnPlan.buttonWidth()));
        content.addChild(buildDetailsSection(columnPlan.buttonWidth()));
        return content;
    }

    private LinearLayout buildPanelRow(int panelWidth) {
        LinearLayout panelRow = LinearLayout.horizontal().spacing(ConfigScreenLayout.COLUMN_GAP);
        panelRow.defaultCellSetting().alignVerticallyTop();
        panelRow.addChild(buildMainSection(panelWidth));
        panelRow.addChild(buildDetailsSection(panelWidth));
        return panelRow;
    }

    private int headerButtonSpace() {
        int titleLeft = (this.width - this.font.width(this.title)) / 2;
        return Math.max(1, titleLeft - HEADER_CONTROL_MARGIN - HEADER_TITLE_GAP);
    }

    private CycleButton<ConfigScreenLayout.Style> buildLayoutButton() {
        int buttonWidth = Math.min(LAYOUT_BUTTON_MAX_WIDTH, headerButtonSpace());
        CycleButton<ConfigScreenLayout.Style> button = cycleButton(
            tooltipBuilder(
                CycleButton.builder(
                    style -> translatedValue(style.translationKey()),
                    this.settings.configLayout()
                ).withValues(List.of(ConfigScreenLayout.Style.values())),
                "tooltip.locatorhud.config_layout"
            ),
            buttonWidth,
            "option.locatorhud.config_layout",
            (cycleButton, value) -> {
                this.config.setConfigLayout(value);
                rebuildWidgets();
            }
        );
        button.setPosition(HEADER_CONTROL_MARGIN, HEADER_CONTROL_MARGIN);
        return button;
    }

    private static Button searchButton(int width, String key, Runnable action) {
        // Keep focus on the new text field when Minecraft finishes dispatching the click.
        return new Button.Plain(0, 0, width, BUTTON_HEIGHT, Component.translatable(key),
            button -> action.run(), message -> message.get()) {
            @Override
            public boolean shouldTakeFocusAfterInteraction() {
                return false;
            }
        };
    }

    private void clearSearch() {
        this.tabs.clearFilters();
        focusSearch();
    }

    private void focusSearch() {
        if (this.tabs == null) {
            this.config.setConfigLayout(ConfigScreenLayout.Style.TABBED);
            rebuildWidgets();
        }
        setFocused(this.tabs.searchBox());
        this.tabs.searchBox().setCanChangeValue(true);
    }

    @Override
    public void resize(int width, int height) {
        boolean searching = this.tabs != null && this.tabs.searchBox().isFocused();
        super.resize(width, height);
        if (searching) {
            focusSearch();
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        boolean handled = super.mouseClicked(event, doubleClick);
        // A layout or preset change can replace the clicked button before focus is assigned.
        if (getFocused() != null && !children().contains(getFocused())) {
            clearFocus();
            setDragging(false);
        }
        return handled;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.hasControlDownWithQuirk() && event.shortcutKey() == InputConstants.KEYCODE_F) {
            focusSearch();
            return true;
        }
        if (event.isEscape() && this.tabs != null && this.tabs.filtering()) {
            clearSearch();
            return true;
        }
        return super.keyPressed(event);
    }

    private LinearLayout buildGlobalSection(ConfigScreenLayout.Plan plan) {
        int width = plan.buttonWidth();
        int box = Checkbox.getBoxSize(this.font);
        LinearLayout colors = LinearLayout.horizontal().spacing(CONTROL_SPACING);
        colors.addChild(control(ConfigOption.PALETTE, width - box - CONTROL_SPACING, false));
        colors.addChild(control(ConfigOption.BIOME_COLORS, box, true));
        LinearLayout section = section("section.locatorhud.general", plan.contentWidth());
        addHints(section, plan.contentWidth(), Set.of(Group.DISPLAY));
        addRows(section, plan, CONTROL_SPACING,
            row(width, ConfigOption.ENABLED, ConfigOption.ACCESSIBILITY),
            colors,
            row(width, ConfigOption.TEXT_SHADOW, ConfigOption.PANEL_SHADOW),
            row(width, ConfigOption.COPY),
            row(width, ConfigOption.FPS));
        return section;
    }

    private LinearLayout buildSetupSection(ConfigScreenLayout.Plan plan) {
        int width = plan.buttonWidth();
        LinearLayout section = section("section.locatorhud.setup", plan.contentWidth());
        addRows(section, plan, CONTROL_SPACING,
            row(width, ConfigOption.MINIMAL), row(width, ConfigOption.EXPLORER),
            row(width, ConfigOption.BUILDER), row(width, ConfigOption.PRIVACY),
            row(width, ConfigOption.SAVE, ConfigOption.RESTORE), row(width, ConfigOption.PLACEMENT));
        return section;
    }

    private static void addRows(
        LinearLayout section,
        ConfigScreenLayout.Plan plan,
        int rowSpacing,
        LayoutElement... rows
    ) {
        if (plan.twoColumns()) {
            GridLayout grid = new GridLayout().columnSpacing(ConfigScreenLayout.COLUMN_GAP)
                .rowSpacing(rowSpacing);
            GridLayout.RowHelper cells = grid.createRowHelper(2);
            for (LayoutElement row : rows) {
                cells.addChild(row);
            }
            section.addChild(grid);
        } else {
            for (LayoutElement row : rows) {
                section.addChild(row);
            }
        }
    }

    private LinearLayout buildMainSection(int width) {
        LinearLayout section = section("section.locatorhud.main_panel", width);
        addHints(section, width, Set.of(Group.COORDINATES));
        section.addChild(row(width, ConfigOption.MAIN_ENABLED, ConfigOption.MAIN_POSITION));
        section.addChild(row(width, ConfigOption.COORDINATES));
        section.addChild(row(width, ConfigOption.PRECISION));
        section.addChild(row(width, ConfigOption.LENS));
        section.addChild(row(width, ConfigOption.WORLD));
        section.addChild(row(width, ConfigOption.DIRECTION, ConfigOption.ANGLES));
        section.addChild(row(width, ConfigOption.ANGLE_DECIMALS));
        addSliders(section, width, ConfigOption.MAIN_SIZE, ConfigOption.MAIN_BACKGROUND);
        section.addChild(row(width, ConfigOption.MAIN_MIN, ConfigOption.MAIN_MAX));
        return section;
    }

    private LinearLayout buildDetailsSection(int width) {
        LinearLayout section = section("section.locatorhud.details_panel", width);
        addHints(section, width, Set.of(Group.CROSSHAIR));
        section.addChild(row(width, ConfigOption.DETAILS_ENABLED, ConfigOption.DETAILS_POSITION));
        section.addChild(row(width, ConfigOption.BIOME, ConfigOption.BIOME_TRANSITION, ConfigOption.SPEED));
        section.addChild(row(width, ConfigOption.BLOCK, ConfigOption.FLUID, ConfigOption.ENTITY));
        section.addChild(row(width, ConfigOption.TARGET_NAMES));
        section.addChild(row(width, ConfigOption.AUTO_HIDE, ConfigOption.LINGER, ConfigOption.CMI));
        addSliders(section, width, ConfigOption.DETAILS_SIZE, ConfigOption.DETAILS_BACKGROUND);
        section.addChild(row(width, ConfigOption.DETAILS_MIN, ConfigOption.DETAILS_MAX));
        return section;
    }

    private void addSliders(LinearLayout section, int width, ConfigOption size, ConfigOption background) {
        if (ConfigScreenLayout.pairsPanelSliders(width)) {
            section.addChild(row(width, size, background));
        } else {
            section.addChild(row(width, size));
            section.addChild(row(width, background));
        }
    }

    private LayoutElement row(int width, ConfigOption... options) {
        if (options.length == 1) {
            return control(options[0], width, false);
        }
        LinearLayout row = LinearLayout.horizontal().spacing(CONTROL_SPACING);
        List<Integer> widths = ConfigScreenLayout.equalColumnWidths(width, options.length, CONTROL_SPACING);
        for (int i = 0; i < options.length; i++) {
            row.addChild(control(options[i], widths.get(i), true));
        }
        return row;
    }

    private boolean reducedDebug() {
        return this.minecraft.player != null && this.minecraft.player.isReducedDebugInfo();
    }

    private void addHints(LinearLayout section, int width, Set<Group> groups) {
        boolean location = groups.contains(Group.COORDINATES) || groups.contains(Group.VIEW);
        boolean targets = groups.contains(Group.CROSSHAIR) || groups.contains(Group.BEHAVIOR);
        boolean details = targets || groups.contains(Group.ENVIRONMENT) || groups.contains(Group.MOVEMENT);
        if (this.restricted && (groups.contains(Group.COORDINATES) || targets)) {
            section.addChild(new MultiLineTextWidget(Component.translatable("screen.locatorhud.restricted")
                .withColor(SECTION_COLOR), this.font).setMaxWidth(width));
        }
        if (!this.settings.enabled() && (this.tabs != null || groups.contains(Group.DISPLAY))) {
            enableHint(section, width, "button.locatorhud.enable_hud", this.config::setEnabled);
        }
        if (location && !this.settings.mainPanelEnabled()) {
            enableHint(section, width, "button.locatorhud.enable_main", this.config::setMainPanelEnabled);
        }
        if (details && !this.settings.detailsPanelEnabled()) {
            enableHint(section, width, "button.locatorhud.enable_details", this.config::setDetailsPanelEnabled);
        }
    }

    private void enableHint(LinearLayout section, int width, String key, Consumer<Boolean> change) {
        section.addChild(Button.builder(Component.translatable(key).withColor(SECTION_COLOR), button -> {
            change.accept(true);
            rebuildWidgets();
        }).size(width, BUTTON_HEIGHT).build());
    }

    private LayoutElement copyControl(int width) {
        AbstractWidget widget = choiceControl(width, ConfigOption.COPY.labelKey(),
            "tooltip.locatorhud.coordinate_copy_format", this.settings.coordinateCopyFormat(),
            LocatorHudConfigScreen::coordinateCopyFormatValue, List.of(CoordinateCopyFormat.values()),
            this.config::setCoordinateCopyFormat);
        if (this.restricted) {
            return widget;
        }
        LinearLayout row = LinearLayout.vertical().spacing(3);
        row.addChild(widget);
        this.copyExample = row.addChild(new MultiLineTextWidget(copyPreview(), this.font).setMaxWidth(width));
        return row;
    }

    private Component copyPreview() {
        String example = CoordinateCopyFormatter.example(this.settings.coordinateCopyFormat(), this.settings.precision());
        return Component.translatable("screen.locatorhud.copy_example", example).withColor(0xB8DCE5);
    }

    private LinearLayout presetPreview(LocatorHudPreset preset, int width) {
        LinearLayout preview = LinearLayout.vertical().spacing(3);
        Component name = Component.translatable(preset.translationKey());
        Component description = Component.translatable(preset.descriptionKey());
        Button apply = preview.addChild(Button.builder(Component.translatable("button.locatorhud.apply_preset", name),
            button -> {
                this.config.applyPreset(preset);
                rebuildWidgets();
            }).size(width, BUTTON_HEIGHT).build());
        apply.setTooltip(Tooltip.create(description.copy().append("\n")
            .append(Component.translatable("tooltip.locatorhud.apply_preset"))));
        apply.setTooltipDelay(TOOLTIP_DELAY);
        preview.addChild(new MultiLineTextWidget(description, this.font).setMaxWidth(width));
        if (!this.restricted) {
            preview.addChild(new MultiLineTextWidget(Component.translatable(preset.exampleKey())
                .withColor(0xB8DCE5), this.font).setMaxWidth(width));
        }
        return preview;
    }

    private static String compactLabel(ConfigOption option) {
        return switch (option) {
            case MAIN_ENABLED -> "option.locatorhud.main_panel_enabled_short";
            case DETAILS_ENABLED -> "option.locatorhud.details_panel_enabled_short";
            case MAIN_POSITION, DETAILS_POSITION -> "option.locatorhud.position_short";
            case DIRECTION -> "option.locatorhud.view_direction_short";
            case ANGLES -> "option.locatorhud.view_angles_short";
            case BIOME_TRANSITION -> "option.locatorhud.biome_transition_short";
            case SPEED -> "option.locatorhud.movement_speed_short";
            case BLOCK -> "option.locatorhud.target_block_short";
            case FLUID -> "option.locatorhud.target_fluid_short";
            case ENTITY -> "option.locatorhud.target_entity_short";
            case AUTO_HIDE -> "option.locatorhud.auto_hide_empty_values_short";
            case LINGER -> "option.locatorhud.target_linger_short";
            case CMI -> "option.locatorhud.cmi_speed_short";
            case MAIN_SIZE, DETAILS_SIZE -> "option.locatorhud.size_short";
            case MAIN_BACKGROUND, DETAILS_BACKGROUND -> "option.locatorhud.background_short";
            default -> option.labelKey();
        };
    }

    // All arrangements share one binding per option, including the dependency and save callbacks.
    private LayoutElement control(ConfigOption option, int width, boolean compact) {
        String key = compact ? compactLabel(option) : option.labelKey();
        LocatorHudConfig config = this.config;
        LocatorHudSettingsView settings = this.settings;
        return switch (option) {
            case ENABLED -> booleanControl(width, key, "tooltip.locatorhud.enabled",
                settings.enabled(), rebuilding(config::setEnabled));
            case ACCESSIBILITY -> booleanControl(width, key, "tooltip.locatorhud.accessibility_settings",
                settings.accessibilitySettingsEnabled(), rebuilding(config::setAccessibilitySettingsEnabled));
            case PALETTE -> choiceControl(width, key, "tooltip.locatorhud.palette", settings.palette(),
                value -> translatedValue(value.translationKey()), List.of(ColorPalette.values()), config::setPalette);
            case BIOME_COLORS -> biomeColors(width, compact);
            case TEXT_SHADOW -> booleanControl(width, key, "tooltip.locatorhud.text_shadow",
                settings.textShadow(), config::setTextShadow);
            case PANEL_SHADOW -> this.panelShadowButton = booleanControl(width, key,
                "tooltip.locatorhud.panel_shadow", settings.panelShadow(), config::setPanelShadow);
            case COPY -> copyControl(width);
            case FPS -> choiceControl(width, key, "tooltip.locatorhud.fps_display", settings.fpsDisplay(),
                value -> translatedValue(value.translationKey()), List.of(FpsDisplay.values()),
                refreshing(config::setFpsDisplay));
            case MINIMAL, EXPLORER, BUILDER, PRIVACY -> presetPreview(option.preset(), width);
            case SAVE -> this.saveSetupButton = action(width, key, "tooltip.locatorhud.save_setup", this::saveSetup);
            case RESTORE -> this.restoreSetupButton = action(width, key, "tooltip.locatorhud.restore_setup",
                () -> showConfirmation("confirm.locatorhud.restore_setup.title",
                    "confirm.locatorhud.restore_setup.message", "button.locatorhud.restore",
                    config::restoreSavedSetup));
            case PLACEMENT -> action(width, key, "tooltip.locatorhud.edit_panel_placement", () -> {
                config.flushPendingSettingsSave();
                this.minecraft.gui.setScreen(new LocatorHudPanelPlacementScreen(
                    this, config, LocatorHudClient.instance().panelPlacements()));
            });
            case MAIN_ENABLED -> booleanControl(width, key, "tooltip.locatorhud.main_panel_enabled",
                settings.mainPanelEnabled(), rebuilding(config::setMainPanelEnabled));
            case MAIN_POSITION -> choiceControl(width, key, "tooltip.locatorhud.position", settings.corner(),
                LocatorHudConfigScreen::cornerValue, List.of(HudCorner.values()),
                value -> config.setMainPanelPlacement(value, PanelGeometry.Offset.ZERO));
            case COORDINATES -> choiceControl(width, key, "tooltip.locatorhud.coordinate_display",
                settings.coordinateDisplay(), value -> translatedValue(value.translationKey()),
                List.of(CoordinateDisplayMode.values()), config::setCoordinateDisplay);
            case PRECISION -> choiceControl(width, key,
                "tooltip.locatorhud.decimal_precision", settings.precision(),
                value -> translatedValue(value.translationKey()),
                List.of(CoordinatePrecision.NONE, CoordinatePrecision.ONE_DECIMAL, CoordinatePrecision.TWO_DECIMALS),
                config::setPrecision);
            case LENS -> booleanControl(width, key, "tooltip.locatorhud.coordinate_lens",
                settings.coordinateLensEnabled(), config::setCoordinateLensEnabled);
            case WORLD -> choiceControl(width, key, "tooltip.locatorhud.world_name", settings.worldNameDisplay(),
                LocatorHudConfigScreen::worldNameDisplayValue, List.of(WorldNameDisplay.values()),
                config::setWorldNameDisplay);
            case DIRECTION -> choiceControl(width, key, "tooltip.locatorhud.view_direction",
                settings.viewDirectionDisplay(), LocatorHudConfigScreen::viewDirectionDisplayValue,
                List.of(ViewDirectionDisplay.values()), config::setViewDirectionDisplay);
            case ANGLES -> booleanControl(width, key, "tooltip.locatorhud.view_angles",
                settings.viewAnglesEnabled(), refreshing(config::setViewAnglesEnabled));
            case ANGLE_DECIMALS -> this.anglePrecisionButton = choiceControl(width, key,
                "tooltip.locatorhud.angle_decimals", settings.viewAnglePrecision(),
                LocatorHudConfigScreen::viewAnglePrecisionValue, List.of(ViewAnglePrecision.values()),
                config::setViewAnglePrecision);
            case DETAILS_ENABLED -> booleanControl(width, key, "tooltip.locatorhud.details_panel_enabled",
                settings.detailsPanelEnabled(), rebuilding(config::setDetailsPanelEnabled));
            case DETAILS_POSITION -> choiceControl(width, key, "tooltip.locatorhud.details_position",
                settings.detailsCorner(), LocatorHudConfigScreen::cornerValue, List.of(HudCorner.values()),
                value -> config.setDetailsPanelPlacement(value, PanelGeometry.Offset.ZERO));
            case BIOME -> booleanControl(width, key, "tooltip.locatorhud.biome",
                settings.biomeEnabled(), config::setBiomeEnabled);
            case BIOME_TRANSITION -> booleanControl(width, key, "tooltip.locatorhud.biome_transition",
                settings.biomeTransitionEnabled(), config::setBiomeTransitionEnabled);
            case SPEED -> booleanControl(width, key, "tooltip.locatorhud.movement_speed",
                settings.movementSpeedEnabled(), config::setMovementSpeedEnabled);
            case CMI -> booleanControl(width, key, "tooltip.locatorhud.cmi_speed",
                settings.cmiSpeedControlsEnabled(), config::setCmiSpeedControlsEnabled);
            case BLOCK -> booleanControl(width, key, "tooltip.locatorhud.target_block",
                settings.targetBlockEnabled(), config::setTargetBlockEnabled);
            case FLUID -> booleanControl(width, key, "tooltip.locatorhud.target_fluid",
                settings.targetFluidEnabled(), config::setTargetFluidEnabled);
            case ENTITY -> booleanControl(width, key, "tooltip.locatorhud.target_entity",
                settings.targetEntityEnabled(), config::setTargetEntityEnabled);
            case TARGET_NAMES -> choiceControl(width, key, "tooltip.locatorhud.target_name_mode",
                settings.targetNameMode(), LocatorHudConfigScreen::targetNameModeValue,
                List.of(TargetNameMode.FRIENDLY, TargetNameMode.API_ACCURATE), config::setTargetNameMode);
            case AUTO_HIDE -> booleanControl(width, key, "tooltip.locatorhud.auto_hide_empty_values",
                settings.autoHideEmptyTargetValues(), config::setAutoHideEmptyTargetValues);
            case LINGER -> booleanControl(width, key, "tooltip.locatorhud.target_linger",
                settings.targetLingerEnabled(), config::setTargetLingerEnabled);
            case MAIN_SIZE -> discreteSlider(width, key, "tooltip.locatorhud.hud_size", hudScaleOptions(settings),
                settings.hudScale(), value -> translatedValue(value.translationKey(), value.percentage()),
                config::setHudScale);
            case DETAILS_SIZE -> discreteSlider(width, key, "tooltip.locatorhud.details_size", hudScaleOptions(settings),
                settings.detailsHudScale(), value -> translatedValue(value.translationKey(), value.percentage()),
                config::setDetailsHudScale);
            case MAIN_BACKGROUND -> discreteSlider(width, key, "tooltip.locatorhud.background",
                BACKGROUND_OPTIONS, settings.backgroundOpacity(), LocatorHudConfigScreen::backgroundOpacityValue,
                refreshing(config::setBackgroundOpacity));
            case DETAILS_BACKGROUND -> discreteSlider(width, key, "tooltip.locatorhud.details_background",
                BACKGROUND_OPTIONS, settings.detailsBackgroundOpacity(), LocatorHudConfigScreen::backgroundOpacityValue,
                refreshing(config::setDetailsBackgroundOpacity));
            case MAIN_MIN -> panelWidthButton(option, width, "tooltip.locatorhud.minimum_width",
                settings.mainPanelMinimumWidth(), config::setMainPanelMinimumWidth);
            case MAIN_MAX -> panelWidthButton(option, width, "tooltip.locatorhud.maximum_width",
                settings.mainPanelMaximumWidth(), config::setMainPanelMaximumWidth);
            case DETAILS_MIN -> panelWidthButton(option, width, "tooltip.locatorhud.minimum_width",
                settings.detailsPanelMinimumWidth(), config::setDetailsPanelMinimumWidth);
            case DETAILS_MAX -> panelWidthButton(option, width, "tooltip.locatorhud.maximum_width",
                settings.detailsPanelMaximumWidth(), config::setDetailsPanelMaximumWidth);
        };
    }

    private Checkbox biomeColors(int width, boolean compact) {
        Component label = compact ? Component.empty() : optionName(ConfigOption.BIOME_COLORS.labelKey());
        Checkbox checkbox = Checkbox.builder(label, this.font)
            .maxWidth(width)
            .selected(this.settings.biomeThemeOverrideEnabled())
            .onValueChange((button, enabled) -> edit(this.config::setBiomeThemeOverrideEnabled, enabled))
            .build();
        checkbox.setTooltip(Tooltip.create(
            Component.translatable(compact ? "tooltip.locatorhud.biome_theme_override"
                : "narration.locatorhud.biome_theme_override"),
            Component.translatable("narration.locatorhud.biome_theme_override")
        ));
        checkbox.setTooltipDelay(TOOLTIP_DELAY);
        return checkbox;
    }

    private <T> Consumer<T> rebuilding(Consumer<T> change) {
        return value -> {
            change.accept(value);
            rebuildWidgets();
        };
    }

    private <T> void edit(Consumer<T> change, T value) {
        change.accept(value);
        finishEdit();
    }

    private void finishEdit() {
        if (this.edits.record(this.config.snapshot())) {
            refreshHistoryButtons();
            if (this.copyExample != null) {
                Component preview = copyPreview();
                if (!preview.equals(this.copyExample.getMessage())) {
                    this.copyExample.setMessage(preview);
                    this.screenLayout.arrangeElements();
                }
            }
            if (this.tabs != null) {
                this.tabs.refreshChangedFilter();
            }
        }
    }

    private void refreshHistoryButtons() {
        this.undo.active = this.edits.canUndo();
        this.revert.active = this.edits.canRevert();
    }

    private <T> Consumer<T> refreshing(Consumer<T> change) {
        return value -> {
            change.accept(value);
            refreshControlStates();
        };
    }

    private Button action(int width, String key, String tooltipKey, Runnable onPress) {
        return withTooltip(Button.builder(Component.translatable(key), button -> onPress.run())
            .size(width, BUTTON_HEIGHT).build(), tooltipKey);
    }

    private void saveSetup() {
        if (this.config.hasSavedSetup()) {
            showConfirmation(
                "confirm.locatorhud.overwrite_setup.title",
                "confirm.locatorhud.overwrite_setup.message",
                "button.locatorhud.overwrite",
                this.config::saveCurrentSetup
            );
        } else {
            this.config.saveCurrentSetup();
            rebuildWidgets();
        }
    }

    private LinearLayout buildFooter(LocatorHudConfig config) {
        int availableWidth = this.width - ConfigScreenLayout.OUTER_MARGIN - FOOTER_GAP * 3;
        int buttonWidth = Math.max(1, Math.min(FOOTER_BUTTON_WIDTH, availableWidth / 4));
        LinearLayout footer = LinearLayout.horizontal().spacing(FOOTER_GAP);
        this.undo = footer.addChild(action(buttonWidth, "button.locatorhud.undo", "tooltip.locatorhud.undo", () -> {
            config.restoreHud(this.edits.undo());
            rebuildWidgets();
        }));
        this.revert = footer.addChild(action(buttonWidth, "button.locatorhud.revert",
            "tooltip.locatorhud.revert", () -> {
                config.restoreHud(this.edits.revert());
                rebuildWidgets();
            }));
        refreshHistoryButtons();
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

    private AbstractWidget booleanControl(
        int width,
        String optionKey,
        String tooltipKey,
        boolean initialValue,
        Consumer<Boolean> onValueChanged
    ) {
        if (this.tabs != null) {
            return withTooltip(Checkbox.builder(optionName(optionKey), this.font)
                .maxWidth(width).selected(initialValue)
                .onValueChange((checkbox, value) -> edit(onValueChanged, value))
                .build(), tooltipKey);
        }
        return cycleButton(
            tooltipBuilder(onOffBuilder(initialValue), tooltipKey),
            width,
            optionKey,
            (button, value) -> edit(onValueChanged, value)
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
            (button, value) -> edit(onValueChanged, value)
        );
    }

    private CycleButton<PanelWidth> panelWidthButton(
        ConfigOption option,
        int width,
        String tooltipKey,
        PanelWidth initialValue,
        Consumer<PanelWidth> onValueChanged
    ) {
        CycleButton<PanelWidth> button = choiceControl(
            width,
            option.labelKey(),
            tooltipKey,
            initialValue,
            LocatorHudConfigScreen::panelWidthValue,
            List.of(PanelWidth.values()),
            value -> {
                onValueChanged.accept(value);
                refreshPanelWidthControls();
            }
        );
        this.widthButtons.put(option, button);
        return button;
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
            () -> {
                finishEdit();
                this.config.flushPendingSettingsSave();
            }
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
            if (this.tabs != null) {
                this.panelShadowButton.setAlpha(active ? 1.0F : 0.5F);
            }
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
        this.widthButtons.get(ConfigOption.MAIN_MIN).setValue(this.settings.mainPanelMinimumWidth());
        this.widthButtons.get(ConfigOption.MAIN_MAX).setValue(this.settings.mainPanelMaximumWidth());
        this.widthButtons.get(ConfigOption.DETAILS_MIN).setValue(this.settings.detailsPanelMinimumWidth());
        this.widthButtons.get(ConfigOption.DETAILS_MAX).setValue(this.settings.detailsPanelMaximumWidth());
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
        String tooltipKey = !active && (this.tabs != null || this.settings.accessibilitySettingsEnabled())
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
                this.onInteractionComplete.run();
                return true;
            }
            return super.keyPressed(event);
        }
    }
}
