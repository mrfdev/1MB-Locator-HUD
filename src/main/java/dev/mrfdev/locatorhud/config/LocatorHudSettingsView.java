package dev.mrfdev.locatorhud.config;

import dev.mrfdev.locatorhud.ConfigOption;
import dev.mrfdev.locatorhud.ConfigScreenLayout;
import dev.mrfdev.locatorhud.CoordinateCopyFormat;
import dev.mrfdev.locatorhud.CoordinateDisplayMode;
import dev.mrfdev.locatorhud.CoordinatePrecision;
import dev.mrfdev.locatorhud.FpsDisplay;
import dev.mrfdev.locatorhud.HudScale;
import dev.mrfdev.locatorhud.PanelGeometry.Offset;
import dev.mrfdev.locatorhud.PanelWidth;
import dev.mrfdev.locatorhud.PanelWidthLimits;
import dev.mrfdev.locatorhud.TargetNameMode;
import dev.mrfdev.locatorhud.ViewAnglePrecision;
import dev.mrfdev.locatorhud.ViewDirectionDisplay;
import dev.mrfdev.locatorhud.WorldNameDisplay;

/**
 * Live, read-only access to the current Locator HUD settings.
 * Mutations remain on the client configuration facade so they retain persistence semantics.
 */
public interface LocatorHudSettingsView {
    ConfigScreenLayout.Style configLayout();

    ConfigOption.Tab configTab();

    boolean enabled();

    boolean accessibilitySettingsEnabled();

    boolean mainPanelEnabled();

    boolean detailsPanelEnabled();

    FpsDisplay fpsDisplay();

    boolean fpsPanelDetached();

    HudCorner fpsCorner();

    Offset fpsPanelOffset();

    HudCorner corner();

    Offset mainPanelOffset();

    CoordinateDisplayMode coordinateDisplay();

    CoordinatePrecision precision();

    boolean coordinateLensEnabled();

    CoordinateCopyFormat coordinateCopyFormat();

    WorldNameDisplay worldNameDisplay();

    ViewDirectionDisplay viewDirectionDisplay();

    boolean viewAnglesEnabled();

    ViewAnglePrecision viewAnglePrecision();

    boolean biomeEnabled();

    boolean biomeTransitionEnabled();

    boolean movementSpeedEnabled();

    boolean cmiSpeedControlsEnabled();

    boolean targetBlockEnabled();

    boolean targetFluidEnabled();

    boolean targetEntityEnabled();

    TargetNameMode targetNameMode();

    boolean autoHideEmptyTargetValues();

    boolean targetLingerEnabled();

    HudScale hudScale();

    PanelWidthLimits mainPanelWidthLimits();

    PanelWidth mainPanelMinimumWidth();

    PanelWidth mainPanelMaximumWidth();

    HudCorner detailsCorner();

    Offset detailsPanelOffset();

    HudScale detailsHudScale();

    PanelWidthLimits detailsPanelWidthLimits();

    PanelWidth detailsPanelMinimumWidth();

    PanelWidth detailsPanelMaximumWidth();

    ColorPalette palette();

    boolean biomeThemeOverrideEnabled();

    BackgroundOpacity backgroundOpacity();

    BackgroundOpacity detailsBackgroundOpacity();

    boolean panelShadow();

    boolean textShadow();
}
