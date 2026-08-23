package dev.mrfdev.locatorhud.config;

import java.util.Objects;
import java.util.Optional;

/**
 * Schedules quiet-period saves, retries transient failures, and reports status transitions once.
 */
public final class ConfigSaveCoordinator {
    private final ConfigSaveDebouncer scheduler;
    private final int retryDelayTicks;
    private LocatorHudConfigStore.SaveStatus status = LocatorHudConfigStore.SaveStatus.SAVED;

    public ConfigSaveCoordinator(int quietDelayTicks, int retryDelayTicks) {
        if (retryDelayTicks < 1) {
            throw new IllegalArgumentException("retryDelayTicks must be positive");
        }
        this.scheduler = new ConfigSaveDebouncer(quietDelayTicks);
        this.retryDelayTicks = retryDelayTicks;
    }

    public void request() {
        this.scheduler.request();
    }

    public boolean tick() {
        return this.scheduler.tick();
    }

    public boolean takePending() {
        return this.scheduler.takePending();
    }

    public void cancelPending() {
        this.scheduler.cancel();
    }

    public boolean pending() {
        return this.scheduler.pending();
    }

    public Optional<Event> record(LocatorHudConfigStore.SaveResult result) {
        Objects.requireNonNull(result, "result");
        LocatorHudConfigStore.SaveStatus nextStatus = result.status();
        if (nextStatus == LocatorHudConfigStore.SaveStatus.FAILED) {
            this.scheduler.requestAfter(this.retryDelayTicks);
        } else {
            this.scheduler.cancel();
        }

        if (nextStatus == this.status) {
            return Optional.empty();
        }

        this.status = nextStatus;
        return Optional.of(switch (nextStatus) {
            case SAVED -> Event.RECOVERED;
            case FAILED -> Event.FAILED;
            case BLOCKED_PROTECTED_CONFIG -> Event.BLOCKED;
        });
    }

    public enum Event {
        FAILED,
        BLOCKED,
        RECOVERED
    }
}
