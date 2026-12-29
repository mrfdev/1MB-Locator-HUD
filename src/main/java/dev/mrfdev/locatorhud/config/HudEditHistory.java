package dev.mrfdev.locatorhud.config;

import dev.mrfdev.locatorhud.ConfigOption;

/** One settings visit, including child screens. No history is persisted or attached to the live config. */
final class HudEditHistory {
    private final LocatorHudSettings opening;
    private LocatorHudSettings current;
    private LocatorHudSettings previous;

    HudEditHistory(LocatorHudSettings initial) {
        this.opening = initial.copy();
        this.current = this.opening;
    }

    boolean record(LocatorHudSettings snapshot) {
        if (!differs(this.current, snapshot)) {
            return false;
        }
        this.previous = this.current;
        this.current = snapshot.copy();
        return true;
    }

    boolean canUndo() {
        return this.previous != null;
    }

    boolean canRevert() {
        return differs(this.opening, this.current);
    }

    LocatorHudSettings undo() {
        if (canUndo()) {
            this.current = this.previous;
            this.previous = null;
        }
        return this.current.copy();
    }

    LocatorHudSettings revert() {
        record(this.opening);
        return this.current.copy();
    }

    private static boolean differs(LocatorHudSettingsView a, LocatorHudSettingsView b) {
        for (ConfigOption option : ConfigOption.values()) {
            if (option.differs(a, b)) {
                return true;
            }
        }
        return false;
    }
}
