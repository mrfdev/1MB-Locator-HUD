package dev.mrfdev.locatorhud.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

final class CmiSpeedPolicyTest {
    @Test
    void acceptsOnlyTheRuntimeVersionVerifiedForPaper2641() {
        assertTrue(CmiSpeedPolicy.isSupportedVersion("9.8.12.3"));
        assertFalse(CmiSpeedPolicy.isSupportedVersion("9.8.9.8"));
        assertFalse(CmiSpeedPolicy.isSupportedVersion("9.8.12.2"));
        assertFalse(CmiSpeedPolicy.isSupportedVersion("9.8.12.4"));
        assertFalse(CmiSpeedPolicy.isSupportedVersion("9.8.12.3-SNAPSHOT"));
    }

    @Test
    void numericLimitsGrantOnlyPresetsWithinTheExactFiniteRange() {
        assertEquals(1, CmiSpeedPolicy.presetMaskForRange("2.49999"));
        assertEquals(3, CmiSpeedPolicy.presetMaskForRange("2.5"));
        assertEquals(3, CmiSpeedPolicy.presetMaskForRange("4.99999"));
        assertEquals(7, CmiSpeedPolicy.presetMaskForRange("5"));
        assertEquals(1, CmiSpeedPolicy.presetMaskForRange("1e9999"));
        assertEquals(1, CmiSpeedPolicy.presetMaskForRange("NaN"));
        assertEquals(1, CmiSpeedPolicy.presetMaskForRange("others"));
    }

    @Test
    void dispatchRequiresTheCurrentModeAndPresetToMatchTheUnexpiredGrant() {
        var supported = new CmiSpeedAccess.SupportState(true, "supported");
        var walking = BridgeProtocol.MovementType.WALK;
        var flying = BridgeProtocol.MovementType.FLY;
        var live = new CmiSpeedAccess.AccessSnapshot(supported, 3, 7, 7, walking, 1.0D);
        var switched = new CmiSpeedAccess.AccessSnapshot(supported, 3, 7, 7, flying, 1.0D);
        var identity = new BridgeProtocol.Identity(
                1, new byte[BridgeProtocol.NONCE_BYTES], 42L, UUID.randomUUID(), "test", 3);
        var grant = new BridgeProtocol.SnapshotFields(identity, 1L, 3, 7, walking, 1.0D, 1000L);
        assertTrue(live.mayApply(grant, BridgeProtocol.Preset.FAST, 999L));
        assertFalse(live.mayApply(grant, BridgeProtocol.Preset.MAXIMUM, 999L));
        assertFalse(live.mayApply(grant, BridgeProtocol.Preset.FAST, 1000L));
        assertFalse(live.mayApply(null, BridgeProtocol.Preset.FAST, 999L));
        assertFalse(switched.mayApply(grant, BridgeProtocol.Preset.FAST, 999L));
    }

    @Test
    void aMatchingReadbackCannotConfirmARevokedOrChangedRequest() {
        var supported = new CmiSpeedAccess.SupportState(true, "supported");
        var walking = BridgeProtocol.MovementType.WALK;
        var flying = BridgeProtocol.MovementType.FLY;
        var fast = BridgeProtocol.Preset.FAST;
        var revoked = new CmiSpeedAccess.AccessSnapshot(supported, 0, 0, 0, walking, 2.5);
        var lowered = new CmiSpeedAccess.AccessSnapshot(supported, 3, 1, 7, walking, 2.5);
        var switched = new CmiSpeedAccess.AccessSnapshot(supported, 3, 7, 7, flying, 2.5);
        assertEquals(BridgeProtocol.ResultStatus.DENIED, revoked.confirmationStatus(walking, fast));
        assertEquals(BridgeProtocol.ResultStatus.DENIED, lowered.confirmationStatus(walking, fast));
        assertEquals(BridgeProtocol.ResultStatus.FAILED, switched.confirmationStatus(walking, fast));
    }

    @Test
    void unrepresentableSpeedsProduceAnUnavailableSnapshotWithNoPresets() {
        var supported = new CmiSpeedAccess.SupportState(true, "supported");
        for (double invalid : new double[] {-1.0D, Double.NaN, Double.POSITIVE_INFINITY, 5.1D}) {
            var access = new CmiSpeedAccess.AccessSnapshot(
                    supported, 3, 7, 7, BridgeProtocol.MovementType.WALK, invalid);
            assertEquals(0, access.capabilityMask());
            assertEquals(0, access.walkPresetMask());
            assertEquals(0, access.flyPresetMask());
            assertEquals(0.0D, access.observedMultiplier());
            assertEquals(BridgeProtocol.ResultStatus.UNAVAILABLE,
                    access.confirmationStatus(BridgeProtocol.MovementType.WALK, BridgeProtocol.Preset.NORMAL));
        }
    }

    @Test
    void confirmsOnlyAnAuthorizedMatchingPaperReadbackForTheRequestedMovement() {
        var supported = new CmiSpeedAccess.SupportState(true, "supported");
        var walking = BridgeProtocol.MovementType.WALK;
        var flying = BridgeProtocol.MovementType.FLY;
        var fast = BridgeProtocol.Preset.FAST;
        var walk = new CmiSpeedAccess.AccessSnapshot(supported, 3, 3, 0, walking, walking.toMultiplier(0.5F));
        var fly = new CmiSpeedAccess.AccessSnapshot(supported, 3, 0, 7, flying, flying.toMultiplier(0.1F));
        assertEquals(BridgeProtocol.ResultStatus.APPLIED, walk.confirmationStatus(walking, fast));
        assertEquals(BridgeProtocol.ResultStatus.FAILED, fly.confirmationStatus(flying, fast));
        assertEquals(BridgeProtocol.ResultStatus.APPLIED, fly.confirmationStatus(flying, BridgeProtocol.Preset.NORMAL));
    }

    @Test
    void convertsPaperWalkAndFlySpeedsToCmiMultipliers() {
        assertEquals(2.5D, BridgeProtocol.MovementType.WALK.toMultiplier(0.5F), 0.0001D);
        assertEquals(2.5D, BridgeProtocol.MovementType.FLY.toMultiplier(0.25F), 0.0001D);
    }
}
