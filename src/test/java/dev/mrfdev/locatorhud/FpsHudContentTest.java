package dev.mrfdev.locatorhud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import org.junit.jupiter.api.Test;

final class FpsHudContentTest {
    @Test
    void prefixesOnlyTheFirstDetailsRowAndPreservesItsColors() {
        HudRow biome = HudRow.of(
            HudText.of("BIOME ", HudTextRole.SECONDARY),
            HudText.truncatable("Plains", HudTextRole.BIOME)
        );
        HudRow speed = HudRow.of(HudText.of("SPEED 4.3 b/s", HudTextRole.PRIMARY));
        HudPanelContent original = new HudPanelContent(List.of(biome, speed));

        HudPanelContent content = FpsHudContent.prepend(original, 123);

        assertEquals("FPS: 123 | BIOME Plains", text(content.rows().getFirst()));
        assertEquals(2, content.rowCount());
        assertSame(speed, content.rows().get(1));
        assertSame(biome.parts().getLast(), content.rows().getFirst().parts().getLast());
        assertEquals("BIOME Plains", text(original.rows().getFirst()));
    }

    @Test
    void showsFpsAloneWithoutADanglingDividerWhenDetailsAreEmptyOrAutoHidden() {
        HudPanelContent content = FpsHudContent.prepend(new HudPanelContent(List.of()), 120);

        assertEquals(1, content.rowCount());
        assertEquals("FPS: 120", text(content.rows().getFirst()));
        assertEquals("FPS: 120", text(FpsHudContent.prefix(HudRow.of(), 120)));
    }

    @Test
    void handlesStartupAndLargeFrameRatesWithoutLocaleFormatting() {
        assertEquals("FPS: 0", text(FpsHudContent.row(0)));
        assertEquals("FPS: 0", text(FpsHudContent.row(-1)));
        assertEquals("FPS: 12345", text(FpsHudContent.row(12345)));
    }

    private static String text(HudRow row) {
        return row.parts().stream().filter(HudText.class::isInstance)
            .map(HudText.class::cast).map(HudText::text).reduce("", String::concat);
    }
}
