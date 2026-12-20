package saakshi.shared.shift

import org.junit.Assert.assertEquals
import org.junit.Test
import saakshi.shared.shift.Toggle.Action
import saakshi.shared.shift.Toggle.State

class ToggleTest {
    @Test
    fun stateFollowsRoleAndShift() {
        assertEquals(State.UNAVAILABLE, Toggle.state(rider = false, running = false))
        assertEquals(State.ACTIVE, Toggle.state(rider = false, running = true))
        assertEquals(State.ACTIVE, Toggle.state(rider = true, running = true))
        assertEquals(State.INACTIVE, Toggle.state(rider = true, running = false))
    }

    @Test
    fun notRiderOpensApp() {
        assertEquals(Action.OPEN_APP, Toggle.tap(false, running = false, located = true, gpsOn = true))
    }

    @Test
    fun runningShiftStopsInAnyRole() {
        assertEquals(Action.STOP, Toggle.tap(false, running = true, located = true, gpsOn = true))
    }

    @Test
    fun runningStopsEvenWithoutPermissions() {
        assertEquals(Action.STOP, Toggle.tap(true, running = true, located = false, gpsOn = false))
    }

    @Test
    fun missingLocationPermissionOpensShiftTab() {
        assertEquals(Action.OPEN_SHIFT, Toggle.tap(true, running = false, located = false, gpsOn = true))
        assertEquals(Action.OPEN_SHIFT, Toggle.tap(true, running = false, located = false, gpsOn = false))
    }

    @Test
    fun locationOffStartsAndShowsWarning() {
        assertEquals(Action.START_AND_SHOW, Toggle.tap(true, running = false, located = true, gpsOn = false))
    }

    @Test
    fun readyStarts() {
        assertEquals(Action.START, Toggle.tap(true, running = false, located = true, gpsOn = true))
    }
}
