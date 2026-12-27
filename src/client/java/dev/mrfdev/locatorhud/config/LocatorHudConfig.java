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
import dev.mrfdev.locatorhud.TargetNameMode;
import dev.mrfdev.locatorhud.ViewAnglePrecision;
import dev.mrfdev.locatorhud.ViewDirectionDisplay;
import dev.mrfdev.locatorhud.WorldNameDisplay;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Objects;
import java.util.function.Consumer;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class LocatorHudConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("locatorhud");
    private static final int SAVE_DEBOUNCE_TICKS = 10;
    private static final int SAVE_RETRY_TICKS = 100;
    private static final int MAX_PENDING_NOTICES = 8;

    private final LocatorHudConfigStore store;
    private final LocatorHudSavedSetupStore savedSetupStore;
    private final LocatorHudSettings settings;
    private final ConfigSaveCoordinator settingsSaveCoordinator = new ConfigSaveCoordinator(
        SAVE_DEBOUNCE_TICKS,
        SAVE_RETRY_TICKS
    );
    private final ConfigSaveCoordinator savedSetupSaveCoordinator = new ConfigSaveCoordinator(
        SAVE_DEBOUNCE_TICKS,
        SAVE_RETRY_TICKS
    );
    private final ArrayDeque<ConfigPersistenceNotice> persistenceNotices = new ArrayDeque<>();
    private final LocatorHudConfigStore.LoadStatus loadStatus;
    private final Path recoveredBackup;
    private String persistenceBlockReason;
    private LocatorHudConfigStore.SaveResult lastSaveResult = LocatorHudConfigStore.SaveResult.saved();
    private LocatorHudConfigStore.SaveResult lastSavedSetupSaveResult =
        LocatorHudConfigStore.SaveResult.saved();
    private LocatorHudSettings savedSetup;
    private LocatorHudSettings pendingSavedSetup;

    private LocatorHudConfig(
        LocatorHudConfigStore store,
        LocatorHudConfigStore.LoadResult loadResult,
        LocatorHudSavedSetupStore savedSetupStore,
        LocatorHudSavedSetupStore.LoadResult savedSetupLoadResult
    ) {
        this.store = store;
        this.savedSetupStore = savedSetupStore;
        this.settings = loadResult.settings();
        this.savedSetup = savedSetupLoadResult.settings().orElse(null);
        this.loadStatus = loadResult.status();
        this.recoveredBackup = loadResult.backupPath();
        if (loadResult.blocksPersistence()) {
            this.persistenceBlockReason = loadResult.status()
                == LocatorHudConfigStore.LoadStatus.UNSUPPORTED_FUTURE_SCHEMA
                    ? loadResult.message()
                    : "The invalid configuration could not be backed up; use Reset to replace it explicitly";
            this.lastSaveResult = LocatorHudConfigStore.SaveResult.blocked(this.persistenceBlockReason);
            recordSettingsSaveResult(this.lastSaveResult);
        }
        if (savedSetupLoadResult.blocksPersistence()) {
            this.lastSavedSetupSaveResult = LocatorHudConfigStore.SaveResult.blocked(
                savedSetupLoadResult.message()
            );
            recordSavedSetupSaveResult(this.lastSavedSetupSaveResult);
        }
    }

    public static LocatorHudConfig load() {
        Path configDirectory = FabricLoader.getInstance().getConfigDir();
        Path path = configDirectory.resolve("locator-hud.json");
        LocatorHudConfigStore store = new LocatorHudConfigStore(path);
        LocatorHudConfigStore.LoadResult loadResult = store.load();
        LocatorHudSavedSetupStore savedSetupStore = new LocatorHudSavedSetupStore(
            configDirectory.resolve("locator-hud-saved-setup.json")
        );
        LocatorHudSavedSetupStore.LoadResult savedSetupLoadResult = savedSetupStore.load();
        LocatorHudConfig config = new LocatorHudConfig(
            store,
            loadResult,
            savedSetupStore,
            savedSetupLoadResult
        );
        config.reportLoadResult(loadResult);
        config.reportSavedSetupLoadResult(savedSetupLoadResult);
        if (loadResult.requiresWriteBack()) {
            config.save();
        }
        if (savedSetupLoadResult.requiresWriteBack()) {
            LocatorHudSettings migratedSavedSetup = savedSetupLoadResult.settings().orElseThrow();
            config.pendingSavedSetup = migratedSavedSetup.copy();
            config.persistSavedSetup();
        }
        return config;
    }

    public LocatorHudConfigStore.SaveResult save() {
        this.settingsSaveCoordinator.cancelPending();
        return persistSettings();
    }

    public void tickPersistence() {
        if (this.settingsSaveCoordinator.tick()) {
            persistSettings();
        }
        if (this.savedSetupSaveCoordinator.tick()) {
            persistSavedSetup();
        }
    }

    /** Flushes both persistence channels during client shutdown. */
    public LocatorHudConfigStore.SaveResult flushPendingSaves() {
        LocatorHudConfigStore.SaveResult result = flushPendingSettingsSave();
        if (this.savedSetupSaveCoordinator.takePending()) {
            persistSavedSetup();
        }
        return result;
    }

    /** Flushes live settings without pulling an independent Saved setup retry forward. */
    public LocatorHudConfigStore.SaveResult flushPendingSettingsSave() {
        return this.settingsSaveCoordinator.takePending()
            ? persistSettings()
            : this.lastSaveResult;
    }

    private LocatorHudConfigStore.SaveResult persistSettings() {
        this.settings.validate();
        if (this.persistenceBlockReason != null) {
            this.lastSaveResult = LocatorHudConfigStore.SaveResult.blocked(this.persistenceBlockReason);
            recordSettingsSaveResult(this.lastSaveResult);
            return this.lastSaveResult;
        }

        this.lastSaveResult = this.store.save(this.settings);
        recordSettingsSaveResult(this.lastSaveResult);
        return this.lastSaveResult;
    }

    public void reset() {
        this.persistenceBlockReason = null;
        this.settings.replaceWith(LocatorHudSettings.defaults());
        save();
    }

    public LocatorHudSettings snapshot() {
        return this.settings.copy();
    }

    public LocatorHudSettingsView settingsView() {
        return this.settings;
    }

    public void applySettings(LocatorHudSettings replacement) {
        this.settings.replaceWith(replacement);
        save();
    }

    public void applyPreset(LocatorHudPreset preset) {
        applySettings(Objects.requireNonNull(preset, "preset").applyTo(this.settings));
    }

    public boolean hasSavedSetup() {
        return this.savedSetup != null;
    }

    public boolean canSaveCurrentSetup() {
        return this.lastSavedSetupSaveResult.status()
            != LocatorHudConfigStore.SaveStatus.BLOCKED_PROTECTED_CONFIG;
    }

    public LocatorHudConfigStore.SaveResult saveCurrentSetup() {
        flushPendingSettingsSave();
        if (!canSaveCurrentSetup()) {
            return this.lastSavedSetupSaveResult;
        }
        this.pendingSavedSetup = this.settings.copy();
        this.savedSetupSaveCoordinator.cancelPending();
        return persistSavedSetup();
    }

    private LocatorHudConfigStore.SaveResult persistSavedSetup() {
        if (this.pendingSavedSetup == null) {
            return this.lastSavedSetupSaveResult;
        }

        LocatorHudSettings snapshot = this.pendingSavedSetup;
        this.lastSavedSetupSaveResult = this.savedSetupStore.save(snapshot);
        if (this.lastSavedSetupSaveResult.wasSaved()) {
            this.savedSetup = snapshot;
            this.pendingSavedSetup = null;
        }
        recordSavedSetupSaveResult(this.lastSavedSetupSaveResult);
        return this.lastSavedSetupSaveResult;
    }

    public boolean restoreSavedSetup() {
        if (this.savedSetup == null) {
            return false;
        }
        // Restoring HUD content should leave the player on their current settings page.
        LocatorHudSettings restored = this.savedSetup.copy();
        restored.setConfigLayout(this.settings.configLayout());
        restored.setConfigTab(this.settings.configTab());
        applySettings(restored);
        return true;
    }

    public LocatorHudConfigStore.SaveResult lastSavedSetupSaveResult() {
        return this.lastSavedSetupSaveResult;
    }

    public LocatorHudConfigStore.LoadStatus loadStatus() {
        return this.loadStatus;
    }

    public Path recoveredBackup() {
        return this.recoveredBackup;
    }

    public LocatorHudConfigStore.SaveResult lastSaveResult() {
        return this.lastSaveResult;
    }

    public ConfigPersistenceNotice pollPersistenceNotice() {
        return this.persistenceNotices.pollFirst();
    }

    public void setConfigLayout(ConfigScreenLayout.Style layout) {
        if (layout != this.settings.configLayout()) {
            update(settings -> settings.setConfigLayout(layout));
        }
    }

    public void setConfigTab(ConfigOption.Tab tab) {
        if (tab != this.settings.configTab()) {
            update(settings -> settings.setConfigTab(tab));
        }
    }

    public void setEnabled(boolean enabled) {
        update(settings -> settings.setEnabled(enabled));
    }

    public void toggleEnabled() {
        setEnabled(!this.settings.enabled());
    }

    public void setAccessibilitySettingsEnabled(boolean accessibilitySettingsEnabled) {
        update(settings -> settings.setAccessibilitySettingsEnabled(accessibilitySettingsEnabled));
    }

    public void setMainPanelEnabled(boolean mainPanelEnabled) {
        update(settings -> settings.setMainPanelEnabled(mainPanelEnabled));
    }

    public void setDetailsPanelEnabled(boolean detailsPanelEnabled) {
        update(settings -> settings.setDetailsPanelEnabled(detailsPanelEnabled));
    }

    public void setMainPanelPlacement(HudCorner corner, Offset offset) {
        update(settings -> settings.setMainPanelPlacement(corner, offset));
    }

    public void setFpsDisplay(FpsDisplay fpsDisplay) {
        update(settings -> settings.setFpsDisplay(fpsDisplay));
    }

    public void setFpsPanelPlacement(HudCorner corner, Offset offset) {
        update(settings -> settings.setFpsPanelPlacement(corner, offset));
    }

    public void setCoordinateDisplay(CoordinateDisplayMode coordinateDisplay) {
        update(settings -> settings.setCoordinateDisplay(coordinateDisplay));
    }

    public void setPrecision(CoordinatePrecision precision) {
        update(settings -> settings.setPrecision(precision));
    }

    public void setCoordinateLensEnabled(boolean coordinateLensEnabled) {
        update(settings -> settings.setCoordinateLensEnabled(coordinateLensEnabled));
    }

    public void setCoordinateCopyFormat(CoordinateCopyFormat coordinateCopyFormat) {
        update(settings -> settings.setCoordinateCopyFormat(coordinateCopyFormat));
    }

    public void setWorldNameDisplay(WorldNameDisplay worldNameDisplay) {
        update(settings -> settings.setWorldNameDisplay(worldNameDisplay));
    }

    public void setViewDirectionDisplay(ViewDirectionDisplay viewDirectionDisplay) {
        update(settings -> settings.setViewDirectionDisplay(viewDirectionDisplay));
    }

    public void setViewAnglesEnabled(boolean viewAnglesEnabled) {
        update(settings -> settings.setViewAnglesEnabled(viewAnglesEnabled));
    }

    public void setViewAnglePrecision(ViewAnglePrecision viewAnglePrecision) {
        update(settings -> settings.setViewAnglePrecision(viewAnglePrecision));
    }

    public void setBiomeEnabled(boolean biomeEnabled) {
        update(settings -> settings.setBiomeEnabled(biomeEnabled));
    }

    public void setBiomeTransitionEnabled(boolean biomeTransitionEnabled) {
        update(settings -> settings.setBiomeTransitionEnabled(biomeTransitionEnabled));
    }

    public void setMovementSpeedEnabled(boolean movementSpeedEnabled) {
        update(settings -> settings.setMovementSpeedEnabled(movementSpeedEnabled));
    }

    public void setCmiSpeedControlsEnabled(boolean cmiSpeedControlsEnabled) {
        update(settings -> settings.setCmiSpeedControlsEnabled(cmiSpeedControlsEnabled));
    }

    public void setTargetBlockEnabled(boolean targetBlockEnabled) {
        update(settings -> settings.setTargetBlockEnabled(targetBlockEnabled));
    }

    public void setTargetFluidEnabled(boolean targetFluidEnabled) {
        update(settings -> settings.setTargetFluidEnabled(targetFluidEnabled));
    }

    public void setTargetEntityEnabled(boolean targetEntityEnabled) {
        update(settings -> settings.setTargetEntityEnabled(targetEntityEnabled));
    }

    public void setTargetNameMode(TargetNameMode targetNameMode) {
        update(settings -> settings.setTargetNameMode(targetNameMode));
    }

    public void setAutoHideEmptyTargetValues(boolean autoHideEmptyTargetValues) {
        update(settings -> settings.setAutoHideEmptyTargetValues(autoHideEmptyTargetValues));
    }

    public void setTargetLingerEnabled(boolean targetLingerEnabled) {
        update(settings -> settings.setTargetLingerEnabled(targetLingerEnabled));
    }

    public void setHudScale(HudScale hudScale) {
        update(settings -> settings.setHudScale(hudScale));
    }

    public void setMainPanelMinimumWidth(PanelWidth minimumWidth) {
        update(settings -> settings.setMainPanelMinimumWidth(minimumWidth));
    }

    public void setMainPanelMaximumWidth(PanelWidth maximumWidth) {
        update(settings -> settings.setMainPanelMaximumWidth(maximumWidth));
    }

    public void setDetailsPanelPlacement(HudCorner corner, Offset offset) {
        update(settings -> settings.setDetailsPanelPlacement(corner, offset));
    }

    public void resetPanelPlacements() {
        update(settings -> {
            settings.setMainPanelPlacement(HudCorner.TOP_LEFT, Offset.ZERO);
            settings.setDetailsPanelPlacement(HudCorner.TOP_RIGHT, Offset.ZERO);
            settings.resetFpsPanelPlacement();
        });
    }

    public void setDetailsHudScale(HudScale detailsHudScale) {
        update(settings -> settings.setDetailsHudScale(detailsHudScale));
    }

    public void setDetailsPanelMinimumWidth(PanelWidth minimumWidth) {
        update(settings -> settings.setDetailsPanelMinimumWidth(minimumWidth));
    }

    public void setDetailsPanelMaximumWidth(PanelWidth maximumWidth) {
        update(settings -> settings.setDetailsPanelMaximumWidth(maximumWidth));
    }

    public void setPalette(ColorPalette palette) {
        update(settings -> settings.setPalette(palette));
    }

    public void setBiomeThemeOverrideEnabled(boolean biomeThemeOverrideEnabled) {
        update(settings -> settings.setBiomeThemeOverrideEnabled(biomeThemeOverrideEnabled));
    }

    public void setBackgroundOpacity(BackgroundOpacity backgroundOpacity) {
        update(settings -> settings.setBackgroundOpacity(backgroundOpacity));
    }

    public void setDetailsBackgroundOpacity(BackgroundOpacity detailsBackgroundOpacity) {
        update(settings -> settings.setDetailsBackgroundOpacity(detailsBackgroundOpacity));
    }

    public void setPanelShadow(boolean panelShadow) {
        update(settings -> settings.setPanelShadow(panelShadow));
    }

    public void setTextShadow(boolean textShadow) {
        update(settings -> settings.setTextShadow(textShadow));
    }

    private void update(Consumer<LocatorHudSettings> change) {
        change.accept(this.settings);
        this.settingsSaveCoordinator.request();
    }

    private void recordSettingsSaveResult(LocatorHudConfigStore.SaveResult result) {
        this.settingsSaveCoordinator.record(result).ifPresent(event -> {
            enqueueNotice(new ConfigPersistenceNotice(
                ConfigPersistenceNotice.Scope.SETTINGS,
                event
            ));
            if (event == ConfigSaveCoordinator.Event.FAILED) {
                LOGGER.warn(
                    "Locator HUD settings could not be saved to {}: {}",
                    this.store.path(),
                    result.message()
                );
            }
        });
    }

    private void recordSavedSetupSaveResult(LocatorHudConfigStore.SaveResult result) {
        this.savedSetupSaveCoordinator.record(result).ifPresent(event -> {
            enqueueNotice(new ConfigPersistenceNotice(
                ConfigPersistenceNotice.Scope.SAVED_SETUP,
                event
            ));
            if (event == ConfigSaveCoordinator.Event.FAILED) {
                LOGGER.warn(
                    "Locator HUD saved setup could not be written to {}: {}",
                    this.savedSetupStore.path(),
                    result.message()
                );
            }
        });
    }

    private void enqueueNotice(ConfigPersistenceNotice notice) {
        if (this.persistenceNotices.size() == MAX_PENDING_NOTICES) {
            this.persistenceNotices.removeFirst();
        }
        this.persistenceNotices.addLast(notice);
    }

    private void reportLoadResult(LocatorHudConfigStore.LoadResult result) {
        switch (result.status()) {
            case LOADED, MISSING -> {
            }
            case MIGRATED -> LOGGER.info(
                "Migrated Locator HUD settings at {} to schema {}",
                this.store.path(),
                LocatorHudConfigStore.CURRENT_SCHEMA_VERSION
            );
            case RECOVERED_MALFORMED -> {
                if (result.backupPath() != null) {
                    LOGGER.warn(
                        "Locator HUD settings at {} were invalid and defaults were loaded. Backup: {}. Cause: {}",
                        this.store.path(),
                        result.backupPath(),
                        result.message()
                    );
                } else {
                    LOGGER.warn(
                        "Locator HUD settings at {} were invalid, but no backup could be created. "
                            + "Defaults are active and persistence is blocked until Reset is used. Cause: {}",
                        this.store.path(),
                        result.message()
                    );
                }
            }
            case UNSUPPORTED_FUTURE_SCHEMA -> LOGGER.warn(
                "Locator HUD settings at {} use a newer schema. Defaults are active for this session "
                    + "and persistence is blocked until Reset is used: {}",
                this.store.path(),
                result.message()
            );
        }
    }

    private void reportSavedSetupLoadResult(LocatorHudSavedSetupStore.LoadResult result) {
        switch (result.status()) {
            case LOADED, MISSING -> {
            }
            case MIGRATED -> LOGGER.info(
                "Migrated Locator HUD saved setup at {} to schema {}",
                this.savedSetupStore.path(),
                LocatorHudConfigStore.CURRENT_SCHEMA_VERSION
            );
            case RECOVERED_MALFORMED -> LOGGER.warn(
                "Locator HUD saved setup at {} was invalid and is unavailable. Backup: {}. Cause: {}",
                this.savedSetupStore.path(),
                result.backupPath(),
                result.message()
            );
            case UNSUPPORTED_FUTURE_SCHEMA -> LOGGER.warn(
                "Locator HUD saved setup at {} uses a newer schema and is unavailable: {}",
                this.savedSetupStore.path(),
                result.message()
            );
        }
    }
}
