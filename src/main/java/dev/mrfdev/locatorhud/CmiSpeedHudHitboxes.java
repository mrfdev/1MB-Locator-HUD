package dev.mrfdev.locatorhud;

import dev.mrfdev.locatorhud.cmi.CmiSpeedProtocol;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Converts final unscaled row spans into the GUI coordinate space used by mouse events. */
public final class CmiSpeedHudHitboxes {
    private CmiSpeedHudHitboxes() {
    }

    public static List<PresetHitbox> toGuiSpace(
        PanelGeometry.Placement placement,
        double scale,
        int localRowY,
        int lineHeight,
        List<LocalPresetSpan> spans
    ) {
        Objects.requireNonNull(placement, "placement");
        Objects.requireNonNull(spans, "spans");
        if (!Double.isFinite(scale) || scale <= 0.0D) {
            throw new IllegalArgumentException("scale must be finite and positive");
        }
        if (localRowY < 0 || lineHeight <= 0) {
            throw new IllegalArgumentException("row geometry is invalid");
        }

        List<PresetHitbox> hitboxes = new ArrayList<>(spans.size());
        for (LocalPresetSpan span : spans) {
            double left = placement.x() + span.localX() * scale;
            double top = placement.y() + localRowY * scale;
            hitboxes.add(new PresetHitbox(
                span.preset(),
                left,
                top,
                left + span.width() * scale,
                top + lineHeight * scale
            ));
        }
        return List.copyOf(hitboxes);
    }

    public record LocalPresetSpan(
        CmiSpeedProtocol.Preset preset,
        int localX,
        int width
    ) {
        public LocalPresetSpan {
            Objects.requireNonNull(preset, "preset");
            if (localX < 0 || width <= 0) {
                throw new IllegalArgumentException("local preset span is invalid");
            }
        }
    }

    public record PresetHitbox(
        CmiSpeedProtocol.Preset preset,
        double left,
        double top,
        double right,
        double bottom
    ) {
        public PresetHitbox {
            Objects.requireNonNull(preset, "preset");
            if (!Double.isFinite(left)
                || !Double.isFinite(top)
                || !Double.isFinite(right)
                || !Double.isFinite(bottom)
                || right <= left
                || bottom <= top) {
                throw new IllegalArgumentException("GUI preset hitbox is invalid");
            }
        }

        public boolean contains(double x, double y) {
            return x >= this.left && x < this.right && y >= this.top && y < this.bottom;
        }
    }
}
