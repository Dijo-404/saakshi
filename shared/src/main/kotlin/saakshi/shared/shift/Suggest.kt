package saakshi.shared.shift

/** Whether an activity-transition wake-up may post a "Start your shift?" suggestion (D54). */
object Suggest {
    const val COOLDOWN_MS = 30 * 60_000L

    fun now(enabled: Boolean, canRide: Boolean, running: Boolean, last: Long, time: Long): Boolean =
        // A clock set backwards (time < last) must not mute suggestions until it catches up.
        enabled && canRide && !running && (last == 0L || time - last !in 0 until COOLDOWN_MS)
}
