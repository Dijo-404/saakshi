package saakshi.shared.integrity

import saakshi.shared.model.IntegrityEvent
import saakshi.shared.shift.Fix
import saakshi.shared.shift.Motion

class Monitor(val demo: Boolean = false) {
    fun onFix(fix: Fix, motion: Motion?): List<IntegrityEvent> = TODO()

    fun flush(now: Long): List<IntegrityEvent> = TODO()
}
