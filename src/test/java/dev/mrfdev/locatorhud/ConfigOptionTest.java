package dev.mrfdev.locatorhud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mrfdev.locatorhud.ConfigOption.Group;
import dev.mrfdev.locatorhud.ConfigOption.Tab;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class ConfigOptionTest {
    private static JsonObject english;

    @BeforeAll
    static void loadEnglishLabels() throws IOException {
        Path path = Path.of("src/client/resources/assets/locatorhud/lang/en_us.json");
        english = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    }

    @Test
    void blankQueriesBrowseEverySettingOnceInTabAndGroupOrder() {
        List<ConfigOption> options = new ArrayList<>();
        for (Tab tab : Tab.values()) {
            Map<Group, List<ConfigOption>> page = visible(tab, "  \t ");
            assertFalse(page.isEmpty());
            page.forEach((group, entries) -> {
                assertEquals(tab, group.tab());
                options.addAll(entries);
            });
        }
        assertEquals(List.of(ConfigOption.values()), options);
    }

    @Test
    void boxFindsPlacementAndBothPanelGroupsAcrossTabs() {
        Map<Group, List<ConfigOption>> results = visible(Tab.SETUP, "box");
        assertEquals(List.of(Group.APPEARANCE, Group.PLACEMENT, Group.MAIN, Group.DETAILS),
            List.copyOf(results.keySet()));
        assertEquals(List.of(ConfigOption.PANEL_SHADOW), results.get(Group.APPEARANCE));
        assertTrue(results.get(Group.PLACEMENT).contains(ConfigOption.PLACEMENT));
        assertTrue(results.get(Group.MAIN).contains(ConfigOption.MAIN_BACKGROUND));
        assertTrue(results.get(Group.DETAILS).contains(ConfigOption.DETAILS_BACKGROUND));
    }

    @Test
    void partialTabNamesReturnRelatedControlsRegardlessOfCurrentTab() {
        Map<Group, List<ConfigOption>> results = visible(Tab.TARGETS, "  LoCaT ");
        assertTrue(results.entrySet().containsAll(visible(Tab.LOCATION, "").entrySet()));
        assertFalse(results.containsKey(Group.CROSSHAIR));
    }

    @Test
    void allTermsMustMatchTheSameSettingAcrossAliasesAndTranslatedLabels() {
        assertEquals(Map.of(Group.MAIN, List.of(ConfigOption.MAIN_MIN)),
            visible(Tab.GENERAL, " wid  BOX\tmain  min "));
        assertTrue(visible(Tab.PANELS, "box yaw").isEmpty());
    }

    @Test
    void findsSynonymsAndChoiceNamesWithoutOfferingTheWrongPreset() {
        assertEquals(Map.of(Group.PRESETS, List.of(ConfigOption.PRIVACY)), visible(Tab.GENERAL, "privacy"));
        assertTrue(visible(Tab.GENERAL, "reset").isEmpty());
        assertEquals(Map.of(Group.APPEARANCE, List.of(ConfigOption.PALETTE)), visible(Tab.PANELS, "Ocean"));
        assertEquals(Map.of(Group.COORDINATES, List.of(ConfigOption.PRECISION, ConfigOption.COPY)),
            visible(Tab.SETUP, "copy precision"));
        assertTrue(visible(Tab.SETUP, "rounded").get(Group.COORDINATES).contains(ConfigOption.PRECISION));
        assertTrue(visible(Tab.SETUP, "larger").get(Group.DISPLAY).contains(ConfigOption.ACCESSIBILITY));
        assertTrue(visible(Tab.SETUP, "shortcut").get(Group.COORDINATES).contains(ConfigOption.COPY));
        assertTrue(visible(Tab.SETUP, "150%").get(Group.MAIN).contains(ConfigOption.MAIN_SIZE));
    }

    private static Map<Group, List<ConfigOption>> visible(Tab tab, String query) {
        return ConfigOption.visible(tab, query, key -> english.get(key).getAsString());
    }
}
