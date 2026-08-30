package dev.mrfdev.locatorhud.bridge;

final class RequestAdmissionState {
    enum Decision {
        ADMIT,
        REJECT_WITH_SIGNED_FAILURE,
        DROP
    }

    private final RateWindow rateWindow;
    private long lastRequestId;

    RequestAdmissionState(long minimumIntervalNanos) {
        this(new RateWindow(minimumIntervalNanos));
    }

    RequestAdmissionState(RateWindow rateWindow) {
        if (rateWindow == null) {
            throw new IllegalArgumentException("rateWindow must not be null");
        }
        this.rateWindow = rateWindow;
    }

    boolean consumeRequestId(long requestId) {
        if (requestId <= lastRequestId) {
            return false;
        }
        lastRequestId = requestId;
        return true;
    }

    Decision decide(long nowNanos) {
        return rateWindow.decide(nowNanos);
    }

    boolean reserveSignedFailure() {
        return rateWindow.reserveSignedFailure();
    }

    static final class RateWindow {
        private final long minimumIntervalNanos;
        private long lastAdmittedAtNanos;
        private boolean hasAdmittedRequest;
        private boolean rejectionReported;

        RateWindow(long minimumIntervalNanos) {
            if (minimumIntervalNanos <= 0L) {
                throw new IllegalArgumentException("minimumIntervalNanos must be positive");
            }
            this.minimumIntervalNanos = minimumIntervalNanos;
        }

        private Decision decide(long nowNanos) {
            if (isExpired(nowNanos)) {
                hasAdmittedRequest = true;
                lastAdmittedAtNanos = nowNanos;
                rejectionReported = false;
                return Decision.ADMIT;
            }
            return reserveSignedFailure()
                    ? Decision.REJECT_WITH_SIGNED_FAILURE
                    : Decision.DROP;
        }

        private boolean reserveSignedFailure() {
            if (!hasAdmittedRequest || rejectionReported) {
                return false;
            }
            rejectionReported = true;
            return true;
        }

        boolean isExpired(long nowNanos) {
            return !hasAdmittedRequest
                    || nowNanos - lastAdmittedAtNanos >= minimumIntervalNanos;
        }
    }
}
