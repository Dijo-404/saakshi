package saakshi.shared.model

import org.junit.Assert.assertEquals
import org.junit.Test

class WorkTest {
    @Test
    fun defaultsToDelivery() {
        assertEquals(WorkProfile.DELIVERY, WorkProfile.of(null))
        assertEquals(WorkProfile.DELIVERY, WorkProfile.of("PILOT"))
        assertEquals(WorkProfile.CARE_DOMESTIC, WorkProfile.of("CARE_DOMESTIC"))
    }

    @Test
    fun modes() {
        assertEquals(
            mapOf(
                CaptureMode.MOTION to listOf(WorkProfile.DELIVERY, WorkProfile.RIDE_HAILING, WorkProfile.LOGISTICS),
                CaptureMode.VISITS to listOf(WorkProfile.HOME_SERVICES, WorkProfile.CARE_DOMESTIC),
                CaptureMode.PAYOUT_ONLY to listOf(WorkProfile.FREELANCE_ONLINE),
            ),
            WorkProfile.entries.groupBy { it.mode },
        )
    }
}
