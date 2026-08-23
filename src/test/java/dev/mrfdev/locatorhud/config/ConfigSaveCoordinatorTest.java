package dev.mrfdev.locatorhud.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class ConfigSaveCoordinatorTest {
    @Test
    void ordinaryChangesUseTheShortQuietPeriod() {
        ConfigSaveCoordinator coordinator = new ConfigSaveCoordinator(2, 4);

        assertTrue(
            coordinator.record(LocatorHudConfigStore.SaveResult.saved()).isEmpty()
        );
        coordinator.request();

        assertFalse(coordinator.tick());
        assertTrue(coordinator.tick());
        assertFalse(coordinator.pending());
    }

    @Test
    void aFailureReportsOnceAndSchedulesQuietRetries() {
        ConfigSaveCoordinator coordinator = new ConfigSaveCoordinator(2, 4);

        assertSame(
            ConfigSaveCoordinator.Event.FAILED,
            coordinator.record(LocatorHudConfigStore.SaveResult.failed("read only"))
                .orElseThrow()
        );
        assertTrue(coordinator.pending());
        assertFalse(coordinator.tick());
        assertFalse(coordinator.tick());
        assertFalse(coordinator.tick());
        assertTrue(coordinator.tick());

        assertTrue(
            coordinator.record(LocatorHudConfigStore.SaveResult.failed("still read only"))
                .isEmpty()
        );
        assertTrue(coordinator.pending());
    }

    @Test
    void recoveryReportsOnceAndStopsRetrying() {
        ConfigSaveCoordinator coordinator = new ConfigSaveCoordinator(2, 4);
        coordinator.record(LocatorHudConfigStore.SaveResult.failed("read only"));

        assertSame(
            ConfigSaveCoordinator.Event.RECOVERED,
            coordinator.record(LocatorHudConfigStore.SaveResult.saved()).orElseThrow()
        );
        assertFalse(coordinator.pending());
        assertTrue(
            coordinator.record(LocatorHudConfigStore.SaveResult.saved()).isEmpty()
        );
    }

    @Test
    void protectedFilesReportOnceWithoutPointlessRetries() {
        ConfigSaveCoordinator coordinator = new ConfigSaveCoordinator(2, 4);

        assertSame(
            ConfigSaveCoordinator.Event.BLOCKED,
            coordinator.record(LocatorHudConfigStore.SaveResult.blocked("future schema"))
                .orElseThrow()
        );
        assertFalse(coordinator.pending());
        assertTrue(
            coordinator.record(LocatorHudConfigStore.SaveResult.blocked("future schema"))
                .isEmpty()
        );
    }

    @Test
    void aNewChangeDuringFailureUsesTheNormalQuietPeriod() {
        ConfigSaveCoordinator coordinator = new ConfigSaveCoordinator(2, 8);
        coordinator.record(LocatorHudConfigStore.SaveResult.failed("read only"));

        coordinator.request();

        assertFalse(coordinator.tick());
        assertTrue(coordinator.tick());
    }

    @Test
    void rejectsInvalidRetryDelays() {
        assertThrows(IllegalArgumentException.class, () -> new ConfigSaveCoordinator(1, 0));
        assertThrows(IllegalArgumentException.class, () -> new ConfigSaveCoordinator(1, -1));
    }
}
