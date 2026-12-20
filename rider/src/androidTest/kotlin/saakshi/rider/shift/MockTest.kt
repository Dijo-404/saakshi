package saakshi.rider.shift

import android.Manifest
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import saakshi.rider.sim.Mock
import saakshi.shared.integrity.Monitor
import saakshi.shared.model.IntegrityType
import saakshi.shared.scoring.Band
import saakshi.shared.scoring.Gate
import saakshi.shared.scoring.IntegrityCounts
import saakshi.shared.scoring.Refusal
import saakshi.shared.scoring.Score
import saakshi.shared.scoring.Summary
import saakshi.shared.shift.Fix
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * A fake GPS fix from the phone's own LocationManager test provider reaches the integrity monitor flagged as mock,
 * and the signing gate refuses with MOCK_LOCATION_RECENT. Needs Saakshi as the mock location app (docs/phone-tests.md).
 */
@RunWith(AndroidJUnit4::class)
class MockTest {
    @get:Rule
    val location: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.ACCESS_FINE_LOCATION)

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val lm = context.getSystemService(LocationManager::class.java)

    @After
    fun stop() = Mock.stop(context)

    @Test
    fun mockFixRefusesPassport() {
        assumeTrue("Phone location is off; turn it on to run this test", lm.isLocationEnabled)
        assumeTrue(
            "Saakshi is not the mock location app: adb shell appops set ${context.packageName} android:mock_location allow",
            Mock.start(context),
        )
        val got = CountDownLatch(1)
        var fix: Location? = null
        val listener = object : LocationListener {
            override fun onLocationChanged(l: Location) {
                fix = l
                got.countDown()
            }

            @Deprecated("API 29")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
        }
        lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0L, 0f, listener, Looper.getMainLooper())
        try {
            assertTrue("no fix from the test provider in 15 s", got.await(15, TimeUnit.SECONDS))
        } finally {
            lm.removeUpdates(listener)
        }
        val l = checkNotNull(fix)

        // As ShiftService reads it.
        @Suppress("DEPRECATION")
        val mock = if (Build.VERSION.SDK_INT >= 31) l.isMock else l.isFromMockProvider
        assertTrue("the phone did not flag the fix as mock", mock)

        val now = System.currentTimeMillis()
        val events = Monitor().onFix(Fix(now, l.speed, l.accuracy, mock, l.latitude, l.longitude), null)
        assertEquals(listOf(IntegrityType.MOCK_FIX), events.map { it.type })

        val score = Score(
            from = LocalDate.now().minusWeeks(12),
            to = LocalDate.now(),
            weeks = emptyList(),
            summary = Summary(12, 540000, 3120, 74, 10384, 312, Band.B, 0),
            integrity = IntegrityCounts(1, 0, 0),
            demo = false,
            integrityIds = emptyList(),
        )
        assertEquals(listOf(Refusal.MOCK_LOCATION_RECENT), Gate.check(score, events, emptyList(), now))
    }
}
