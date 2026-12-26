package dev.mrfdev.locatorhud;

import java.util.ArrayList;
import java.util.List;

/** Composes client FPS without requiring Minecraft classes or another visible HUD value. */
public final class FpsHudContent {
    private FpsHudContent() {
    }

    public static HudRow row(int framesPerSecond) {
        return HudRow.of(
            HudText.of("FPS: ", HudTextRole.SECONDARY),
            HudText.of(Integer.toString(Math.max(0, framesPerSecond)), HudTextRole.PRIMARY)
        );
    }

    public static HudRow prefix(HudRow row, int framesPerSecond) {
        List<HudRowPart> parts = new ArrayList<>(row(framesPerSecond).parts());
        if (!row.parts().isEmpty()) {
            parts.add(HudText.of(" | ", HudTextRole.ACCENT));
            parts.addAll(row.parts());
        }
        return new HudRow(parts);
    }

    public static HudPanelContent prepend(HudPanelContent content, int framesPerSecond) {
        if (content.isEmpty()) {
            return new HudPanelContent(List.of(row(framesPerSecond)));
        }
        List<HudRow> rows = new ArrayList<>(content.rows());
        rows.set(0, prefix(rows.getFirst(), framesPerSecond));
        return new HudPanelContent(rows);
    }
}
