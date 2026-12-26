package dev.mrfdev.locatorhud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mrfdev.locatorhud.PanelGeometry.PanelSize;
import dev.mrfdev.locatorhud.PanelGeometry.Placement;
import dev.mrfdev.locatorhud.PanelGeometry.Screen;
import dev.mrfdev.locatorhud.config.HudCorner;
import org.junit.jupiter.api.Test;

final class FpsPanelLayoutTest {
    private static final HudLayout LAYOUT = HudLayout.forPanel(true);
    private static final PanelSize FPS = new PanelSize(60, 21, 90, 32);
    private static final PanelSize DETAILS = new PanelSize(110, 45, 165, 68);

    @Test
    void placesFpsImmediatelyBeforeDetailsAtEveryCornerUsingScaledBounds() {
        Screen screen = new Screen(854, 480);
        for (HudCorner corner : HudCorner.values()) {
            FpsPanelLayout layout = FpsPanelLayout.arrange(screen, LAYOUT, FPS, DETAILS);
            Placement anchor = PanelGeometry.place(screen, corner, LAYOUT, layout.groupSize());
            FpsPanelLayout.Placements panels = layout.place(anchor, corner);

            assertFalse(layout.vertical());
            assertEquals(panels.fps().x() + 94, panels.details().x());
            assertEquals(panels.fps().y(), panels.details().y());
            assertEquals(90, panels.fps().width());
            assertEquals(68, panels.details().height());
            assertFits(screen, panels.fps());
            assertFits(screen, panels.details());
        }
    }

    @Test
    void wrapsFpsAboveDetailsWithoutOverlapWhenCombinedWidthDoesNotFit() {
        Screen screen = new Screen(200, 240);
        for (HudCorner corner : HudCorner.values()) {
            FpsPanelLayout layout = FpsPanelLayout.arrange(screen, LAYOUT, FPS, DETAILS);
            Placement anchor = PanelGeometry.place(screen, corner, LAYOUT, layout.groupSize());
            FpsPanelLayout.Placements panels = layout.place(anchor, corner);

            assertTrue(layout.vertical());
            assertEquals(panels.fps().y() + 36, panels.details().y());
            if (corner == HudCorner.TOP_RIGHT || corner == HudCorner.BOTTOM_RIGHT) {
                assertEquals(
                    panels.fps().x() + panels.fps().width(),
                    panels.details().x() + panels.details().width()
                );
            } else {
                assertEquals(panels.fps().x(), panels.details().x());
            }
            assertFits(screen, panels.fps());
            assertFits(screen, panels.details());
        }
    }

    @Test
    void stacksTheWholeGroupBelowOrAboveTheMainPanel() {
        Screen screen = new Screen(854, 480);
        for (HudCorner corner : HudCorner.values()) {
            PanelSize mainSize = new PanelSize(240, 45, 240, 45);
            Placement main = PanelGeometry.place(screen, corner, LAYOUT, mainSize);
            FpsPanelLayout layout = FpsPanelLayout.arrange(screen, LAYOUT, FPS, DETAILS);
            Placement anchor = PanelGeometry.place(screen, corner, LAYOUT, layout.groupSize());
            Placement stacked = PanelGeometry.stack(screen, anchor, main, LAYOUT, corner, 4);
            FpsPanelLayout.Placements panels = layout.place(stacked, corner);

            if (corner == HudCorner.BOTTOM_LEFT || corner == HudCorner.BOTTOM_RIGHT) {
                assertEquals(main.y() - 4, panels.details().y() + panels.details().height());
            } else {
                assertEquals(main.y() + main.height() + 4, panels.fps().y());
            }
            assertFits(screen, panels.fps());
            assertFits(screen, panels.details());
        }
    }

    private static void assertFits(Screen screen, Placement panel) {
        assertTrue(panel.x() >= 8 && panel.y() >= 8);
        assertTrue(panel.x() + panel.width() <= screen.width() - 8);
        assertTrue(panel.y() + panel.height() <= screen.height() - 8);
    }
}
