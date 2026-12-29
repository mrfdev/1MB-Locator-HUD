package dev.mrfdev.locatorhud.config;

import com.mojang.blaze3d.platform.InputConstants;
import dev.mrfdev.locatorhud.FpsDisplay;
import dev.mrfdev.locatorhud.FpsPanelLayout;
import dev.mrfdev.locatorhud.HudLayout;
import dev.mrfdev.locatorhud.HudPanelPlacements;
import dev.mrfdev.locatorhud.PanelGeometry;
import dev.mrfdev.locatorhud.PanelGeometry.Offset;
import dev.mrfdev.locatorhud.PanelGeometry.PanelSize;
import dev.mrfdev.locatorhud.PanelGeometry.Placement;
import dev.mrfdev.locatorhud.PanelPlacementPolicy;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

public final class LocatorHudPanelPlacementScreen extends Screen {
    private static final int BUTTON_WIDTH = 150;
    private static final int BUTTON_HEIGHT = 20;
    private static final int BUTTON_GAP = 4;
    private static final int FOOTER_MARGIN = 8;
    private static final int FALLBACK_WIDTH = 140;
    private static final int FALLBACK_HEIGHT = 28;
    private static final int MAIN_COLOR = 0xFFFFD166;
    private static final int DETAILS_COLOR = 0xFF6EDFF6;
    private static final int FPS_COLOR = 0xFFB5EA75;
    private static final int SELECTED_COLOR = 0xFFFFFFFF;
    private static final int LABEL_BACKGROUND = 0xC0000000;
    private static final int INSTRUCTION_BACKGROUND = 0xB0000000;
    private static final Duration TOOLTIP_DELAY = Duration.ofSeconds(1);

    private final Screen parent;
    private final LocatorHudConfig config;
    private final LocatorHudSettingsView settings;
    private final HudPanelPlacements panelPlacements;
    private final Map<DragTarget, Button> handles = new EnumMap<>(DragTarget.class);
    private DragTarget dragging;
    private Placement dragPreview;
    private FpsPanelLayout dragGroup;
    private double grabOffsetX;
    private double grabOffsetY;

    public LocatorHudPanelPlacementScreen(
        Screen parent,
        LocatorHudConfig config,
        HudPanelPlacements panelPlacements
    ) {
        super(Component.translatable("screen.locatorhud.panel_placement.title"));
        this.parent = Objects.requireNonNull(parent, "parent");
        this.config = Objects.requireNonNull(config, "config");
        this.settings = config.settingsView();
        this.panelPlacements = Objects.requireNonNull(panelPlacements, "panelPlacements");
    }

    @Override
    protected void init() {
        this.handles.clear();
        for (DragTarget target : DragTarget.values()) {
            if (target != DragTarget.FPS || this.settings.fpsDisplay() == FpsDisplay.SEPARATE_PANEL) {
                Button handle = addWidget(new PanelHandle(target));
                handle.setTabOrderGroup(target.ordinal() - DragTarget.values().length);
                this.handles.put(target, handle);
            }
        }
        int availableWidth = Math.max(2, this.width - FOOTER_MARGIN * 2 - BUTTON_GAP);
        int buttonWidth = Math.max(1, Math.min(BUTTON_WIDTH, availableWidth / 2));
        int totalWidth = buttonWidth * 2 + BUTTON_GAP;
        int x = (this.width - totalWidth) / 2;
        int y = Math.max(0, this.height - BUTTON_HEIGHT - FOOTER_MARGIN);
        addRenderableWidget(withTooltip(
            Button.builder(
                Component.translatable("button.locatorhud.reset_positions"),
                button -> {
                    this.config.resetPanelPlacements();
                    this.dragPreview = null;
                }
            ).bounds(x, y, buttonWidth, BUTTON_HEIGHT).build(),
            "tooltip.locatorhud.reset_positions"
        ));
        addRenderableWidget(withTooltip(
            Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .bounds(x + buttonWidth + BUTTON_GAP, y, buttonWidth, BUTTON_HEIGHT)
                .build(),
            "tooltip.locatorhud.panel_placement_done"
        ));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        PanelFrames frames = frames();
        drawFrame(graphics, frames.main(), MAIN_COLOR);
        drawFrame(graphics, frames.details(), DETAILS_COLOR);
        if (frames.fps() != null) {
            drawFrame(graphics, frames.fps(), FPS_COLOR);
        }
        drawInstructions(graphics);
        super.extractRenderState(graphics);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            return false;
        }

        PanelFrames frames = frames();
        PanelFrame selected = frames.fps() != null && frames.fps().contains(event.x(), event.y())
            ? frames.fps()
            : frames.details().contains(event.x(), event.y())
            ? frames.details()
            : frames.main().contains(event.x(), event.y()) ? frames.main() : null;
        if (selected == null) {
            return false;
        }

        this.dragging = selected.target();
        setFocused(this.handles.get(this.dragging));
        this.dragPreview = selected.placement();
        this.dragGroup = null;
        if (this.dragging == DragTarget.DETAILS && frames.fps() != null
            && !this.settings.fpsPanelDetached()) {
            Placement fps = frames.fps().placement();
            Placement details = selected.placement();
            this.dragGroup = FpsPanelLayout.arrange(
                screen(), layout(DragTarget.DETAILS), guiSize(fps), guiSize(details)
            );
            PanelSize groupSize = this.dragGroup.groupSize();
            this.dragPreview = new Placement(
                Math.min(fps.x(), details.x()), Math.min(fps.y(), details.y()),
                groupSize.scaledWidth(), groupSize.scaledHeight()
            );
        }
        this.grabOffsetX = event.x() - this.dragPreview.x();
        this.grabOffsetY = event.y() - this.dragPreview.y();
        setDragging(true);
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (this.dragging == null || event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            return super.mouseDragged(event, dragX, dragY);
        }

        Placement current = Objects.requireNonNull(this.dragPreview, "dragPreview");
        PanelSize size = new PanelSize(
            current.width(),
            current.height(),
            current.width(),
            current.height()
        );
        PanelPlacementPolicy.Result result = PanelPlacementPolicy.resolve(
            screen(),
            layout(this.dragging),
            size,
            (int) Math.round(event.x() - this.grabOffsetX),
            (int) Math.round(event.y() - this.grabOffsetY)
        );
        move(this.dragging, result);
        this.dragPreview = result.placement();
        return true;
    }

    private void move(DragTarget target, PanelPlacementPolicy.Result result) {
        switch (target) {
            case MAIN -> this.config.setMainPanelPlacement(result.corner(), result.offset());
            case DETAILS -> this.config.setDetailsPanelPlacement(result.corner(), result.offset());
            case FPS -> this.config.setFpsPanelPlacement(result.corner(), result.offset());
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (this.dragging == null && getFocused() instanceof PanelHandle handle) {
            int dx = event.isLeft() ? -1 : event.isRight() ? 1 : 0;
            int dy = event.isUp() ? -1 : event.isDown() ? 1 : 0;
            if (dx != 0 || dy != 0) {
                int step = event.hasShiftDown() ? 5 : 1;
                nudge(handle.target, dx * step, dy * step);
                return true;
            }
        }
        return super.keyPressed(event);
    }

    private void nudge(DragTarget target, int dx, int dy) {
        PanelFrames frames = frames();
        Placement current = switch (target) {
            case MAIN -> frames.main().placement();
            case DETAILS -> frames.details().placement();
            case FPS -> frames.fps().placement();
        };
        HudCorner corner = corner(target);
        boolean docked = frames.fps() != null && !this.settings.fpsPanelDetached();
        if (target == DragTarget.DETAILS && docked) {
            Placement fps = frames.fps().placement();
            PanelSize size = FpsPanelLayout.arrange(
                screen(), layout(target), guiSize(fps), guiSize(current)
            ).groupSize();
            current = new Placement(Math.min(fps.x(), current.x()), Math.min(fps.y(), current.y()),
                size.scaledWidth(), size.scaledHeight());
        }
        boolean stacked = target == DragTarget.DETAILS && corner == this.settings.corner()
            && this.settings.detailsPanelOffset().equals(Offset.ZERO);
        if (!stacked && !(target == DragTarget.FPS && docked)) {
            // Held keys can arrive faster than rendered frames.
            current = PanelGeometry.place(screen(), corner, layout(target), guiSize(current), offset(target));
        }
        PanelPlacementPolicy.Result result = PanelPlacementPolicy.nudge(screen(), layout(target), corner,
            current, dx, dy);
        if (!result.placement().equals(current)) {
            move(target, result);
        }
    }

    private HudCorner corner(DragTarget target) {
        return switch (target) {
            case MAIN -> this.settings.corner();
            case DETAILS -> this.settings.detailsCorner();
            case FPS -> this.settings.fpsPanelDetached() ? this.settings.fpsCorner() : this.settings.detailsCorner();
        };
    }

    private Offset offset(DragTarget target) {
        return switch (target) {
            case MAIN -> this.settings.mainPanelOffset();
            case DETAILS -> this.settings.detailsPanelOffset();
            case FPS -> this.settings.fpsPanelDetached() ? this.settings.fpsPanelOffset()
                : this.settings.detailsPanelOffset();
        };
    }

    private Component handleLabel(DragTarget target) {
        Offset offset = offset(target);
        return Component.translatable("screen.locatorhud.panel_placement.offset",
            Component.translatable(target.labelKey()), Component.translatable(corner(target).translationKey()),
            offset.x(), offset.y());
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (this.dragging == null || event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            return super.mouseReleased(event);
        }
        this.dragging = null;
        this.dragPreview = null;
        this.dragGroup = null;
        setDragging(false);
        this.config.flushPendingSettingsSave();
        return true;
    }

    @Override
    public void onClose() {
        this.config.flushPendingSettingsSave();
        this.minecraft.gui.setScreen(this.parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private PanelFrames frames() {
        HudPanelPlacements.Snapshot rendered = this.panelPlacements.snapshot();
        Placement main = this.dragging == DragTarget.MAIN && this.dragPreview != null
            ? this.dragPreview
            : rendered.main();
        if (main == null) {
            main = fallback(DragTarget.MAIN);
        }

        Placement details = this.dragging == DragTarget.DETAILS && this.dragPreview != null
            && this.dragGroup == null
            ? this.dragPreview
            : rendered.details();
        if (details == null) {
            details = fallback(DragTarget.DETAILS);
            if (this.settings.detailsCorner() == this.settings.corner()
                && this.settings.detailsPanelOffset().equals(Offset.ZERO)) {
                details = PanelGeometry.stack(
                    screen(),
                    details,
                    main,
                    layout(DragTarget.DETAILS),
                    this.settings.detailsCorner(),
                    PanelGeometry.STACKED_PANEL_GAP
                );
            }
        }
        Placement fps = null;
        if (this.settings.fpsDisplay() == FpsDisplay.SEPARATE_PANEL) {
            fps = this.dragging == DragTarget.FPS && this.dragPreview != null
                ? this.dragPreview : rendered.fps();
            if (this.dragging == DragTarget.DETAILS && this.dragPreview != null
                && this.dragGroup != null) {
                FpsPanelLayout.Placements group = this.dragGroup.place(
                    this.dragPreview, this.settings.detailsCorner()
                );
                details = group.details();
                fps = group.fps();
            } else if (fps == null) {
                fps = fallback(DragTarget.FPS);
                if (!this.settings.fpsPanelDetached()) {
                    FpsPanelLayout group = FpsPanelLayout.arrange(
                        screen(), layout(DragTarget.DETAILS), guiSize(fps), guiSize(details)
                    );
                    Placement anchor = PanelGeometry.place(
                        screen(), this.settings.detailsCorner(), layout(DragTarget.DETAILS),
                        group.groupSize(), this.settings.detailsPanelOffset()
                    );
                    if (this.settings.detailsCorner() == this.settings.corner()
                        && this.settings.detailsPanelOffset().equals(Offset.ZERO)) {
                        anchor = PanelGeometry.place(
                            screen(), this.settings.detailsCorner(), layout(DragTarget.DETAILS),
                            group.groupSize(), this.settings.mainPanelOffset()
                        );
                        anchor = PanelGeometry.stack(
                            screen(), anchor, main, layout(DragTarget.DETAILS),
                            this.settings.detailsCorner(), PanelGeometry.STACKED_PANEL_GAP
                        );
                    }
                    FpsPanelLayout.Placements placements = group.place(
                        anchor, this.settings.detailsCorner()
                    );
                    details = placements.details();
                    fps = placements.fps();
                }
            }
        }
        return new PanelFrames(
            new PanelFrame(DragTarget.MAIN, main),
            new PanelFrame(DragTarget.DETAILS, details),
            fps != null ? new PanelFrame(DragTarget.FPS, fps) : null
        );
    }

    private static PanelSize guiSize(Placement placement) {
        return new PanelSize(
            placement.width(), placement.height(), placement.width(), placement.height()
        );
    }

    private Placement fallback(DragTarget target) {
        HudLayout layout = layout(target);
        int width = Math.max(1, Math.min(target == DragTarget.FPS ? 70 : FALLBACK_WIDTH, this.width));
        int height = Math.max(1, Math.min(FALLBACK_HEIGHT, this.height));
        PanelSize size = new PanelSize(width, height, width, height);
        if (target == DragTarget.FPS) {
            return PanelGeometry.place(
                screen(), this.settings.fpsCorner(), layout, size, this.settings.fpsPanelOffset()
            );
        }
        if (target == DragTarget.MAIN) {
            return PanelGeometry.place(
                screen(),
                this.settings.corner(),
                layout,
                size,
                this.settings.mainPanelOffset()
            );
        }
        Offset detailsOffset = this.settings.detailsCorner() == this.settings.corner()
            && this.settings.detailsPanelOffset().equals(Offset.ZERO)
                ? this.settings.mainPanelOffset()
                : this.settings.detailsPanelOffset();
        return PanelGeometry.place(
            screen(),
            this.settings.detailsCorner(),
            layout,
            size,
            detailsOffset
        );
    }

    private HudLayout layout(DragTarget target) {
        boolean drawsPanel = target == DragTarget.MAIN
            ? this.settings.backgroundOpacity().drawsPanel()
            : this.settings.detailsBackgroundOpacity().drawsPanel();
        return HudLayout.forPanel(drawsPanel);
    }

    private PanelGeometry.Screen screen() {
        return new PanelGeometry.Screen(this.width, this.height);
    }

    private void drawFrame(GuiGraphicsExtractor graphics, PanelFrame frame, int color) {
        Placement placement = frame.placement();
        Button handle = this.handles.get(frame.target());
        handle.setRectangle(placement.width(), placement.height(), placement.x(), placement.y());
        boolean selected = this.dragging == frame.target() || handle.isFocused();
        int outlineColor = selected ? SELECTED_COLOR : color;
        graphics.outline(
            placement.x() - 2,
            placement.y() - 2,
            placement.width() + 4,
            placement.height() + 4,
            outlineColor
        );
        Component label = selected ? handleLabel(frame.target()) : Component.translatable(frame.target().labelKey());
        int labelWidth = this.font.width(label) + 8;
        int labelX = Math.max(0, Math.min(placement.x(), this.width - labelWidth));
        int preferredY = placement.y() >= this.font.lineHeight + 6
            ? placement.y() - this.font.lineHeight - 5
            : placement.y() + placement.height() + 3;
        int labelY = Math.max(0, Math.min(preferredY, this.height - this.font.lineHeight - 4));
        graphics.fill(
            labelX,
            labelY,
            labelX + labelWidth,
            labelY + this.font.lineHeight + 4,
            LABEL_BACKGROUND
        );
        graphics.text(this.font, label, labelX + 4, labelY + 2, outlineColor, true);
    }

    private void drawInstructions(GuiGraphicsExtractor graphics) {
        Component instructions = Component.translatable("screen.locatorhud.panel_placement.help");
        int y = this.height / 2 - this.font.lineHeight;
        for (var line : this.font.split(instructions, Math.max(1, this.width - 12))) {
            int half = this.font.width(line) / 2 + 5;
            graphics.fill(this.width / 2 - half, y - 2, this.width / 2 + half, y + this.font.lineHeight + 2,
                INSTRUCTION_BACKGROUND);
            graphics.centeredText(this.font, line, this.width / 2, y, 0xFFFFFFFF);
            y += this.font.lineHeight + 3;
        }
    }

    /** The frame is drawn over the live HUD. Minecraft handles focus order and narration. */
    private final class PanelHandle extends Button.Plain {
        private final DragTarget target;

        PanelHandle(DragTarget target) {
            super(0, 0, 1, 1, Component.translatable(target.labelKey()), button -> {},
                message -> handleLabel(target).copy().append(" ")
                    .append(Component.translatable("screen.locatorhud.panel_placement.help")));
            this.target = target;
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            // Use the editor's existing hit priority for overlapping frames.
            return false;
        }
    }

    private static <T extends AbstractWidget> T withTooltip(T widget, String translationKey) {
        widget.setTooltip(Tooltip.create(Component.translatable(translationKey)));
        widget.setTooltipDelay(TOOLTIP_DELAY);
        return widget;
    }

    private enum DragTarget {
        MAIN("screen.locatorhud.panel_placement.main"),
        DETAILS("screen.locatorhud.panel_placement.details"),
        FPS("screen.locatorhud.panel_placement.fps");

        private final String labelKey;

        DragTarget(String labelKey) {
            this.labelKey = labelKey;
        }

        String labelKey() {
            return this.labelKey;
        }
    }

    private record PanelFrame(DragTarget target, Placement placement) {
        private PanelFrame {
            Objects.requireNonNull(target, "target");
            Objects.requireNonNull(placement, "placement");
        }

        boolean contains(double x, double y) {
            return x >= this.placement.x()
                && x < (long) this.placement.x() + this.placement.width()
                && y >= this.placement.y()
                && y < (long) this.placement.y() + this.placement.height();
        }
    }

    private record PanelFrames(PanelFrame main, PanelFrame details, PanelFrame fps) {
    }
}
