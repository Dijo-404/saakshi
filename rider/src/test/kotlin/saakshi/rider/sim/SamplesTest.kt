package saakshi.rider.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SamplesTest {
    private val samples = parseSamples(File("../samples/notifications.json").readText())

    @Test
    fun loadsAllThirtyWithN01First() {
        assertEquals(30, samples.size)
        val n01 = samples.first { it.id == "n01" }
        assertEquals("com.quickbite.partner", n01.pkg)
        assertTrue(n01.text.contains("₹1,240.50"))
    }

    @Test
    fun everyPlatformHasAFictionalName() {
        assertEquals(
            setOf("QuickBite Partner", "ZipKart Rider", "RideNow Driver"),
            samples.map { platform(it.pkg) }.toSet(),
        )
    }

    @Test
    fun otherGigWorkHasFictionalNames() {
        val more = parseSamples(File("../samples/notifications_more.json").readText())
        assertEquals(30, more.size)
        assertTrue(more.none { it.id in samples.map(Sample::id) })
        assertEquals(
            setOf("RideKar Driver", "HaulMate Partner", "TidyNest Pro", "KinCare Helper", "TaskLoom"),
            more.map { platform(it.pkg) }.toSet(),
        )
    }
}
