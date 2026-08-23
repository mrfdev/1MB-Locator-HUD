package dev.mrfdev.locatorhud.config;

import java.util.Objects;

public record ConfigPersistenceNotice(Scope scope, ConfigSaveCoordinator.Event event) {
    public ConfigPersistenceNotice {
        Objects.requireNonNull(scope, "scope");
        Objects.requireNonNull(event, "event");
    }

    public enum Scope {
        SETTINGS,
        SAVED_SETUP
    }
}
