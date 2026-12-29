package dev.mrfdev.locatorhud;

import dev.mrfdev.locatorhud.config.BackgroundOpacity;
import dev.mrfdev.locatorhud.config.ColorPalette;
import dev.mrfdev.locatorhud.config.HudCorner;
import dev.mrfdev.locatorhud.config.LocatorHudPreset;
import dev.mrfdev.locatorhud.config.LocatorHudSettingsView;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/** Full settings labels and browse order. Search uses stable names, independent of live values. */
public enum ConfigOption {
    ENABLED(Group.DISPLAY, "option.locatorhud.enabled", "visibility toggle hide f7 keybind shortcut"),
    ACCESSIBILITY(Group.DISPLAY, "option.locatorhud.accessibility_settings", "narrator keyboard larger scale"),
    PALETTE(Group.APPEARANCE, "option.locatorhud.palette", "palette colours theme"),
    BIOME_COLORS(Group.APPEARANCE, "option.locatorhud.biome_theme_override", "aibo magic theme colours"),
    TEXT_SHADOW(Group.APPEARANCE, "option.locatorhud.text_shadow"),
    PANEL_SHADOW(Group.APPEARANCE, "option.locatorhud.panel_shadow", "boxes background"),

    COORDINATES(Group.COORDINATES, "option.locatorhud.coordinate_display", "block"),
    PRECISION(Group.COORDINATES, "option.locatorhud.decimal_precision", "rounding rounded copy clipboard f8"),
    LENS(Group.COORDINATES, "option.locatorhud.coordinate_lens", "overworld portal"),
    COPY(Group.COORDINATES, "option.locatorhud.coordinate_copy_format", "clipboard f8 teleport tp cmi tppos shortcut keybind precision"),
    WORLD(Group.VIEW, "option.locatorhud.world_name", "dimension coordinates"),
    DIRECTION(Group.VIEW, "option.locatorhud.view_direction", "compass cardinal axis facing"),
    ANGLES(Group.VIEW, "option.locatorhud.view_angles", "yaw pitch degrees"),
    ANGLE_DECIMALS(Group.VIEW, "option.locatorhud.angle_decimals", "yaw pitch precision"),

    PLACEMENT(Group.PLACEMENT, "button.locatorhud.edit_panel_placement", "location position corner drag move offset fps"),
    FPS(Group.PLACEMENT, "option.locatorhud.fps_display", "frames per second counter"),
    MAIN_ENABLED(Group.MAIN, "option.locatorhud.main_panel_enabled", "visibility hide"),
    MAIN_POSITION(Group.MAIN, "option.locatorhud.position", "location corner"),
    MAIN_SIZE(Group.MAIN, "option.locatorhud.hud_size", "scale zoom larger smaller"),
    MAIN_BACKGROUND(Group.MAIN, "option.locatorhud.background", "bg opacity transparency"),
    MAIN_MIN(Group.MAIN, "option.locatorhud.minimum_width", "minimum"),
    MAIN_MAX(Group.MAIN, "option.locatorhud.maximum_width", "maximum"),
    DETAILS_ENABLED(Group.DETAILS, "option.locatorhud.details_panel_enabled", "visibility hide"),
    DETAILS_POSITION(Group.DETAILS, "option.locatorhud.details_position", "location corner"),
    DETAILS_SIZE(Group.DETAILS, "option.locatorhud.details_size", "scale zoom larger smaller"),
    DETAILS_BACKGROUND(Group.DETAILS, "option.locatorhud.details_background", "bg opacity transparency"),
    DETAILS_MIN(Group.DETAILS, "option.locatorhud.minimum_width", "minimum"),
    DETAILS_MAX(Group.DETAILS, "option.locatorhud.maximum_width", "maximum"),

    BIOME(Group.ENVIRONMENT, "option.locatorhud.biome"),
    BIOME_TRANSITION(Group.ENVIRONMENT, "option.locatorhud.biome_transition", "change"),
    SPEED(Group.MOVEMENT, "option.locatorhud.movement_speed", "blocks per second bps"),
    CMI(Group.MOVEMENT, "option.locatorhud.cmi_speed", "walk fly multiplier"),

    BLOCK(Group.CROSSHAIR, "option.locatorhud.target_block"),
    FLUID(Group.CROSSHAIR, "option.locatorhud.target_fluid", "water lava liquid"),
    ENTITY(Group.CROSSHAIR, "option.locatorhud.target_entity", "mob"),
    TARGET_NAMES(Group.CROSSHAIR, "option.locatorhud.target_name_mode", "friendly api identifiers"),
    AUTO_HIDE(Group.BEHAVIOR, "option.locatorhud.auto_hide_empty_values", "autohide"),
    LINGER(Group.BEHAVIOR, "option.locatorhud.target_linger", "delay"),

    MINIMAL(LocatorHudPreset.MINIMAL),
    EXPLORER(LocatorHudPreset.EXPLORER),
    BUILDER(LocatorHudPreset.BUILDER),
    PRIVACY(LocatorHudPreset.PRIVACY),
    SAVE(Group.SAVED, "button.locatorhud.save_setup", "backup"),
    RESTORE(Group.SAVED, "button.locatorhud.restore_setup", "load backup");

    public enum Tab {
        GENERAL("tab.locatorhud.general"),
        LOCATION("tab.locatorhud.location"),
        PANELS("tab.locatorhud.panels"),
        DETAILS("tab.locatorhud.details"),
        TARGETS("tab.locatorhud.targets"),
        SETUP("tab.locatorhud.setup");

        private final String labelKey;

        Tab(String labelKey) {
            this.labelKey = labelKey;
        }

        public String labelKey() {
            return this.labelKey;
        }
    }

    public enum Group {
        DISPLAY(Tab.GENERAL, "section.locatorhud.display", ""),
        APPEARANCE(Tab.GENERAL, "section.locatorhud.appearance", ""),
        COORDINATES(Tab.LOCATION, "section.locatorhud.coordinates", "xyz coords"),
        VIEW(Tab.LOCATION, "section.locatorhud.view", ""),
        PLACEMENT(Tab.PANELS, "section.locatorhud.placement", "boxes"),
        MAIN(Tab.PANELS, "section.locatorhud.main_panel", "boxes"),
        DETAILS(Tab.PANELS, "section.locatorhud.details", "boxes"),
        ENVIRONMENT(Tab.DETAILS, "section.locatorhud.environment", ""),
        MOVEMENT(Tab.DETAILS, "section.locatorhud.movement", ""),
        CROSSHAIR(Tab.TARGETS, "section.locatorhud.crosshair", ""),
        BEHAVIOR(Tab.TARGETS, "section.locatorhud.target_behavior", "crosshair"),
        PRESETS(Tab.SETUP, "section.locatorhud.presets", "apply"),
        SAVED(Tab.SETUP, "section.locatorhud.saved", "");

        private final Tab tab;
        private final String labelKey;
        private final String aliases;

        Group(Tab tab, String labelKey, String aliases) {
            this.tab = tab;
            this.labelKey = labelKey;
            this.aliases = aliases;
        }

        public Tab tab() {
            return this.tab;
        }

        public String labelKey() {
            return this.labelKey;
        }
    }

    private final Group group;
    private final String labelKey;
    private final String aliases;
    private final LocatorHudPreset preset;

    ConfigOption(LocatorHudPreset preset) {
        this.group = Group.PRESETS;
        this.labelKey = preset.translationKey();
        this.aliases = preset.name();
        this.preset = preset;
    }

    public LocatorHudPreset preset() {
        return this.preset;
    }

    ConfigOption(Group group, String labelKey) {
        this(group, labelKey, "");
    }

    ConfigOption(Group group, String labelKey, String aliases) {
        this.group = group;
        this.labelKey = labelKey;
        this.aliases = aliases;
        this.preset = null;
    }

    public String labelKey() {
        return this.labelKey;
    }

    public static Map<Group, List<ConfigOption>> visible(
        Tab selected,
        String query,
        Function<String, String> translate
    ) {
        return visible(selected, query, translate, null, null);
    }

    public static Map<Group, List<ConfigOption>> visible(
        Tab selected,
        String query,
        Function<String, String> translate,
        LocatorHudSettingsView current,
        LocatorHudSettingsView compareWith
    ) {
        Map<Group, List<ConfigOption>> results = new EnumMap<>(Group.class);
        boolean browsing = query.isBlank() && compareWith == null;
        String[] terms = query.strip().toLowerCase(Locale.ROOT).split("\\s+");
        for (ConfigOption option : values()) {
            if (compareWith != null && !option.differs(current, compareWith)) {
                continue;
            }
            if (browsing ? option.group.tab == selected : query.isBlank() || option.matches(terms, translate)) {
                results.computeIfAbsent(option.group, ignored -> new ArrayList<>()).add(option);
            }
        }
        return results;
    }

    private boolean matches(String[] terms, Function<String, String> translate) {
        String text = String.join(" ", translate.apply(this.group.tab.labelKey),
            translate.apply(this.group.labelKey), translate.apply(this.labelKey),
            this.group.aliases, this.aliases, choices(translate)).toLowerCase(Locale.ROOT);
        for (String term : terms) {
            if (!text.contains(term) || this.group == Group.PRESETS && term.equals("reset")) {
                return false;
            }
        }
        return true;
    }

    private String choices(Function<String, String> translate) {
        return switch (this) {
            case PALETTE -> names(ColorPalette.values(), ColorPalette::translationKey, translate);
            case COORDINATES -> names(CoordinateDisplayMode.values(), CoordinateDisplayMode::translationKey, translate);
            case COPY -> names(CoordinateCopyFormat.values(), CoordinateCopyFormat::translationKey, translate);
            case WORLD -> names(WorldNameDisplay.values(), WorldNameDisplay::translationKey, translate);
            case DIRECTION -> names(ViewDirectionDisplay.values(), ViewDirectionDisplay::translationKey, translate);
            case FPS -> names(FpsDisplay.values(), FpsDisplay::translationKey, translate);
            case MAIN_POSITION, DETAILS_POSITION -> names(HudCorner.values(), HudCorner::translationKey, translate);
            case MAIN_SIZE, DETAILS_SIZE ->
                names(HudScale.values(), HudScale::translationKey, translate, HudScale::percentage);
            case MAIN_BACKGROUND, DETAILS_BACKGROUND ->
                names(BackgroundOpacity.values(), BackgroundOpacity::translationKey, translate,
                    BackgroundOpacity::percentage);
            case MAIN_MIN, MAIN_MAX, DETAILS_MIN, DETAILS_MAX ->
                names(PanelWidth.values(), PanelWidth::translationKey, translate, PanelWidth::pixels);
            case ANGLE_DECIMALS -> names(ViewAnglePrecision.values(), ViewAnglePrecision::translationKey, translate);
            case PRECISION -> names(CoordinatePrecision.values(), CoordinatePrecision::translationKey, translate);
            case TARGET_NAMES -> names(TargetNameMode.values(), TargetNameMode::translationKey, translate);
            default -> "";
        };
    }

    private static <T> String names(T[] values, Function<T, String> key, Function<String, String> translate) {
        return names(values, key, translate, null);
    }

    private static <T> String names(
        T[] values, Function<T, String> key, Function<String, String> translate, ToIntFunction<T> amount
    ) {
        StringBuilder text = new StringBuilder();
        for (T value : values) {
            String name = key.apply(value);
            if (name.startsWith("value.locatorhud.")) {
                String label = translate.apply(name);
                if (amount != null && amount.applyAsInt(value) > 0) {
                    label = label.replace("%s", Integer.toString(amount.applyAsInt(value))).replace("%%", "%");
                }
                text.append(' ').append(label);
            }
        }
        return text.toString();
    }

    /** Navigation and actions are deliberately outside the editable HUD snapshot. */
    public boolean differs(LocatorHudSettingsView a, LocatorHudSettingsView b) {
        return switch (this) {
            case ENABLED -> a.enabled() != b.enabled();
            case ACCESSIBILITY -> a.accessibilitySettingsEnabled() != b.accessibilitySettingsEnabled();
            case PALETTE -> a.palette() != b.palette();
            case BIOME_COLORS -> a.biomeThemeOverrideEnabled() != b.biomeThemeOverrideEnabled();
            case TEXT_SHADOW -> a.textShadow() != b.textShadow();
            case PANEL_SHADOW -> a.panelShadow() != b.panelShadow();
            case COORDINATES -> a.coordinateDisplay() != b.coordinateDisplay();
            case PRECISION -> a.precision() != b.precision();
            case LENS -> a.coordinateLensEnabled() != b.coordinateLensEnabled();
            case COPY -> a.coordinateCopyFormat() != b.coordinateCopyFormat();
            case WORLD -> a.worldNameDisplay() != b.worldNameDisplay();
            case DIRECTION -> a.viewDirectionDisplay() != b.viewDirectionDisplay();
            case ANGLES -> a.viewAnglesEnabled() != b.viewAnglesEnabled();
            case ANGLE_DECIMALS -> a.viewAnglePrecision() != b.viewAnglePrecision();
            case PLACEMENT -> !a.mainPanelOffset().equals(b.mainPanelOffset())
                || !a.detailsPanelOffset().equals(b.detailsPanelOffset())
                || a.fpsPanelDetached() != b.fpsPanelDetached() || a.fpsCorner() != b.fpsCorner()
                || !a.fpsPanelOffset().equals(b.fpsPanelOffset());
            case FPS -> a.fpsDisplay() != b.fpsDisplay();
            case MAIN_ENABLED -> a.mainPanelEnabled() != b.mainPanelEnabled();
            case MAIN_POSITION -> a.corner() != b.corner();
            case MAIN_SIZE -> a.hudScale() != b.hudScale();
            case MAIN_BACKGROUND -> a.backgroundOpacity() != b.backgroundOpacity();
            case MAIN_MIN -> a.mainPanelMinimumWidth() != b.mainPanelMinimumWidth();
            case MAIN_MAX -> a.mainPanelMaximumWidth() != b.mainPanelMaximumWidth();
            case DETAILS_ENABLED -> a.detailsPanelEnabled() != b.detailsPanelEnabled();
            case DETAILS_POSITION -> a.detailsCorner() != b.detailsCorner();
            case DETAILS_SIZE -> a.detailsHudScale() != b.detailsHudScale();
            case DETAILS_BACKGROUND -> a.detailsBackgroundOpacity() != b.detailsBackgroundOpacity();
            case DETAILS_MIN -> a.detailsPanelMinimumWidth() != b.detailsPanelMinimumWidth();
            case DETAILS_MAX -> a.detailsPanelMaximumWidth() != b.detailsPanelMaximumWidth();
            case BIOME -> a.biomeEnabled() != b.biomeEnabled();
            case BIOME_TRANSITION -> a.biomeTransitionEnabled() != b.biomeTransitionEnabled();
            case SPEED -> a.movementSpeedEnabled() != b.movementSpeedEnabled();
            case CMI -> a.cmiSpeedControlsEnabled() != b.cmiSpeedControlsEnabled();
            case BLOCK -> a.targetBlockEnabled() != b.targetBlockEnabled();
            case FLUID -> a.targetFluidEnabled() != b.targetFluidEnabled();
            case ENTITY -> a.targetEntityEnabled() != b.targetEntityEnabled();
            case TARGET_NAMES -> a.targetNameMode() != b.targetNameMode();
            case AUTO_HIDE -> a.autoHideEmptyTargetValues() != b.autoHideEmptyTargetValues();
            case LINGER -> a.targetLingerEnabled() != b.targetLingerEnabled();
            case MINIMAL, EXPLORER, BUILDER, PRIVACY, SAVE, RESTORE -> false;
        };
    }
}
