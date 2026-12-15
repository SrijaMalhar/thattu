package com.srijamalhar.thattu.platform.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import com.srijamalhar.thattu.core.slope.Vec3
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.toList

/**
 * The phone's gravity vector. The sensor is registered only while the flow is collected,
 * so it never runs in the background.
 */
class GravitySensor(context: Context) {

    private val manager: SensorManager? = context.getSystemService(SensorManager::class.java)
    private val sensor: Sensor? =
        manager?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    val available: Boolean get() = sensor != null

    fun readings(): Flow<Vec3> = callbackFlow {
        val m = manager
        val s = sensor
        if (m == null || s == null) {
            close(IllegalStateException("this phone has no gravity sensor"))
            return@callbackFlow
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                trySend(Vec3(event.values[0].toDouble(), event.values[1].toDouble(), event.values[2].toDouble()))
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        m.registerListener(listener, s, SensorManager.SENSOR_DELAY_GAME)
        awaitClose { m.unregisterListener(listener) }
    }

    /** Collects readings for [durationMs] while the phone rests on the floor. */
    suspend fun sample(durationMs: Long = 1500): List<Vec3> {
        val until = SystemClock.elapsedRealtime() + durationMs
        return readings().takeWhile { SystemClock.elapsedRealtime() < until }.toList()
    }
}
