package dev.visalan.instastopper.setup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupStatusTest {
    private val pkg = "dev.visalan.instastopper"
    private val cls = "dev.visalan.instastopper.service.InstagramAccessibilityService"

    @Test fun nullOrBlankIsNotListed() {
        assertFalse(isServiceListed(null, pkg, cls))
        assertFalse(isServiceListed("", pkg, cls))
    }

    @Test fun fullFormIsListed() {
        assertTrue(isServiceListed("com.other/com.other.Svc:$pkg/$cls", pkg, cls))
    }

    @Test fun shortFormIsListed() {
        assertTrue(isServiceListed("$pkg/.service.InstagramAccessibilityService", pkg, cls))
    }

    @Test fun otherServicesOnlyIsNotListed() {
        assertFalse(isServiceListed("com.other/com.other.Svc", pkg, cls))
    }

    @Test fun stepStateMapping() {
        assertEquals(StepState.Done, toStepState(true))
        assertEquals(StepState.NotDone, toStepState(false))
    }
}
