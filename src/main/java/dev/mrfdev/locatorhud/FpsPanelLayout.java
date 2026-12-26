package dev.mrfdev.locatorhud;

import dev.mrfdev.locatorhud.PanelGeometry.PanelSize;
import dev.mrfdev.locatorhud.PanelGeometry.Placement;
import dev.mrfdev.locatorhud.PanelGeometry.Screen;
import dev.mrfdev.locatorhud.config.HudCorner;

/** Places the FPS box before the details box, wrapping above it on narrow screens. */
public record FpsPanelLayout(PanelSize fps, PanelSize details, boolean vertical) {
    public static FpsPanelLayout arrange(
        Screen screen,
        HudLayout layout,
        PanelSize fps,
        PanelSize details
    ) {
        long combinedWidth = (long) fps.scaledWidth() + PanelGeometry.STACKED_PANEL_GAP
            + details.scaledWidth();
        return new FpsPanelLayout(
            fps, details, combinedWidth > Math.max(0, screen.width() - layout.margin() * 2)
        );
    }

    /** The group is already in GUI pixels; this size is only used for anchoring and stacking. */
    public PanelSize groupSize() {
        int width = this.vertical
            ? Math.max(this.fps.scaledWidth(), this.details.scaledWidth())
            : this.fps.scaledWidth() + PanelGeometry.STACKED_PANEL_GAP + this.details.scaledWidth();
        int height = this.vertical
            ? this.fps.scaledHeight() + PanelGeometry.STACKED_PANEL_GAP + this.details.scaledHeight()
            : Math.max(this.fps.scaledHeight(), this.details.scaledHeight());
        return new PanelSize(width, height, width, height);
    }

    public Placements place(Placement group, HudCorner corner) {
        boolean right = corner == HudCorner.TOP_RIGHT || corner == HudCorner.BOTTOM_RIGHT;
        int fpsX = group.x();
        int detailsX = group.x() + this.fps.scaledWidth() + PanelGeometry.STACKED_PANEL_GAP;
        int detailsY = group.y();
        if (this.vertical) {
            fpsX = group.x() + (right ? group.width() - this.fps.scaledWidth() : 0);
            detailsX = group.x() + (right ? group.width() - this.details.scaledWidth() : 0);
            detailsY += this.fps.scaledHeight() + PanelGeometry.STACKED_PANEL_GAP;
        }
        return new Placements(
            new Placement(fpsX, group.y(), this.fps.scaledWidth(), this.fps.scaledHeight()),
            new Placement(detailsX, detailsY, this.details.scaledWidth(), this.details.scaledHeight())
        );
    }

    public record Placements(Placement fps, Placement details) {
    }
}
