package saakshi.shared.shift

import kotlin.math.sqrt

class Heuristic : Classifier {
    override val name = "heuristic"

    override fun classify(window: Window): Motion {
        val speed = window.speedMps
        if (speed != null && speed >= VEHICLE_MPS) return Motion.VEHICLE
        val accelStd = std(window.data[6])
        val gyroMean = window.data[7].average()
        return when {
            accelStd < STILL_ACCEL_STD && gyroMean < STILL_GYRO_MEAN -> Motion.STATIONARY
            accelStd >= WALK_ACCEL_STD -> Motion.WALKING
            else -> Motion.VEHICLE
        }
    }

    private fun std(x: FloatArray): Double {
        val mean = x.average()
        return sqrt(x.sumOf { (it - mean) * (it - mean) } / x.size)
    }

    private companion object {
        const val VEHICLE_MPS = 4f
        const val STILL_ACCEL_STD = 0.3
        const val STILL_GYRO_MEAN = 0.15
        const val WALK_ACCEL_STD = 1.5
    }
}
