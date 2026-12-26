package dev.mrfdev.locatorhud;

public enum FpsDisplay {
    OFF("options.off"),
    BEFORE_DIRECTION("value.locatorhud.fps.before_direction"),
    BEFORE_DETAILS("value.locatorhud.fps.before_details"),
    SEPARATE_PANEL("value.locatorhud.fps.separate_panel");

    private final String translationKey;

    FpsDisplay(String translationKey) {
        this.translationKey = translationKey;
    }

    public String translationKey() {
        return this.translationKey;
    }
}
