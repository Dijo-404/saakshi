package saakshi.shared.shift

/** What the Quick Settings shift tile shows and does (D52). Android-free so it is unit-tested on the JVM. */
object Toggle {
    enum class State { UNAVAILABLE, ACTIVE, INACTIVE }

    enum class Action { OPEN_APP, OPEN_SHIFT, START, START_AND_SHOW, STOP }

    /** [rider]: the role can ride and the rider onboarding is finished. */
    // Running first: a role switch doesn't end the shift, and the tile is then the quickest way to end it.
    fun state(rider: Boolean, running: Boolean) = when {
        running -> State.ACTIVE
        !rider -> State.UNAVAILABLE
        else -> State.INACTIVE
    }

    // No notify input: the Shift tab starts the shift whatever the notification answer, and after a
    // permanent denial a notification gate would turn the tile into a plain "open app" button.
    fun tap(rider: Boolean, running: Boolean, located: Boolean, gpsOn: Boolean) = when {
        running -> Action.STOP
        !rider -> Action.OPEN_APP
        // The location prompt needs the Shift tab, the same place a first Start shift asks for it.
        !located -> Action.OPEN_SHIFT
        // The shift still starts, as from the tab, but the rider sees the location-off warning.
        !gpsOn -> Action.START_AND_SHOW
        else -> Action.START
    }
}
