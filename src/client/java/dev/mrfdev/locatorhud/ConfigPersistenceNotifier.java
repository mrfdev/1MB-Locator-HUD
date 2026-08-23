package dev.mrfdev.locatorhud;

import dev.mrfdev.locatorhud.config.ConfigPersistenceNotice;
import dev.mrfdev.locatorhud.config.LocatorHudConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;

final class ConfigPersistenceNotifier {
    private static final SystemToast.SystemToastId SETTINGS_TOAST =
        new SystemToast.SystemToastId();
    private static final SystemToast.SystemToastId SAVED_SETUP_TOAST =
        new SystemToast.SystemToastId();

    void tick(Minecraft client, LocatorHudConfig config) {
        ConfigPersistenceNotice notice = config.pollPersistenceNotice();
        if (notice == null) {
            return;
        }

        SystemToast.addOrUpdate(
            client.gui.toastManager(),
            notice.scope() == ConfigPersistenceNotice.Scope.SETTINGS
                ? SETTINGS_TOAST
                : SAVED_SETUP_TOAST,
            Component.translatable("message.locatorhud.persistence_title"),
            Component.translatable(messageKey(notice))
        );
    }

    private static String messageKey(ConfigPersistenceNotice notice) {
        return switch (notice.scope()) {
            case SETTINGS -> switch (notice.event()) {
                case FAILED -> "message.locatorhud.settings_save_failed";
                case BLOCKED -> "message.locatorhud.settings_save_blocked";
                case RECOVERED -> "message.locatorhud.settings_save_recovered";
            };
            case SAVED_SETUP -> switch (notice.event()) {
                case FAILED -> "message.locatorhud.saved_setup_save_failed";
                case BLOCKED -> "message.locatorhud.saved_setup_save_blocked";
                case RECOVERED -> "message.locatorhud.saved_setup_save_recovered";
            };
        };
    }
}
