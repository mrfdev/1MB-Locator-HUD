package dev.mrfdev.locatorhud;

import dev.mrfdev.locatorhud.CmiSpeedHudHitboxes.LocalPresetSpan;
import dev.mrfdev.locatorhud.cmi.CmiSpeedClientRuntime;
import dev.mrfdev.locatorhud.cmi.CmiSpeedHudInteractions;
import dev.mrfdev.locatorhud.cmi.CmiSpeedProtocol;
import dev.mrfdev.locatorhud.config.BackgroundOpacity;
import dev.mrfdev.locatorhud.config.LocatorHudSettingsView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

public final class LocatorHudRenderer {
    private final LocatorHudSettingsView settings;
    private final ClientHudSampler sampler;
    private final HudPanelPlacements panelPlacements;
    private final CmiSpeedClientRuntime cmiSpeedRuntime;
    private final CmiSpeedHudInteractions cmiSpeedInteractions;

    public LocatorHudRenderer(
        LocatorHudSettingsView settings,
        ClientHudSampler sampler,
        HudPanelPlacements panelPlacements,
        CmiSpeedClientRuntime cmiSpeedRuntime,
        CmiSpeedHudInteractions cmiSpeedInteractions
    ) {
        this.settings = Objects.requireNonNull(settings, "settings");
        this.sampler = Objects.requireNonNull(sampler, "sampler");
        this.panelPlacements = Objects.requireNonNull(panelPlacements, "panelPlacements");
        this.cmiSpeedRuntime = Objects.requireNonNull(cmiSpeedRuntime, "cmiSpeedRuntime");
        this.cmiSpeedInteractions = Objects.requireNonNull(
            cmiSpeedInteractions,
            "cmiSpeedInteractions"
        );
    }

    public void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        this.cmiSpeedInteractions.clear();
        Minecraft client = Minecraft.getInstance();
        if (!this.settings.enabled() || client.font == null) {
            this.panelPlacements.update(null, null);
            return;
        }
        HudSnapshot snapshot = this.sampler.snapshot(client);
        if (snapshot == null) {
            this.panelPlacements.update(null, null);
            return;
        }

        Font font = client.font;
        HudPaletteColors palette = snapshot.paletteColors();
        PanelGeometry.Screen screen = new PanelGeometry.Screen(graphics.guiWidth(), graphics.guiHeight());
        PanelGeometry.Placement mainPlacement = this.settings.mainPanelEnabled()
            ? renderMainPanel(graphics, font, palette, snapshot, screen)
            : null;
        PanelGeometry.Placement detailsPlacement = this.settings.detailsPanelEnabled()
            ? renderDetailsPanel(graphics, font, palette, snapshot, screen, mainPlacement)
            : null;
        this.panelPlacements.update(mainPlacement, detailsPlacement);
    }

    private PanelGeometry.Placement renderMainPanel(
        GuiGraphicsExtractor graphics,
        Font font,
        HudPaletteColors palette,
        HudSnapshot snapshot,
        PanelGeometry.Screen screen
    ) {
        HudLayout layout = HudLayout.forPanel(this.settings.backgroundOpacity().drawsPanel());
        HudScale scale = this.settings.hudScale();
        CoordinateDisplayMode coordinateDisplay = DebugInfoPolicy.coordinateDisplay(
            snapshot.reducedDebugInfo(),
            this.settings.coordinateDisplay()
        );
        CoordinatePrecision precision = this.settings.precision();
        ViewDirectionDisplay directionDisplay = this.settings.viewDirectionDisplay();
        boolean directionEnabled = directionDisplay.showsDirection();
        boolean anglesEnabled = this.settings.viewAnglesEnabled();
        boolean decimalCoordinates = coordinateDisplay.showsDecimal();
        boolean blockCoordinates = coordinateDisplay.showsBlock();
        ViewAnglePrecision anglePrecision = this.settings.viewAnglePrecision();
        HudPanelContent content = MainPanelContent.compose(
            coordinateDisplay,
            this.settings.worldNameDisplay(),
            directionEnabled,
            anglesEnabled,
            new MainPanelContent.Values(
                decimalCoordinates ? precision.format(snapshot.x()) : "",
                decimalCoordinates ? precision.format(snapshot.y()) : "",
                decimalCoordinates ? precision.format(snapshot.z()) : "",
                blockCoordinates ? CoordinatePrecision.BLOCK.format(snapshot.x()) : "",
                blockCoordinates ? CoordinatePrecision.BLOCK.format(snapshot.y()) : "",
                blockCoordinates ? CoordinatePrecision.BLOCK.format(snapshot.z()) : "",
                snapshot.world(),
                directionEnabled
                    ? DirectionNameFormatter.format(
                        directionDisplay,
                        snapshot.directionName(),
                        snapshot.yaw()
                    )
                    : "",
                anglesEnabled
                    ? ViewAngleFormatter.horizontal(snapshot.yaw(), anglePrecision)
                    : "",
                anglesEnabled
                    ? ViewAngleFormatter.vertical(snapshot.pitch(), anglePrecision)
                    : "",
                coordinateLens(snapshot, precision)
            ),
            layout
        );
        if (content.isEmpty()) {
            return null;
        }
        FittedPanelContent fitted = fitPanelContent(
            font,
            content,
            layout,
            PanelGeometry.maximumContentWidth(screen, layout, scale.percentage()),
            this.settings.mainPanelWidthLimits()
        );
        content = fitted.content();
        PanelGeometry.PanelSize size = PanelGeometry.measure(
            layout,
            fitted.contentWidth(),
            font.lineHeight,
            content.rowCount(),
            scale.percentage()
        );
        PanelGeometry.Placement placement = PanelGeometry.place(
            screen,
            this.settings.corner(),
            layout,
            size,
            this.settings.mainPanelOffset()
        );

        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(placement.x(), placement.y());
            graphics.pose().scale(scale.factor(), scale.factor());
            drawPanelChrome(
                graphics,
                palette,
                layout,
                this.settings.backgroundOpacity(),
                size.unscaledWidth(),
                size.unscaledHeight()
            );
            drawContent(graphics, font, palette, layout, content);
        } finally {
            graphics.pose().popMatrix();
        }
        return placement;
    }

    private Optional<MainPanelContent.LensValues> coordinateLens(
        HudSnapshot snapshot,
        CoordinatePrecision precision
    ) {
        if (!DebugInfoPolicy.coordinateLensEnabled(
            snapshot.reducedDebugInfo(),
            this.settings.coordinateLensEnabled()
        )) {
            return Optional.empty();
        }
        return OverworldNetherLens.project(
            snapshot.sourceDimension(),
            snapshot.x(),
            snapshot.z()
        ).map(projection -> new MainPanelContent.LensValues(
            Component.translatable(projection.destination().translationKey()).getString(),
            precision.format(projection.x()),
            precision.format(projection.z())
        ));
    }

    private PanelGeometry.Placement renderDetailsPanel(
        GuiGraphicsExtractor graphics,
        Font font,
        HudPaletteColors palette,
        HudSnapshot snapshot,
        PanelGeometry.Screen screen,
        PanelGeometry.Placement mainPlacement
    ) {
        boolean biomeEnabled = this.settings.biomeEnabled();
        boolean biomeTransitionEnabled = this.settings.biomeTransitionEnabled();
        boolean movementSpeedEnabled = this.settings.movementSpeedEnabled();
        boolean targetBlockEnabled = DebugInfoPolicy.targetDetailEnabled(
            snapshot.reducedDebugInfo(),
            this.settings.targetBlockEnabled()
        );
        boolean targetFluidEnabled = DebugInfoPolicy.targetDetailEnabled(
            snapshot.reducedDebugInfo(),
            this.settings.targetFluidEnabled()
        );
        boolean targetEntityEnabled = DebugInfoPolicy.targetDetailEnabled(
            snapshot.reducedDebugInfo(),
            this.settings.targetEntityEnabled()
        );
        DetailsPanelContent.Settings settings = new DetailsPanelContent.Settings(
            biomeEnabled,
            biomeTransitionEnabled,
            movementSpeedEnabled,
            targetBlockEnabled,
            targetFluidEnabled,
            targetEntityEnabled,
            this.settings.autoHideEmptyTargetValues()
        );
        Optional<CmiSpeedClientRuntime.AuthorityView> cmiAuthority =
            this.settings.cmiSpeedControlsEnabled()
                ? this.cmiSpeedRuntime.authorityView()
                : Optional.empty();
        if (!settings.hasPotentialRows() && cmiAuthority.isEmpty()) {
            return null;
        }

        CrosshairTargets targets = snapshot.targets();
        TargetNameMode targetNameMode = this.settings.targetNameMode();
        HudPanelContent content = DetailsPanelContent.compose(
            settings,
            new DetailsPanelContent.Values(
                snapshot.biome(),
                snapshot.biomeTransition(),
                movementSpeedEnabled
                    ? MovementSpeedFormatter.format(snapshot.movementSpeed())
                    : "",
                targetBlockEnabled ? targets.block().display(targetNameMode) : "",
                targetFluidEnabled ? targets.fluid().display(targetNameMode) : "",
                targetEntityEnabled ? targets.entity().display(targetNameMode) : ""
            )
        );
        CmiSpeedHudRow.Model cmiRow = null;
        int cmiRowIndex = -1;
        if (cmiAuthority.isPresent()) {
            CmiSpeedClientRuntime.AuthorityView authority = cmiAuthority.get();
            cmiRow = CmiSpeedHudRow.compose(
                authority.movementType(),
                authority.currentMultiplier(),
                authority.walkPresetMask(),
                authority.flyPresetMask(),
                authority.canSet(),
                authority.pending()
            );
            List<HudRow> rows = new ArrayList<>(content.rows());
            cmiRowIndex = rows.size();
            rows.add(cmiRow.row());
            content = new HudPanelContent(rows);
        }
        if (content.isEmpty()) {
            return null;
        }
        HudLayout layout = HudLayout.forPanel(
            this.settings.detailsBackgroundOpacity().drawsPanel()
        );
        HudScale scale = this.settings.detailsHudScale();
        FittedPanelContent fitted = fitPanelContent(
            font,
            content,
            layout,
            PanelGeometry.maximumContentWidth(screen, layout, scale.percentage()),
            this.settings.detailsPanelWidthLimits()
        );
        content = fitted.content();
        PanelGeometry.PanelSize size = PanelGeometry.measure(
            layout,
            fitted.contentWidth(),
            font.lineHeight,
            content.rowCount(),
            scale.percentage()
        );
        boolean autoStack = mainPlacement != null
            && this.settings.detailsCorner() == this.settings.corner()
            && this.settings.detailsPanelOffset().equals(PanelGeometry.Offset.ZERO);
        PanelGeometry.Offset placementOffset = autoStack
            ? this.settings.mainPanelOffset()
            : this.settings.detailsPanelOffset();
        PanelGeometry.Placement placement = PanelGeometry.place(
            screen,
            this.settings.detailsCorner(),
            layout,
            size,
            placementOffset
        );
        if (autoStack) {
            placement = PanelGeometry.stack(
                screen,
                placement,
                mainPlacement,
                layout,
                this.settings.detailsCorner(),
                PanelGeometry.STACKED_PANEL_GAP
            );
        }

        if (cmiRow != null && cmiRow.interactive()) {
            publishCmiSpeedHitboxes(
                font,
                layout,
                scale,
                placement,
                content.rows().get(cmiRowIndex),
                cmiRow.buttonPartIndexes(),
                cmiRowIndex
            );
        }

        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(placement.x(), placement.y());
            graphics.pose().scale(scale.factor(), scale.factor());
            drawPanelChrome(
                graphics,
                palette,
                layout,
                this.settings.detailsBackgroundOpacity(),
                size.unscaledWidth(),
                size.unscaledHeight()
            );
            drawContent(graphics, font, palette, layout, content);
        } finally {
            graphics.pose().popMatrix();
        }
        return placement;
    }

    private void publishCmiSpeedHitboxes(
        Font font,
        HudLayout layout,
        HudScale scale,
        PanelGeometry.Placement placement,
        HudRow row,
        Map<CmiSpeedProtocol.Preset, Integer> buttonPartIndexes,
        int rowIndex
    ) {
        Map<Integer, CmiSpeedProtocol.Preset> presetsByPart = new HashMap<>();
        buttonPartIndexes.forEach((preset, partIndex) -> presetsByPart.put(partIndex, preset));
        List<LocalPresetSpan> spans = new ArrayList<>(buttonPartIndexes.size());
        int cursorX = layout.accentWidth() + layout.horizontalPadding();
        List<HudRowPart> parts = row.parts();
        for (int index = 0; index < parts.size(); index++) {
            HudRowPart part = parts.get(index);
            if (part instanceof HudGap gap) {
                cursorX += gap.width();
                continue;
            }
            if (part instanceof HudText text) {
                int width = font.width(text.text());
                CmiSpeedProtocol.Preset preset = presetsByPart.get(index);
                if (preset != null && width > 0) {
                    spans.add(new LocalPresetSpan(preset, cursorX, width));
                }
                cursorX += width;
            }
        }
        int localRowY = layout.verticalPadding()
            + rowIndex * (font.lineHeight + layout.rowGap());
        this.cmiSpeedInteractions.publish(CmiSpeedHudHitboxes.toGuiSpace(
            placement,
            scale.factor(),
            localRowY,
            font.lineHeight,
            spans
        ));
    }

    private void drawContent(
        GuiGraphicsExtractor graphics,
        Font font,
        HudPaletteColors palette,
        HudLayout layout,
        HudPanelContent content
    ) {
        int textX = layout.accentWidth() + layout.horizontalPadding();
        int rowY = layout.verticalPadding();
        for (HudRow row : content.rows()) {
            int cursorX = textX;
            List<HudRowPart> parts = row.parts();
            for (int index = 0; index < parts.size(); index++) {
                HudRowPart part = parts.get(index);
                if (part instanceof HudGap gap) {
                    cursorX += gap.width();
                } else if (part instanceof HudText text) {
                    graphics.text(
                        font,
                        text.text(),
                        cursorX,
                        rowY,
                        roleColor(palette, text.role()),
                        this.settings.textShadow()
                    );
                    if (index + 1 < parts.size()) {
                        cursorX += font.width(text.text());
                    }
                }
            }
            rowY += font.lineHeight + layout.rowGap();
        }
    }

    private static int roleColor(HudPaletteColors palette, HudTextRole role) {
        return switch (role) {
            case PRIMARY -> palette.primary();
            case SECONDARY -> palette.secondary();
            case ACCENT -> palette.accent();
            case X -> palette.x();
            case Y -> palette.y();
            case Z -> palette.z();
            case DIRECTION -> palette.direction();
            case WORLD -> palette.world();
            case BIOME -> palette.biome();
            case TARGET_ENTITY_LABEL -> palette.targetEntityLabel();
        };
    }

    private void drawPanelChrome(
        GuiGraphicsExtractor graphics,
        HudPaletteColors palette,
        HudLayout layout,
        BackgroundOpacity background,
        int panelWidth,
        int panelHeight
    ) {
        if (!layout.drawsPanel()) {
            return;
        }
        if (this.settings.panelShadow()) {
            int shadowAlpha = Math.min(0x50, background.alpha());
            graphics.fill(1, 2, panelWidth + 1, panelHeight + 2, shadowAlpha << 24);
        }
        graphics.fill(0, 0, panelWidth, panelHeight, background.applyTo(palette.backgroundRgb()));
        graphics.fill(0, 0, layout.accentWidth(), panelHeight, palette.accent());
    }

    private static HudPanelContent fitContent(Font font, HudPanelContent content, int maximumWidth) {
        List<HudRow> originalRows = content.rows();
        List<HudRow> fittedRows = null;
        for (int index = 0; index < originalRows.size(); index++) {
            HudRow originalRow = originalRows.get(index);
            HudRow fittedRow = fitRow(font, originalRow, maximumWidth);
            if (fittedRow != originalRow) {
                if (fittedRows == null) {
                    fittedRows = new ArrayList<>(originalRows);
                }
                fittedRows.set(index, fittedRow);
            }
        }
        return fittedRows == null ? content : new HudPanelContent(fittedRows);
    }

    private static FittedPanelContent fitPanelContent(
        Font font,
        HudPanelContent content,
        HudLayout layout,
        int screenMaximumContentWidth,
        PanelWidthLimits widthLimits
    ) {
        int naturalWidth = contentWidth(font, content);
        int constrainedWidth = widthLimits.constrainContentWidth(
            naturalWidth,
            screenMaximumContentWidth,
            layout
        );
        if (naturalWidth <= constrainedWidth) {
            return new FittedPanelContent(content, constrainedWidth);
        }
        HudPanelContent fittedContent = fitContent(font, content, constrainedWidth);
        return new FittedPanelContent(
            fittedContent,
            Math.max(constrainedWidth, contentWidth(font, fittedContent))
        );
    }

    private static HudRow fitRow(Font font, HudRow row, int maximumWidth) {
        List<HudRowPart> originalParts = row.parts();
        List<HudRowPart> fittedParts = null;
        int width = rowWidth(font, row);
        for (int index = 0; index < originalParts.size() && width > maximumWidth; index++) {
            HudRowPart part = fittedParts == null
                ? originalParts.get(index)
                : fittedParts.get(index);
            if (!(part instanceof HudText text) || !text.truncatable()) {
                continue;
            }
            int originalTextWidth = font.width(text.text());
            int availableWidth = maximumWidth - (width - originalTextWidth);
            if (originalTextWidth <= availableWidth) {
                continue;
            }
            HudText fittedText = text.withText(truncate(font, text.text(), availableWidth));
            if (fittedParts == null) {
                fittedParts = new ArrayList<>(originalParts);
            }
            fittedParts.set(index, fittedText);
            width += font.width(fittedText.text()) - originalTextWidth;
        }
        return fittedParts == null ? row : new HudRow(fittedParts);
    }

    private static int contentWidth(Font font, HudPanelContent content) {
        int maximumWidth = 0;
        for (HudRow row : content.rows()) {
            maximumWidth = Math.max(maximumWidth, rowWidth(font, row));
        }
        return maximumWidth;
    }

    private static int rowWidth(Font font, HudRow row) {
        int width = 0;
        for (HudRowPart part : row.parts()) {
            if (part instanceof HudGap gap) {
                width += gap.width();
            } else if (part instanceof HudText text) {
                width += font.width(text.text());
            }
        }
        return width;
    }

    private static String truncate(Font font, String value, int maximumWidth) {
        if (maximumWidth <= 0) {
            return "";
        }
        String ellipsis = "…";
        if (maximumWidth < font.width(ellipsis)) {
            return font.plainSubstrByWidth(value, maximumWidth);
        }
        int textWidth = Math.max(0, maximumWidth - font.width(ellipsis));
        return font.plainSubstrByWidth(value, textWidth) + ellipsis;
    }

    private record FittedPanelContent(HudPanelContent content, int contentWidth) {
        private FittedPanelContent {
            Objects.requireNonNull(content, "content");
            if (contentWidth < 0) {
                throw new IllegalArgumentException("contentWidth must not be negative");
            }
        }
    }

}
