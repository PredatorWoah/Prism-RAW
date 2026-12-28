package com.rawr.camera.integration

import com.rawr.camera.BuildConfig
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.sqrt

/** Slow entry and fast exit prevent the shutter budget oscillating during hand tremor. */
internal class NightStability {
    private var quietSince = -1L
    private var last = -1L
    var braced = false
        private set
    var speed = 0f
        private set

    fun sample(ns: Long, x: Float, y: Float, z: Float) {
        val rate = sqrt(x * x + y * y + z * z)
        if (!rate.isFinite() || ns <= last || ns - last > 250_000_000L) {
            quietSince = -1L
            braced = false
            speed = 0f
        }
        last = ns
        if (!rate.isFinite()) return
        speed += .24f * (rate - speed)
        if (speed > (if (braced) .024f else .012f) || rate > .080f) {
            quietSince = -1L
            braced = false
        } else {
            if (quietSince < 0) quietSince = ns
            if (ns - quietSince >= 1_400_000_000L) braced = true
        }
    }
}

internal class NightStabilityTracker(
    context: Context,
    private val report: (Boolean, Float) -> Unit
) : SensorEventListener {
    private val manager = context.getSystemService(SensorManager::class.java)
    private val motion = NightStability()
    private var active = false
    private var lastReport = -1L
    private var previous = false

    fun start() {
        if (active) return
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE) ?: return
        active = manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
        if (BuildConfig.DEBUG) android.util.Log.i("PrismNight", "gyro registered=$active")
    }

    fun stop() {
        if (!active) return
        active = false
        manager?.unregisterListener(this)
        if (BuildConfig.DEBUG) android.util.Log.i("PrismNight", "gyro unregistered")
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!active) return
        motion.sample(event.timestamp, event.values[0], event.values[1], event.values[2])
        if (previous != motion.braced || event.timestamp - lastReport >= 50_000_000L) {
            if (BuildConfig.DEBUG && previous != motion.braced)
                android.util.Log.i("PrismNight", "braced=${motion.braced} rad/s=${motion.speed}")
            previous = motion.braced
            lastReport = event.timestamp
            report(previous, motion.speed)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
