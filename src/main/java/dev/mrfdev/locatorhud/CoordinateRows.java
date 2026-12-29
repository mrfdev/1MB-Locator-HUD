package dev.mrfdev.locatorhud;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/** Breaks only coordinate rows, before the renderer shortens any remaining long names. */
final class CoordinateRows {
    private CoordinateRows() {
    }

    static HudPanelContent wrap(HudPanelContent content, int maximum, ToIntFunction<String> width) {
        List<HudRow> result = null;
        List<HudRow> rows = content.rows();
        for (int index = 0; index < rows.size(); index++) {
            HudRow row = rows.get(index);
            if (!needsWrap(row.parts(), maximum, width)) {
                if (result != null) {
                    result.add(row);
                }
                continue;
            }
            if (result == null) {
                result = new ArrayList<>(rows.subList(0, index));
            }
            split(row.parts(), result, maximum, width);
        }
        return result == null ? content : new HudPanelContent(result);
    }

    private static boolean needsWrap(List<HudRowPart> parts, int maximum, ToIntFunction<String> width) {
        boolean coordinate = false;
        for (HudRowPart part : parts) {
            if (part instanceof HudText text && text.role() == HudTextRole.COORDINATE) {
                coordinate = true;
                break;
            }
        }
        if (!coordinate) {
            return false;
        }
        int minimum = 0;
        for (HudRowPart part : parts) {
            if (part instanceof HudText text) {
                // Leave space for a recognizable name before resorting to a separate world row.
                int pixels = width.applyAsInt(text.text());
                minimum += text.role() == HudTextRole.WORLD
                    ? Math.min(pixels, width.applyAsInt("WWW…")) : pixels;
            } else if (part instanceof HudGap gap) {
                minimum += gap.width();
            }
        }
        return minimum > maximum;
    }

    private static void split(
        List<HudRowPart> parts, List<HudRow> rows, int maximum, ToIntFunction<String> width
    ) {
        // World names can lead or follow XYZ. Keep the lens approximation sign with its destination.
        int start = 0;
        int end = parts.size();
        if (parts.getFirst() instanceof HudText first && first.role() == HudTextRole.WORLD) {
            HudText separator = (HudText) parts.get(1);
            rows.add(separator.role() == HudTextRole.WORLD_DIVIDER
                ? HudRow.of(first) : HudRow.of(first, separator));
            start = 2;
        }
        boolean trailingWorld = parts.getLast() instanceof HudText last && last.role() == HudTextRole.WORLD;
        if (trailingWorld) {
            end -= 2;
        }
        // A break can occur at an axis boundary. Never separate a label from its signed value.
        int lineStart = start;
        int lineWidth = 0;
        int gap = 0;
        for (int i = start; i < end; i++) {
            HudRowPart part = parts.get(i);
            if (part instanceof HudGap spacing) {
                gap = spacing.width();
            } else if (part instanceof HudText text && text.role() == HudTextRole.COORDINATE) {
                int labelIndex = i - 1;
                HudText label = (HudText) parts.get(labelIndex);
                int pairWidth = width.applyAsInt(label.text()) + width.applyAsInt(text.text());
                if (lineWidth > 0 && lineWidth + gap + pairWidth > maximum) {
                    int lineEnd = parts.get(labelIndex - 1) instanceof HudGap ? labelIndex - 1 : labelIndex;
                    rows.add(new HudRow(parts.subList(lineStart, lineEnd)));
                    lineStart = labelIndex;
                    lineWidth = 0;
                    gap = 0;
                }
                lineWidth += gap + pairWidth;
                gap = 0;
            } else if (part instanceof HudText text && text.role() == HudTextRole.SECONDARY) {
                lineWidth += width.applyAsInt(text.text());
            }
        }
        rows.add(new HudRow(parts.subList(lineStart, end)));
        if (trailingWorld) {
            rows.add(HudRow.of(parts.getLast()));
        }
    }
}
