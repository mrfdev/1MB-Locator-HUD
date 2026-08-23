package dev.mrfdev.locatorhud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mrfdev.locatorhud.cmi.CmiSpeedProtocol;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class CmiSpeedResultFeedbackTest {
    private static final CmiSpeedProtocol.Identity IDENTITY = new CmiSpeedProtocol.Identity(
        CmiSpeedProtocol.VERSION,
        1,
        new byte[CmiSpeedProtocol.NONCE_BYTES],
        7L,
        UUID.fromString("00000000-0000-0000-0000-000000000007"),
        "test-server",
        CmiSpeedProtocol.CAPABILITY_READ | CmiSpeedProtocol.CAPABILITY_SET
    );

    @Test
    void appliedAndAlreadyActiveAreClearSuccessAcknowledgements() {
        CmiSpeedResultFeedback.Feedback applied = CmiSpeedResultFeedback.from(result(
            CmiSpeedProtocol.ResultStatus.APPLIED,
            2.5D
        ));
        CmiSpeedResultFeedback.Feedback already = CmiSpeedResultFeedback.from(result(
            CmiSpeedProtocol.ResultStatus.ALREADY_ACTIVE,
            2.5D
        ));

        assertTrue(applied.success());
        assertEquals("message.locatorhud.cmi_speed.applied", applied.resultTranslationKey());
        assertEquals("value.locatorhud.cmi_speed.movement.walk", applied.movementTranslationKey());
        assertEquals("2.5×", applied.multiplier());
        assertTrue(already.success());
        assertEquals(
            "message.locatorhud.cmi_speed.already_active",
            already.resultTranslationKey()
        );
        assertEquals("value.locatorhud.cmi_speed.movement.walk", already.movementTranslationKey());
        assertEquals("2.5×", already.multiplier());
    }

    @Test
    void denialUnavailableAndFailureAreNotReportedAsSuccess() {
        for (CmiSpeedProtocol.ResultStatus status : new CmiSpeedProtocol.ResultStatus[] {
            CmiSpeedProtocol.ResultStatus.DENIED,
            CmiSpeedProtocol.ResultStatus.UNAVAILABLE,
            CmiSpeedProtocol.ResultStatus.FAILED
        }) {
            CmiSpeedResultFeedback.Feedback feedback = CmiSpeedResultFeedback.from(
                result(status, 1.0D)
            );
            assertFalse(feedback.success());
            assertFalse(feedback.resultTranslationKey().isBlank());
            assertEquals("value.locatorhud.cmi_speed.movement.walk", feedback.movementTranslationKey());
            assertEquals("1×", feedback.multiplier());
        }
    }

    private static CmiSpeedProtocol.Result result(
        CmiSpeedProtocol.ResultStatus status,
        double multiplier
    ) {
        return new CmiSpeedProtocol.Result(
            IDENTITY,
            2L,
            1L,
            status,
            CmiSpeedProtocol.MovementType.WALK,
            multiplier,
            CmiSpeedProtocol.PRESET_ONE_X,
            0,
            System.currentTimeMillis() + 1_000L,
            new byte[CmiSpeedProtocol.SIGNATURE_BYTES]
        );
    }
}
