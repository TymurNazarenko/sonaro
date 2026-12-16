package de.thb.sonaro

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import android.view.WindowManager
import android.widget.Button
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class AlertActivity : ComponentActivity() {
    private companion object {
        const val TAG = "Sonaro"
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.i("AlertActivity", "onCreate")

        val alertDurationMs = intent.getLongExtra("alertDurationMs", 30000)
        mainHandler.postDelayed(stopAlertRunnable, alertDurationMs)

        setShowWhenLocked(true)
        setTurnScreenOn(true)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // Full brightness, for this window only
        window.attributes = window.attributes.apply {
            screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
        }

        setContentView(R.layout.activity_alarm)

        // Hide status and navigation bars
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        findViewById<Button>(R.id.btnOff).setOnClickListener {
            val intent = Intent(this, SonaroWakeWordService::class.java).apply {
                action = SonaroWakeWordService.ACTION_ALERT_BUTTON
            }
            startService(intent)
            finish()
        }
    }
    private fun stopAlert() {
        Log.d("AlertActivity", "stopAlert")
        // TODO: Send a stopAlert to the foreground service
        finish()
    }
    private val stopAlertRunnable = Runnable { stopAlert() }
}