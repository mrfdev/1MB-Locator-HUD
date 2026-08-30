package dev.mrfdev.locatorhud.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RequestAdmissionStateTest {
    private static final long INTERVAL_NANOS = 750L;

    @Test
    void coalescesAnEarlyRequestBurstToOneSignedFailure() {
        RequestAdmissionState state = newState();

        assertTrue(state.consumeRequestId(1L));
        assertEquals(
                RequestAdmissionState.Decision.ADMIT,
                state.decide(1_000L));

        int signedFailures = 0;
        int dropped = 0;
        for (long requestId = 2L; requestId <= 10_001L; requestId++) {
            assertTrue(state.consumeRequestId(requestId));
            RequestAdmissionState.Decision decision = state.decide(1_001L);
            if (decision == RequestAdmissionState.Decision.REJECT_WITH_SIGNED_FAILURE) {
                signedFailures++;
            } else if (decision == RequestAdmissionState.Decision.DROP) {
                dropped++;
            }
        }

        assertEquals(1, signedFailures);
        assertEquals(9_999, dropped);
    }

    @Test
    void consumesDroppedIdsSoReplayCannotRecoverAResponse() {
        RequestAdmissionState state = newState();

        assertTrue(state.consumeRequestId(10L));
        assertEquals(
                RequestAdmissionState.Decision.ADMIT,
                state.decide(2_000L));
        assertTrue(state.consumeRequestId(20L));
        assertEquals(
                RequestAdmissionState.Decision.REJECT_WITH_SIGNED_FAILURE,
                state.decide(2_001L));
        assertTrue(state.consumeRequestId(30L));
        assertEquals(
                RequestAdmissionState.Decision.DROP,
                state.decide(2_001L));

        assertFalse(state.consumeRequestId(30L));
        assertFalse(state.consumeRequestId(20L));
        assertFalse(state.consumeRequestId(29L));
    }

    @Test
    void opensANewWindowAtTheBoundaryAndResetsTheFailureBudget() {
        RequestAdmissionState state = newState();

        assertTrue(state.consumeRequestId(1L));
        assertEquals(
                RequestAdmissionState.Decision.ADMIT,
                state.decide(10_000L));
        assertTrue(state.consumeRequestId(2L));
        assertEquals(
                RequestAdmissionState.Decision.REJECT_WITH_SIGNED_FAILURE,
                state.decide(10_749L));
        assertTrue(state.consumeRequestId(3L));
        assertEquals(
                RequestAdmissionState.Decision.DROP,
                state.decide(10_749L));

        assertTrue(state.consumeRequestId(4L));
        assertEquals(
                RequestAdmissionState.Decision.ADMIT,
                state.decide(10_750L));
        assertTrue(state.consumeRequestId(5L));
        assertEquals(
                RequestAdmissionState.Decision.REJECT_WITH_SIGNED_FAILURE,
                state.decide(10_751L));
    }

    @Test
    void sessionsHaveIndependentAdmissionBudgets() {
        RequestAdmissionState first = newState();
        RequestAdmissionState second = newState();

        assertTrue(first.consumeRequestId(1L));
        assertTrue(second.consumeRequestId(1L));
        assertEquals(
                RequestAdmissionState.Decision.ADMIT,
                first.decide(50L));
        assertEquals(
                RequestAdmissionState.Decision.ADMIT,
                second.decide(50L));
    }

    @Test
    void renewedSessionsShareTheWindowButResetRequestIds() {
        RequestAdmissionState.RateWindow rateWindow =
                new RequestAdmissionState.RateWindow(INTERVAL_NANOS);
        RequestAdmissionState firstSession = new RequestAdmissionState(rateWindow);
        RequestAdmissionState renewedSession = new RequestAdmissionState(rateWindow);

        assertTrue(firstSession.consumeRequestId(100L));
        assertEquals(RequestAdmissionState.Decision.ADMIT, firstSession.decide(1_000L));

        assertTrue(renewedSession.consumeRequestId(1L));
        assertEquals(
                RequestAdmissionState.Decision.REJECT_WITH_SIGNED_FAILURE,
                renewedSession.decide(1_001L));
        assertTrue(renewedSession.consumeRequestId(2L));
        assertEquals(RequestAdmissionState.Decision.DROP, renewedSession.decide(1_001L));
    }

    @Test
    void coalescesBusyFailuresIntoTheWindowFailureBudget() {
        RequestAdmissionState state = newState();

        assertTrue(state.consumeRequestId(1L));
        assertEquals(RequestAdmissionState.Decision.ADMIT, state.decide(5_000L));
        assertTrue(state.consumeRequestId(2L));
        assertTrue(state.reserveSignedFailure());
        assertTrue(state.consumeRequestId(3L));
        assertFalse(state.reserveSignedFailure());
        assertEquals(RequestAdmissionState.Decision.DROP, state.decide(5_001L));

        assertTrue(state.consumeRequestId(4L));
        assertEquals(RequestAdmissionState.Decision.ADMIT, state.decide(5_750L));
        assertTrue(state.reserveSignedFailure());
    }

    @Test
    void rejectsANonPositiveInterval() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new RequestAdmissionState(0L));
        assertThrows(
                IllegalArgumentException.class,
                () -> new RequestAdmissionState((RequestAdmissionState.RateWindow) null));
    }

    private static RequestAdmissionState newState() {
        return new RequestAdmissionState(INTERVAL_NANOS);
    }
}
