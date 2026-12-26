package com.example.obdpulse.obd

import kotlin.math.abs

/**
 * Estimates the current gear from engine speed and vehicle speed. Generic
 * OBD-II has no gear PID, so the ratio rpm / (km/h) is matched to the six gear
 * ratios of a 6-speed automatic.
 *
 * With 235/60 R17 tires and a 3.23 final drive the ratios give these engine
 * speeds per km/h: 110 / 71 / 46 / 35 / 24 / 18 rpm.
 *
 * Hysteresis: the estimate stays in the current gear until the ratio clearly
 * leaves that gear's band. This stops the display from flicking between two
 * gears during shifts and on small RPM changes.
 */
object GearEstimator {
    private val RPM_PER_KMH = doubleArrayOf(110.0, 71.0, 46.0, 35.0, 24.0, 18.0)
    private const val HYSTERESIS = 0.14
    const val TOP_GEAR = 6

    fun estimate(rpm: Int, speedKmh: Int, currentGear: Int = 0): Int {
        if (speedKmh < 5 || rpm < 600) return 0
        val ratio = rpm.toDouble() / speedKmh.toDouble()
        var best = 1
        var bestDiff = Double.MAX_VALUE
        for (i in RPM_PER_KMH.indices) {
            val diff = abs(ratio - RPM_PER_KMH[i])
            if (diff < bestDiff) {
                bestDiff = diff
                best = i + 1
            }
        }
        if (currentGear in 1..TOP_GEAR && currentGear != best) {
            val currentRatio = RPM_PER_KMH[currentGear - 1]
            val band = currentRatio * HYSTERESIS
            if (ratio in (currentRatio - band)..(currentRatio + band)) return currentGear
        }
        return best
    }

    /** Engine speed per km/h for a gear, used by mock data. */
    fun rpmPerKmh(gear: Int): Double =
        if (gear in 1..TOP_GEAR) RPM_PER_KMH[gear - 1] else 0.0
}
