package de.thb.sonaro

import android.content.ComponentName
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
import android.content.SharedPreferences
import android.content.pm.PackageManager.PERMISSION_GRANTED

class MainActivity : ComponentActivity() {
    // Service
    private var service: SonaroWakeWordService? = null
    private var isBound = false
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            val s = (binder as SonaroWakeWordService.LocalBinder).getService()
            service = s
            s.stateListener = { enabled -> updateOnOffButton(enabled) }
            updateOnOffButton(s.isDetectionEnabled)
            loadSettings()
            if (pendingSound != null) {
                setSound(pendingSound)
                pendingSound = null
                Log.d("MainActivity", "Set sound from pending")
            }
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
    private val soundPickerLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult // picker cancelled
        if (isBound && service != null) {
            setSound(uri)
        } else {  // The app usually gets stopped before the sound is received, as the sound picker intent takes over the UI
            pendingSound = uri
        }
    }
    private var pendingSound : Uri? = null



    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_main)

        getFields()

        setupTabs()
        setupHomeTab()
        setupSettingsTab()
        setupPermissionsTab()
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
    private fun setupHomeTab() {
        updateOnOffButton(false) // off until we know the service state

        onOffButton.setOnClickListener {
            if (service == null) {
                Toast.makeText(this, "Service not connected yet", Toast.LENGTH_SHORT).show()
            } else {
                service?.setDetectionEnabled(!service!!.isDetectionEnabled)
            }
        }
    }

    // Settings
    private fun setupSettingsTab() {
        flashCheckBox.setOnCheckedChangeListener { _, checked -> service?.flashFlashlight = checked }
        turnOnScreenCheckBox.setOnCheckedChangeListener { _, checked -> service?.unlockScreen = checked }
        soundCheckBox.setOnCheckedChangeListener { _, checked -> service?.playSound = checked }
        chooseSoundButton.setOnClickListener { soundPickerLauncher.launch(arrayOf("audio/*")) }
        clearSoundButton.setOnClickListener { setSound(null) }

        brightnessSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                brightnessValue.text = "$progress%"
                service?.brightnessPercent = progress
            }
            override fun onStartTrackingTouch(bar: SeekBar) {}
            override fun onStopTrackingTouch(bar: SeekBar) {}
        })

        volumeSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                volumeValue.text = "$progress%"
                service?.volumePercent = progress
            }
            override fun onStartTrackingTouch(bar: SeekBar) {}
            override fun onStopTrackingTouch(bar: SeekBar) {}
        })

        // Seekbar progress 0..59 maps to 1..60 seconds
        durationSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                val seconds = progress + 1
                durationValue.text = seconds.toString()
                service?.durationSeconds = seconds
            }
            override fun onStartTrackingTouch(bar: SeekBar) {}
            override fun onStopTrackingTouch(bar: SeekBar) {}
        })
    }

    private fun setupPermissionsTab() {
        updatePermissionButtons()
        btnGrantRecordAudio.setOnClickListener { requestRecordAudio() }
        btnGrantPostNotifications.setOnClickListener { requestPostNotifications() }
        btnGrantWriteSettings.setOnClickListener { requestWriteSettings() }
    }

    // Shows the service's stored settings in the UI (any write-back just stores the same value again)
    private fun loadSettings() {
        flashCheckBox.isChecked = service?.flashFlashlight ?: true
        turnOnScreenCheckBox.isChecked = service?.unlockScreen ?: true
        soundCheckBox.isChecked = service?.playSound ?: true
        brightnessSeekBar.progress = service?.brightnessPercent ?: 100
        volumeSeekBar.progress = service?.volumePercent ?: 100
        durationSeekBar.progress = (service?.durationSeconds ?: 30) - 1
        updateSoundUi()
    }

    private fun setSound(newSoundUri: Uri?) {
        getNewSoundPermission(newSoundUri)
        service?.customSoundUri = newSoundUri?.toString()
        updateSoundUi()
        Log.d("MainActivity", "Set sound: $newSoundUri")
    }

    private fun getNewSoundPermission(newSoundUri: Uri?) {
        releaseSoundPermission()
        newSoundUri?.let { contentResolver.takePersistableUriPermission(newSoundUri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    private fun releaseSoundPermission() {
        val currentSound : String? = service?.customSoundUri
        currentSound?.let { contentResolver.releasePersistableUriPermission(currentSound.toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    private fun updateSoundUi() {
        val currentSound : String? = service?.customSoundUri
        soundFileName.text = if (currentSound == null) "Default alarm" else soundDisplayName(currentSound.toUri())
        clearSoundButton.isEnabled = currentSound != null && chooseSoundButton.isEnabled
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
        statusText.text = if (enabled) "Listening." else "Off."
    }

    private fun updatePermissionButtons() {
        updatePermissionsButton(btnGrantRecordAudio, isRecordAudioGranted())
        updatePermissionsButton(btnGrantPostNotifications, isPostNotificationsGranted())
        updatePermissionsButton(btnGrantWriteSettings, isWriteSettingsGranted())
    }

    private fun updatePermissionsButton(button: Button, granted: Boolean) {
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

        if (areAllPermissionsGranted()) {
            startWakeWordService()
        } else {
            if (!isRecordAudioGranted()) requestRecordAudio()
            if (!isPostNotificationsGranted()) requestPostNotifications()
        }
    }

    private fun startWakeWordService() {
        if (isBound) return
        if (!areAllPermissionsGranted()) return

        try {
            val intent = Intent(this, SonaroWakeWordService::class.java)
            ContextCompat.startForegroundService(this, intent)
            isBound = bindService(intent, connection, BIND_AUTO_CREATE)
            if (!isBound) Log.e("MainActivity", "Failed to bind to SonaroWakeWordService")
        } catch (e: Exception) {
            Log.e("MainActivity", "Failed to start or bind service", e)
        }
    }

    private fun disconnectWakeWordService() {
        if (!isBound) return
        service?.stateListener = null
        unbindService(connection)
        isBound = false
        service = null
        Log.d("MainActivity", "Unbound from SonaroWakeWordService")
    }

    override fun onStop() {
        disconnectWakeWordService()
        super.onStop()
    }
}