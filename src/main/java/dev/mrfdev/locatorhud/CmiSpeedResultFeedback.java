package dev.mrfdev.locatorhud;

import dev.mrfdev.locatorhud.cmi.CmiSpeedProtocol;
import java.util.Objects;

/** Clear local acknowledgement text derived only from a verified signed result. */
public final class CmiSpeedResultFeedback {
    private CmiSpeedResultFeedback() {
    }

    public static Feedback from(CmiSpeedProtocol.Result result) {
        Objects.requireNonNull(result, "result");
        String movementTranslationKey = switch (result.movementType()) {
            case WALK -> "value.locatorhud.cmi_speed.movement.walk";
            case FLY -> "value.locatorhud.cmi_speed.movement.fly";
        };
        String multiplier = CmiSpeedHudRow.formatMultiplier(result.currentMultiplier());
        String resultTranslationKey = switch (result.status()) {
            case APPLIED -> "message.locatorhud.cmi_speed.applied";
            case ALREADY_ACTIVE -> "message.locatorhud.cmi_speed.already_active";
            case DENIED -> "message.locatorhud.cmi_speed.denied";
            case UNAVAILABLE -> "message.locatorhud.cmi_speed.unavailable";
            case FAILED -> "message.locatorhud.cmi_speed.failed";
        };
        boolean success = result.status() == CmiSpeedProtocol.ResultStatus.APPLIED
            || result.status() == CmiSpeedProtocol.ResultStatus.ALREADY_ACTIVE;
        return new Feedback(success, resultTranslationKey, movementTranslationKey, multiplier);
    }

    public record Feedback(
        boolean success,
        String resultTranslationKey,
        String movementTranslationKey,
        String multiplier
    ) {
        public Feedback {
            if (resultTranslationKey == null
                || resultTranslationKey.isBlank()
                || movementTranslationKey == null
                || movementTranslationKey.isBlank()
                || multiplier == null
                || multiplier.isBlank()) {
                throw new IllegalArgumentException("feedback fields must not be blank");
            }
        }
    }
}
