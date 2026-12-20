package saakshi.rider.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import saakshi.rider.role.Role

class StepsTest {
    @Test
    fun notificationStepOnlyFromApi33() {
        assertEquals(listOf(Step.LANGUAGE, Step.ROLE, Step.WORK, Step.LOCATION, Step.ACCESS, Step.MIC, Step.KEEP), steps(29))
        assertEquals(listOf(Step.LANGUAGE, Step.ROLE, Step.WORK, Step.LOCATION, Step.ACCESS, Step.MIC, Step.KEEP), steps(32))
        assertEquals(Step.entries, steps(33))
        assertEquals(Step.entries, steps(37))
    }

    @Test
    fun advanceSkipsHiddenSteps() {
        assertEquals(Step.ACCESS, steps(29).after(Step.LOCATION))
        assertEquals(Step.NOTIFY, steps(33).after(Step.LOCATION))
        assertEquals(Step.LOCATION, steps(29).before(Step.ACCESS))
    }

    @Test
    fun endsAfterKeepAndStartsAtLanguage() {
        assertNull(steps(33).after(Step.KEEP))
        assertNull(steps(33).before(Step.LANGUAGE))
        assertEquals(Step.LANGUAGE, steps(29).first())
    }

    @Test
    fun lenderSkipsRiderPermissions() {
        assertEquals(listOf(Step.LANGUAGE, Step.ROLE), steps(33, Role.LENDER))
        assertNull(steps(33, Role.LENDER).after(Step.ROLE))
        assertEquals(Step.entries, steps(33, Role.TESTER))
        assertEquals(Step.entries, steps(33, null))
    }

    @Test
    fun switchingIntoRiderAsksOnlyRiderPermissions() {
        assertEquals(listOf(Step.WORK, Step.LOCATION, Step.NOTIFY, Step.ACCESS, Step.MIC, Step.KEEP), steps(33, Role.TESTER, riderOnly = true))
        assertEquals(listOf(Step.WORK, Step.LOCATION, Step.ACCESS, Step.MIC, Step.KEEP), steps(29, Role.RIDER, riderOnly = true))
    }
}
