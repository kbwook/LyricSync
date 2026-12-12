package com.lyricsync.player.audio

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.sqrt

/**
 * jetAudio+ 스타일 흔들기(Shake) 곡 넘김 감지기.
 * 가속도 센서 기반으로 기기를 흔들면 디바운스(1.2초)를 적용해 다음 곡 이벤트를 발생시킵니다.
 */
class ShakeDetector(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var onShakeCallback: (() -> Unit)? = null
    private var lastShakeTimestampMs: Long = 0L

    /** 0.0 (둔감, 3.2G) ~ 1.0 (민감, 1.8G) */
    @Volatile
    var sensitivity: Float = 0.5f

    fun start(onShake: () -> Unit) {
        if (accelerometer == null) return
        onShakeCallback = onShake
        sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI)
    }

    fun stop() {
        onShakeCallback = null
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val gX = event.values[0] / SensorManager.GRAVITY_EARTH
        val gY = event.values[1] / SensorManager.GRAVITY_EARTH
        val gZ = event.values[2] / SensorManager.GRAVITY_EARTH
        val gForce = sqrt(gX * gX + gY * gY + gZ * gZ)

        val threshold = 3.2f - (sensitivity.coerceIn(0f, 1f) * 1.4f) // 1.8G ~ 3.2G
        if (gForce > threshold) {
            val now = System.currentTimeMillis()
            if (now - lastShakeTimestampMs > 1_200L) {
                lastShakeTimestampMs = now
                onShakeCallback?.invoke()
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
