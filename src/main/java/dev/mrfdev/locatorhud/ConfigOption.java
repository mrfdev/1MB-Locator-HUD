package dev.mrfdev.locatorhud;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/** Full settings labels and browse order. Search uses stable names, independent of live values. */
public enum ConfigOption {
    ENABLED(Group.DISPLAY, "option.locatorhud.enabled", "visibility toggle hide f7"),
    ACCESSIBILITY(Group.DISPLAY, "option.locatorhud.accessibility_settings", "narrator keyboard large scale"),
    PALETTE(Group.APPEARANCE, "option.locatorhud.palette", "palette colours theme"),
    BIOME_COLORS(Group.APPEARANCE, "option.locatorhud.biome_theme_override", "aibo magic theme colours"),
    TEXT_SHADOW(Group.APPEARANCE, "option.locatorhud.text_shadow"),
    PANEL_SHADOW(Group.APPEARANCE, "option.locatorhud.panel_shadow", "boxes background"),

    COORDINATES(Group.COORDINATES, "option.locatorhud.coordinate_display", "block"),
    PRECISION(Group.COORDINATES, "option.locatorhud.decimal_precision", "rounding"),
    LENS(Group.COORDINATES, "option.locatorhud.coordinate_lens", "overworld portal"),
    COPY(Group.COORDINATES, "option.locatorhud.coordinate_copy_format", "clipboard f8 teleport tp cmi tppos"),
    WORLD(Group.VIEW, "option.locatorhud.world_name", "dimension coordinates"),
    DIRECTION(Group.VIEW, "option.locatorhud.view_direction", "compass cardinal axis facing"),
    ANGLES(Group.VIEW, "option.locatorhud.view_angles", "yaw pitch degrees"),
    ANGLE_DECIMALS(Group.VIEW, "option.locatorhud.angle_decimals", "yaw pitch precision"),

    PLACEMENT(Group.PLACEMENT, "button.locatorhud.edit_panel_placement", "location position corner drag move offset fps"),
    FPS(Group.PLACEMENT, "option.locatorhud.fps_display", "frames per second counter"),
    MAIN_ENABLED(Group.MAIN, "option.locatorhud.main_panel_enabled", "visibility hide"),
    MAIN_POSITION(Group.MAIN, "option.locatorhud.position", "location corner"),
    MAIN_SIZE(Group.MAIN, "option.locatorhud.hud_size", "scale zoom"),
    MAIN_BACKGROUND(Group.MAIN, "option.locatorhud.background", "bg opacity transparency"),
    MAIN_MIN(Group.MAIN, "option.locatorhud.minimum_width", "minimum"),
    MAIN_MAX(Group.MAIN, "option.locatorhud.maximum_width", "maximum"),
    DETAILS_ENABLED(Group.DETAILS, "option.locatorhud.details_panel_enabled", "visibility hide"),
    DETAILS_POSITION(Group.DETAILS, "option.locatorhud.details_position", "location corner"),
    DETAILS_SIZE(Group.DETAILS, "option.locatorhud.details_size", "scale zoom"),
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

    PRESET(Group.PRESETS, "option.locatorhud.preset"),
    APPLY(Group.PRESETS, "button.locatorhud.apply_preset"),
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
        PRESETS(Tab.SETUP, "section.locatorhud.presets", "minimal explorer builder privacy"),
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

    ConfigOption(Group group, String labelKey) {
        this(group, labelKey, "");
    }

    ConfigOption(Group group, String labelKey, String aliases) {
        this.group = group;
        this.labelKey = labelKey;
        this.aliases = aliases;
    }

    public String labelKey() {
        return this.labelKey;
    }

    public static Map<Group, List<ConfigOption>> visible(
        Tab selected,
        String query,
        Function<String, String> translate
    ) {
        Map<Group, List<ConfigOption>> results = new EnumMap<>(Group.class);
        boolean browsing = query.isBlank();
        String[] terms = query.strip().toLowerCase(Locale.ROOT).split("\\s+");
        for (ConfigOption option : values()) {
            if (browsing ? option.group.tab == selected : option.matches(terms, translate)) {
                results.computeIfAbsent(option.group, ignored -> new ArrayList<>()).add(option);
            }
        }
        return results;
    }

    private boolean matches(String[] terms, Function<String, String> translate) {
        String text = String.join(" ", translate.apply(this.group.tab.labelKey),
            translate.apply(this.group.labelKey), translate.apply(this.labelKey),
            this.group.aliases, this.aliases).toLowerCase(Locale.ROOT);
        for (String term : terms) {
            if (!text.contains(term)) {
                return false;
            }
        }
        return true;
    }
}
