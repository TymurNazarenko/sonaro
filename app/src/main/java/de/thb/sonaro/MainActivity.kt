package de.thb.sonaro

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import android.widget.Button
import android.widget.ImageButton
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import android.net.Uri
import android.provider.Settings
import androidx.core.net.toUri
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.view.View
import android.widget.CheckBox
import android.widget.SeekBar
import android.widget.TextView
import android.provider.OpenableColumns
import android.Manifest.permission.RECORD_AUDIO
import android.Manifest.permission.POST_NOTIFICATIONS
import android.content.pm.PackageManager.PERMISSION_GRANTED

class MainActivity : ComponentActivity() {
    // Service
    private var service: SonaroWakeWordService? = null
    private var isBound = false
    private var isActivityStarted = false
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            val s = (binder as SonaroWakeWordService.LocalBinder).getService()
            service = s
            s.stateListener = { enabled -> updateOnOffButton(enabled) }
            updateOnOffButton(s.isDetectionEnabled)
            pendingSoundUri?.let { applyCustomSound(s, it) }
            pendingSoundUri = null
            loadSettings(s)
            Log.d("MainActivity", "Connected to SonaroWakeWordService")
        }

        override fun onServiceDisconnected(name: ComponentName) {
            service = null
            updateOnOffButton(false)
            Log.d("MainActivity", "Disconnected from SonaroWakeWordService")
        }
    }

    // Home
    private lateinit var onOffButton: ImageButton
    private lateinit var statusText: TextView

    // Tabs
    private lateinit var homeTab: View
    private lateinit var settingsTab: View
    private lateinit var permissionsTab: View
    private lateinit var tabHome: TextView
    private lateinit var tabSettings: TextView
    private lateinit var tabPermissions: TextView

    // Settings controls
    private lateinit var flashCheckBox: CheckBox
    private lateinit var turnOnScreenCheckBox: CheckBox
    private lateinit var soundCheckBox: CheckBox
    private lateinit var brightnessSeekBar: SeekBar
    private lateinit var volumeSeekBar: SeekBar
    private lateinit var brightnessValue: TextView
    private lateinit var volumeValue: TextView
    private lateinit var durationSeekBar: SeekBar
    private lateinit var durationValue: TextView
    private lateinit var soundFileName: TextView
    private lateinit var chooseSoundButton: Button
    private lateinit var clearSoundButton: Button

    // Permissions buttons
    private lateinit var btnGrantRecordAudio: Button
    private lateinit var btnGrantPostNotifications: Button
    private lateinit var btnGrantWriteSettings: Button

    // Launchers
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { updatePermissionButtons() }
    private val soundPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult // picker cancelled

        // Keep read access across restarts / reboots
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: Exception) {
            Log.w("MainActivity", "Could not persist access to $uri", e)
        }

        val s = service
        if (s != null) {
            applyCustomSound(s, uri)
        } else {
            pendingSoundUri = uri
        }
    }
    // The picker sends the activity to the background, which unbinds the service (see onStop). A picked file that arrives while unbound is held here and applied on reconnect.
    private var pendingSoundUri: Uri? = null



    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        getFields()

        setupTabs()
        setupHome()
        setupSettings()
        setupPermissions()
    }

    private fun getFields() {
        // Tabs
        homeTab = findViewById(R.id.homeTab)
        settingsTab = findViewById(R.id.settingsTab)
        permissionsTab = findViewById(R.id.permissionsTab)
        tabHome = findViewById(R.id.tabHome)
        tabSettings = findViewById(R.id.tabSettings)
        tabPermissions = findViewById(R.id.tabPermissions)

        // Home tab
        onOffButton = findViewById(R.id.onOffButton)
        statusText = findViewById(R.id.statusText)

        // Settings tab
        flashCheckBox = findViewById(R.id.flashCheckBox)
        turnOnScreenCheckBox = findViewById(R.id.wakeScreenCheckBox)
        soundCheckBox = findViewById(R.id.soundCheckBox)
        brightnessSeekBar = findViewById(R.id.brightnessSeekBar)
        volumeSeekBar = findViewById(R.id.volumeSeekBar)
        brightnessValue = findViewById(R.id.brightnessValue)
        volumeValue = findViewById(R.id.volumeValue)
        durationSeekBar = findViewById(R.id.durationSeekBar)
        durationValue = findViewById(R.id.durationValue)
        soundFileName = findViewById(R.id.soundFileName)
        chooseSoundButton = findViewById(R.id.chooseSoundButton)
        clearSoundButton = findViewById(R.id.clearSoundButton)

        // Permissions tab
        btnGrantRecordAudio = findViewById(R.id.btnGrantRecordAudio)
        btnGrantPostNotifications = findViewById(R.id.btnGrantPostNotifications)
        btnGrantWriteSettings = findViewById(R.id.btnGrantWriteSettings)
    }

    // Tabs
    private fun setupTabs() {
        tabHome.setOnClickListener { showTab(Tab.TAB_HOME) }
        tabSettings.setOnClickListener { showTab(Tab.TAB_SETTINGS) }
        tabPermissions.setOnClickListener { showTab(Tab.TAB_PERMISSIONS) }
        showTab(Tab.TAB_HOME)
    }

    private fun showTab(tab: Tab) {
        homeTab.visibility = View.GONE
        settingsTab.visibility = View.GONE
        permissionsTab.visibility = View.GONE
        tabHome.setTypeface(null, Typeface.NORMAL)
        tabSettings.setTypeface(null, Typeface.NORMAL)
        tabPermissions.setTypeface(null, Typeface.NORMAL)

        when (tab) {
            Tab.TAB_HOME -> {
                homeTab.visibility = View.VISIBLE
                tabHome.setTypeface(null, Typeface.BOLD)
            }
            Tab.TAB_SETTINGS -> {
                settingsTab.visibility = View.VISIBLE
                tabSettings.setTypeface(null, Typeface.BOLD)
            }
            Tab.TAB_PERMISSIONS -> {
                permissionsTab.visibility = View.VISIBLE
                tabPermissions.setTypeface(null, Typeface.BOLD)
            }
        }
    }

    private enum class Tab {
        TAB_HOME, TAB_SETTINGS, TAB_PERMISSIONS;
    }

    // Home
    private fun setupHome() {
        updateOnOffButton(false) // off until we know the service state

        onOffButton.setOnClickListener {
            val s = service
            if (s == null) {
                Toast.makeText(this, "Service not connected yet", Toast.LENGTH_SHORT).show()
            } else {
                s.setDetectionEnabled(!s.isDetectionEnabled) // listener updates the button
            }
        }
    }

    // Settings
    private fun setupSettings() {
        flashCheckBox.setOnCheckedChangeListener { _, checked -> service?.flashFlashlight = checked }
        turnOnScreenCheckBox.setOnCheckedChangeListener { _, checked -> service?.unlockScreen = checked }
        soundCheckBox.setOnCheckedChangeListener { _, checked -> service?.playSound = checked }

        chooseSoundButton.setOnClickListener { soundPickerLauncher.launch(arrayOf("audio/*")) }
        clearSoundButton.setOnClickListener { service?.let { clearCustomSound(it) } }

        brightnessSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                brightnessValue.text = "$progress%"
                if (fromUser) service?.brightnessPercent = progress
            }
            override fun onStartTrackingTouch(bar: SeekBar) {}
            override fun onStopTrackingTouch(bar: SeekBar) {}
        })

        volumeSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                volumeValue.text = "$progress%"
                if (fromUser) service?.volumePercent = progress
            }
            override fun onStartTrackingTouch(bar: SeekBar) {}
            override fun onStopTrackingTouch(bar: SeekBar) {}
        })

        /** Seekbar progress 0..29 maps to 1..30 seconds. */
        durationSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                val seconds = progress + 1
                durationValue.text = seconds.toString()
                if (fromUser) service?.durationSeconds = seconds
            }
            override fun onStartTrackingTouch(bar: SeekBar) {}
            override fun onStopTrackingTouch(bar: SeekBar) {}
        })
    }

    private fun setupPermissions() {
        updatePermissionButtons()

        btnGrantRecordAudio.setOnClickListener {
            requestRecordAudio()
        }

        btnGrantPostNotifications.setOnClickListener {
            requestPostNotifications()
        }

        btnGrantWriteSettings.setOnClickListener {
            requestWriteSettings()
        }
    }

    // Shows the service's stored settings in the UI (any write-back just stores the same value again)
    private fun loadSettings(s: SonaroWakeWordService) {
        flashCheckBox.isChecked = s.flashFlashlight
        turnOnScreenCheckBox.isChecked = s.unlockScreen
        soundCheckBox.isChecked = s.playSound
        brightnessSeekBar.progress = s.brightnessPercent
        volumeSeekBar.progress = s.volumePercent
        durationSeekBar.progress = s.durationSeconds - 1
        updateSoundUi(s)
    }

    // Custom alarm sound
    private fun applyCustomSound(s: SonaroWakeWordService, uri: Uri) {
        releaseSoundPermission(s.customSoundUri, keep = uri)
        s.customSoundUri = uri.toString()
        updateSoundUi(s)
    }

    // Removes the custom sound so the default alarm is used again
    private fun clearCustomSound(s: SonaroWakeWordService) {
        releaseSoundPermission(s.customSoundUri, keep = null)
        s.customSoundUri = null
        updateSoundUi(s)
    }

    // Gives back the persisted read permission of a previously chosen sound file (the system caps how many an app can hold)
    private fun releaseSoundPermission(oldUri: String?, keep: Uri?) {
        if (oldUri == null || oldUri == keep?.toString()) return
        try {
            contentResolver.releasePersistableUriPermission(oldUri.toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: Exception) {
            Log.w("MainActivity", "Could not release access to $oldUri", e)
        }
    }

    private fun updateSoundUi(s: SonaroWakeWordService) {
        val uri = s.customSoundUri
        soundFileName.text = if (uri == null) "Default alarm" else soundDisplayName(uri.toUri())
        clearSoundButton.isEnabled = uri != null && chooseSoundButton.isEnabled
    }

    private fun soundDisplayName(uri: Uri): String {
        val name = try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
        return name ?: uri.lastPathSegment ?: "Custom sound"
    }

    private fun updateOnOffButton(enabled: Boolean) {
        val color = if (enabled) Color.rgb(46, 160, 67) else Color.rgb(200, 50, 50)
        onOffButton.backgroundTintList = ColorStateList.valueOf(color)
        // INVISIBLE (not GONE) so the button doesn't shift when the text appears
        statusText.visibility = if (enabled) View.VISIBLE else View.INVISIBLE
    }

    private fun updatePermissionButtons() {
        setButtonState(btnGrantRecordAudio, isRecordAudioGranted())
        setButtonState(btnGrantPostNotifications, isPostNotificationsGranted())
        setButtonState(btnGrantWriteSettings, isWriteSettingsGranted())
    }

    private fun setButtonState(button: Button, granted: Boolean) {
        button.isEnabled = !granted
        button.text = if (granted) "Granted" else "Grant"
    }

    private fun isRecordAudioGranted(): Boolean = ContextCompat.checkSelfPermission(this, RECORD_AUDIO) == PERMISSION_GRANTED
    private fun isPostNotificationsGranted(): Boolean = ContextCompat.checkSelfPermission(this, POST_NOTIFICATIONS) == PERMISSION_GRANTED
    private fun isWriteSettingsGranted(): Boolean = Settings.System.canWrite(this)
    private fun areAllPermissionsGranted(): Boolean = isRecordAudioGranted() and isPostNotificationsGranted() and isWriteSettingsGranted();

    private fun requestRecordAudio() = permissionLauncher.launch(RECORD_AUDIO)
    private fun requestPostNotifications() = permissionLauncher.launch(POST_NOTIFICATIONS)
    private fun requestWriteSettings() = startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, "package:$packageName".toUri()))

    override fun onStart() {
        super.onStart()
        isActivityStarted = true

        if (areAllPermissionsGranted()) {
            startWakeWordService()
        } else {
            if (!isRecordAudioGranted()) {
                requestRecordAudio()
            }

            if (!isPostNotificationsGranted()) {
                requestPostNotifications()
            }
        }
    }

    private fun startWakeWordService() {
        if (!isActivityStarted) return
        if (isBound) return
        if (!areAllPermissionsGranted()) return

        val intent = Intent(this, SonaroWakeWordService::class.java)

        try {
            ContextCompat.startForegroundService(this, intent)

            isBound = bindService(intent, connection, BIND_AUTO_CREATE)

            if (!isBound) {
                Log.e("MainActivity", "Failed to bind to SonaroWakeWordService")
            }
        } catch (e: Exception) {
            Log.e("MainActivity", "Failed to start or bind service", e)
        }
    }

    override fun onStop() {
        isActivityStarted = false

        if (isBound) {
            service?.stateListener = null
            unbindService(connection)
            isBound = false
            service = null
            Log.d("MainActivity", "Unbound from SonaroWakeWordService")
        }

        super.onStop()
    }
}