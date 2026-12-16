package saakshi.rider.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StepsTest {
    @Test
    fun notificationStepOnlyFromApi33() {
        assertEquals(listOf(Step.LANGUAGE, Step.LOCATION, Step.ACCESS, Step.MIC, Step.KEEP), steps(29))
        assertEquals(listOf(Step.LANGUAGE, Step.LOCATION, Step.ACCESS, Step.MIC, Step.KEEP), steps(32))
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
}
