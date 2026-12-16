package saakshi.shared.replay

import saakshi.shared.shift.Fix
import saakshi.shared.shift.Sample

data class LogRow(val sample: Sample, val fix: Fix?)

object LogCsv {
    const val HEADER = "t_ms,ax,ay,az,gx,gy,gz,speed_mps,acc_m,is_mock,label,position,vehicle"

    fun parse(lines: Sequence<String>): Sequence<LogRow> = TODO()
}
