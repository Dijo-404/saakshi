package saakshi.shared.replay

import saakshi.shared.shift.Fix
import saakshi.shared.shift.Sample

data class LogRow(val sample: Sample, val fix: Fix?)

object LogCsv {
    const val HEADER = "t_ms,ax,ay,az,gx,gy,gz,speed_mps,acc_m,is_mock,label,position,vehicle"

    fun parse(lines: Sequence<String>): Sequence<LogRow> = lines.mapNotNull(::row)

    private fun row(line: String): LogRow? {
        val c = line.split(',')
        if (c.size < 10) return null
        val t = c[0].trim().toLongOrNull() ?: return null
        val imu = (1..6).map { c[it].trim().toFloatOrNull() ?: return null }
        val sample = Sample(t, imu[0], imu[1], imu[2], imu[3], imu[4], imu[5])
        val speed = c[7].trim().toFloatOrNull()
        val accuracy = c[8].trim().toFloatOrNull()
        val fix = if (speed != null && accuracy != null) Fix(t, speed, accuracy, c[9].trim() == "1") else null
        return LogRow(sample, fix)
    }
}
