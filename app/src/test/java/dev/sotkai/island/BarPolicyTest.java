package dev.sotkai.island;

import org.junit.Test;
import static dev.sotkai.island.BarPolicy.State.*;
import static dev.sotkai.island.BarPolicy.decide;
import static org.junit.Assert.assertEquals;

public class BarPolicyTest {
    @Test public void turningOffWinsOverAnInFlightRequestOrActiveWorker() {
        assertEquals(OFF, decide(false, true, true, true, true, true, true, true));
        assertEquals(OFF, decide(false, true, true, true, false, true, true, false));
    }

    @Test public void noServiceMeansNoGlobalChange() {
        assertEquals(PAUSED, decide(true, false, true, true, true, true, false, true));
    }

    @Test public void secondaryUsersNeverConnect() {
        assertEquals(UNSUPPORTED, decide(true, true, false, true, true, true, false, true));
    }

    @Test public void binderLossWinsEvenWithAnActiveWorker() {
        assertEquals(NO_BINDER, decide(true, true, true, false, true, true, false, true));
    }

    @Test public void startupOrRevokedPermissionDoesNotPrompt() {
        assertEquals(NO_PERMISSION, decide(true, true, true, true, false, false, false, false));
        assertEquals(NO_PERMISSION, decide(true, true, true, true, false, false, false, true));
    }

    @Test public void onlyExplicitOrPendingRequestsAreShown() {
        assertEquals(REQUESTING, decide(true, true, true, true, false, true, false, false));
        assertEquals(REQUESTING, decide(true, true, true, true, false, false, true, false));
    }

    @Test public void permissionAloneIsNotProofOfAnActiveWorker() {
        assertEquals(CONNECTING, decide(true, true, true, true, true, false, false, false));
        assertEquals(ACTIVE, decide(true, true, true, true, true, false, false, true));
    }
}
