package com.fieldnote.music.ui.home

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.PowerManager
import android.view.Surface
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.atan2
import kotlin.math.hypot

/** Both cards share one listener. Recenter on resume so the normal reading angle is neutral. */
@Composable
internal fun rememberTiltState(): State<Offset> {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val view = LocalView.current
    var tilt by remember { mutableStateOf(Offset.Zero) }
    var sweep by remember { mutableStateOf(false) }

    DisposableEffect(context, lifecycle, view) {
        val manager = context.getSystemService(SensorManager::class.java)
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val power = context.getSystemService(PowerManager::class.java)
        var neutral: Offset? = null
        var registered = false
        val listener = object : SensorEventListener {
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

            override fun onSensorChanged(event: SensorEvent) {
                val (x, y, z) = event.values
                val roll = atan2(x, hypot(y, z))
                val pitch = atan2(y, hypot(x, z))
                val angle = when (view.display?.rotation) {
                    Surface.ROTATION_90 -> Offset(y = -roll, x = pitch)
                    Surface.ROTATION_180 -> Offset(-roll, -pitch)
                    Surface.ROTATION_270 -> Offset(-pitch, roll)
                    else -> Offset(roll, pitch)
                }
                val origin = neutral ?: angle.also { neutral = it }
                // ~26 degrees of movement covers the full range of the foil reflection.
                val delta = (angle - origin) / 0.45f
                tilt = Offset(delta.x.coerceIn(-1f, 1f), delta.y.coerceIn(-1f, 1f))
            }
        }

        fun update() {
            val resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            val useSensor = resumed && power?.isPowerSaveMode != true && sensor != null
            if (useSensor && !registered) {
                neutral = null
                registered = manager?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI) == true
            } else if (!useSensor && registered) {
                manager?.unregisterListener(listener)
                registered = false
                tilt = Offset.Zero
            }
            sweep = resumed && !registered
        }

        val powerReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = update()
        }
        ContextCompat.registerReceiver(
            context, powerReceiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        val observer = LifecycleEventObserver { _, _ -> update() }
        lifecycle.addObserver(observer)
        update()
        onDispose {
            context.unregisterReceiver(powerReceiver)
            lifecycle.removeObserver(observer)
            manager?.unregisterListener(listener)
        }
    }

    if (sweep) {
        val progress = rememberInfiniteTransition(label = "UR foil").animateFloat(
            initialValue = -1f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(4500, easing = LinearEasing)),
            label = "Sweep"
        )
        return remember(progress) { derivedStateOf { Offset(progress.value, 0f) } }
    }
    val x = animateFloatAsState(tilt.x, spring(stiffness = 150f), label = "Roll")
    val y = animateFloatAsState(tilt.y, spring(stiffness = 150f), label = "Pitch")
    return remember(x, y) { derivedStateOf { Offset(x.value, y.value) } }
}
