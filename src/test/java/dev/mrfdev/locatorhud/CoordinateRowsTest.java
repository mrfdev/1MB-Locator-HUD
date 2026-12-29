package dev.mrfdev.locatorhud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

final class CoordinateRowsTest {
    private static HudPanelContent sample(WorldNameDisplay world, boolean background) {
        return MainPanelContent.compose(CoordinateDisplayMode.BOTH, world, true, false,
            new MainPanelContent.Values("-29765432.99", "-63.12", "23456789.01", "-29765433",
                "-64", "23456789", "A long dimension name", "East", "", "",
                Optional.of(new MainPanelContent.LensValues("NETHER", "-3720679.12", "2932098.63"))),
            HudLayout.forPanel(background));
    }

    @Test
    void leavesRoomForShorteningTheWorldBeforeWrapping() {
        HudPanelContent original = sample(WorldNameDisplay.BEHIND, true);
        assertSame(original, CoordinateRows.wrap(original, 62, String::length));
        HudPanelContent wrapped = CoordinateRows.wrap(original, 55, String::length);
        assertEquals(5, wrapped.rowCount());
        assertEquals(HudTextRole.WORLD, ((HudText) wrapped.rows().get(1).parts().getFirst()).role());
    }

    @Test
    void preservesEveryAxisAndValueAcrossWidthBoundsIncludingNegativeCoordinatesAndLens() {
        for (WorldNameDisplay world : WorldNameDisplay.values()) {
            for (boolean background : List.of(true, false)) {
                HudPanelContent original = sample(world, background);
                for (int width = 0; width <= 96; width++) {
                    List<String> numbers = new ArrayList<>();
                    HudPanelContent result = CoordinateRows.wrap(original, width, String::length);
                    for (HudRow row : result.rows()) {
                        List<HudRowPart> parts = row.parts();
                        assertFalse(parts.isEmpty());
                        assertFalse(parts.getFirst() instanceof HudGap || parts.getLast() instanceof HudGap);
                        int fixed = 0;
                        for (int i = 0; i < parts.size(); i++) {
                            if (parts.get(i) instanceof HudText text) {
                                if (text.role() == HudTextRole.COORDINATE) {
                                    assertFalse(text.truncatable());
                                    numbers.add(((HudText) parts.get(i - 1)).text() + text.text());
                                }
                                if (!text.truncatable()) {
                                    fixed += text.text().length();
                                }
                            } else if (parts.get(i) instanceof HudGap gap) {
                                fixed += gap.width();
                            }
                        }
                        assertTrue(fixed <= Math.max(width, 14), row.toString());
                    }
                    assertEquals(List.of("X -29765432.99", "Y -63.12", "Z 23456789.01", "X -29765433",
                        "Y -64", "Z 23456789", "X -3720679.12", "Z 2932098.63"), numbers);
                    assertTrue(result.rows().stream().flatMap(row -> row.parts().stream())
                        .anyMatch(part -> part instanceof HudText text && text.text().contains("≈")));
                    assertSame(original.rows().getLast(), result.rows().getLast());
                }
            }
        }
    }
}
