package saakshi.shared.shift

/** What the Quick Settings shift tile shows and does (D52). Android-free so it is unit-tested on the JVM. */
object Toggle {
    enum class State { UNAVAILABLE, ACTIVE, INACTIVE }

    enum class Action { OPEN_APP, OPEN_SHIFT, START, START_AND_SHOW, STOP }

    /** [rider]: the role can ride and the rider onboarding is finished. */
    fun state(rider: Boolean, running: Boolean) = when {
        !rider -> State.UNAVAILABLE
        running -> State.ACTIVE
        else -> State.INACTIVE
    }

    fun tap(rider: Boolean, running: Boolean, located: Boolean, notify: Boolean, gpsOn: Boolean) = when {
        !rider -> Action.OPEN_APP
        running -> Action.STOP
        // Permission prompts need the Shift tab, the same place a first Start shift asks for them.
        !located || !notify -> Action.OPEN_SHIFT
        // The shift still starts, as from the tab, but the rider sees the location-off warning.
        !gpsOn -> Action.START_AND_SHOW
        else -> Action.START
    }
}
