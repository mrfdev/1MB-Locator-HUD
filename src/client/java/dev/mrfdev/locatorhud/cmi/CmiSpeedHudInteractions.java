package dev.mrfdev.locatorhud.cmi;

import com.mojang.blaze3d.platform.InputConstants;
import dev.mrfdev.locatorhud.CmiSpeedHudHitboxes;
import dev.mrfdev.locatorhud.config.LocatorHudSettingsView;
import java.util.List;
import java.util.Objects;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.gui.screens.ChatScreen;

/** Publishes rendered preset hitboxes and handles only unconsumed chat-screen left clicks. */
public final class CmiSpeedHudInteractions {
    private final LocatorHudSettingsView settings;
    private final CmiSpeedClientRuntime runtime;
    private List<CmiSpeedHudHitboxes.PresetHitbox> hitboxes = List.of();

    public CmiSpeedHudInteractions(
        LocatorHudSettingsView settings,
        CmiSpeedClientRuntime runtime
    ) {
        this.settings = Objects.requireNonNull(settings, "settings");
        this.runtime = Objects.requireNonNull(runtime, "runtime");
    }

    public void initialize() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof ChatScreen)) {
                return;
            }
            ScreenMouseEvents.afterMouseClick(screen).register((current, event, handled) -> {
                if (handled
                    || current != screen
                    || client.gui.screen() != screen
                    || event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
                    return false;
                }
                return handleClick(event.x(), event.y());
            });
        });
    }

    public void publish(List<CmiSpeedHudHitboxes.PresetHitbox> hitboxes) {
        this.hitboxes = List.copyOf(Objects.requireNonNull(hitboxes, "hitboxes"));
    }

    public void tick() {
        if (!this.settings.enabled()
            || !this.settings.detailsPanelEnabled()
            || !this.settings.cmiSpeedControlsEnabled()) {
            clear();
        }
    }

    public void clear() {
        this.hitboxes = List.of();
    }

    private boolean handleClick(double mouseX, double mouseY) {
        if (!this.settings.enabled()
            || !this.settings.detailsPanelEnabled()
            || !this.settings.cmiSpeedControlsEnabled()) {
            return false;
        }
        for (CmiSpeedHudHitboxes.PresetHitbox hitbox : this.hitboxes) {
            if (hitbox.contains(mouseX, mouseY)) {
                return this.runtime.request(hitbox.preset());
            }
        }
        return false;
    }
}
