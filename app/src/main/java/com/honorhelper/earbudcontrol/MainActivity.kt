package com.honorhelper.earbudcontrol

import android.Manifest
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.SeekBar
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.honorhelper.earbudcontrol.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: PrefsManager

    private val logListener: () -> Unit = {
        runOnUiThread {
            binding.tvDebugLog.text = DebugLog.getText()
        }
    }

    private val requiredPermissions: Array<String>
        get() {
            val list = mutableListOf(
                Manifest.permission.READ_PHONE_STATE,
                Manifest.permission.READ_CALL_LOG,
                Manifest.permission.READ_CONTACTS,
                Manifest.permission.ANSWER_PHONE_CALLS
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                list.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            return list.toTypedArray()
        }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        updateStatusViews()
        BackgroundMonitorService.start(this)
    }

    private val roleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        updateStatusViews()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = PrefsManager(this)
        setupControls()
        updateStatusViews()
        BackgroundMonitorService.start(this)
    }

    override fun onResume() {
        super.onResume()
        DebugLog.addListener(logListener)
        binding.tvDebugLog.text = DebugLog.getText()
        updateStatusViews()
        BackgroundMonitorService.syncAdbListener(this)
    }

    override fun onPause() {
        DebugLog.removeListener(logListener)
        super.onPause()
    }

    private fun setupControls() {
        binding.btnGrantPermissions.setOnClickListener {
            permissionLauncher.launch(requiredPermissions)
        }

        binding.btnOpenAccessibility.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        binding.btnRebindAdbListener.setOnClickListener {
            updateStatusViews()
            BackgroundMonitorService.syncAdbListener(this)
            Toast.makeText(this, "Synced ADB volume listener", Toast.LENGTH_SHORT).show()
        }

        binding.btnRequestCallScreening.setOnClickListener {
            requestCallScreeningRole()
        }

        binding.btnBatterySettings.setOnClickListener {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
            }
            startActivity(intent)
        }

        binding.switchVolumeSkip.isChecked = prefs.volumeSkipEnabled
        binding.switchVolumeSkip.setOnCheckedChangeListener { _, isChecked ->
            prefs.volumeSkipEnabled = isChecked
            BackgroundMonitorService.syncAdbListener(this)
        }

        binding.switchOnlyWhenPlaying.isChecked = prefs.onlySkipWhenPlaying
        binding.switchOnlyWhenPlaying.setOnCheckedChangeListener { _, isChecked ->
            prefs.onlySkipWhenPlaying = isChecked
        }

        val currentHold = prefs.holdDurationMs.toInt()
        binding.seekHoldDuration.progress = (currentHold - 300).coerceIn(0, 700)
        binding.tvHoldDurationLabel.text = "Screen-ON hold duration: $currentHold ms"
        binding.seekHoldDuration.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val ms = 300 + progress
                binding.tvHoldDurationLabel.text = "Screen-ON hold duration: $ms ms"
                prefs.holdDurationMs = ms.toLong()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        binding.switchAnnounceCaller.isChecked = prefs.announceCallerEnabled
        binding.switchAnnounceCaller.setOnCheckedChangeListener { _, isChecked ->
            prefs.announceCallerEnabled = isChecked
        }

        binding.switchAnnounceOnlyEarbuds.isChecked = prefs.announceOnlyWithEarbuds
        binding.switchAnnounceOnlyEarbuds.setOnCheckedChangeListener { _, isChecked ->
            prefs.announceOnlyWithEarbuds = isChecked
        }

        binding.switchVolUpAnswer.isChecked = prefs.volUpAnswerEnabled
        binding.switchVolUpAnswer.setOnCheckedChangeListener { _, isChecked ->
            prefs.volUpAnswerEnabled = isChecked
        }

        binding.switchPowerReject.isChecked = prefs.powerRejectEnabled
        binding.switchPowerReject.setOnCheckedChangeListener { _, isChecked ->
            prefs.powerRejectEnabled = isChecked
        }

        binding.btnTestAnnouncement.setOnClickListener {
            BackgroundMonitorService.testAnnouncement(this)
            Toast.makeText(this, "Testing caller announcement...", Toast.LENGTH_SHORT).show()
        }

        binding.btnClearLog.setOnClickListener {
            DebugLog.clear()
        }
    }

    private fun requestCallScreeningRole() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
                if (!roleManager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)) {
                    roleLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
                } else {
                    Toast.makeText(this, "Caller ID Role is already enabled!", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun updateStatusViews() {
        val adbGranted = ContextCompat.checkSelfPermission(
            this,
            VolumeLongPressManager.PERMISSION_SET_VOLUME_LONG_PRESS
        ) == PackageManager.PERMISSION_GRANTED

        binding.tvAdbPermissionStatus.text = if (adbGranted) {
            "ADB Screen-Off Volume Permission: GRANTED"
        } else {
            "ADB Screen-Off Volume Permission: NOT GRANTED (run command below)"
        }
        binding.tvAdbPermissionStatus.setTextColor(
            ContextCompat.getColor(this, if (adbGranted) R.color.status_ok else R.color.status_warn)
        )
        binding.tvAdbCommandHint.visibility = if (adbGranted) View.GONE else View.VISIBLE

        val accEnabled = isAccessibilityServiceEnabled()
        binding.tvAccessibilityStatus.text = if (accEnabled) {
            "Accessibility Service: Enabled"
        } else {
            "Accessibility Service: Disabled"
        }
        binding.tvAccessibilityStatus.setTextColor(
            ContextCompat.getColor(this, if (accEnabled) R.color.status_ok else R.color.status_warn)
        )

        val permsOk = allPermissionsGranted()
        binding.tvPermissionsStatus.text = if (permsOk) {
            "Phone & Contacts Permissions: Granted"
        } else {
            "Phone & Contacts Permissions: Missing"
        }
        binding.tvPermissionsStatus.setTextColor(
            ContextCompat.getColor(this, if (permsOk) R.color.status_ok else R.color.status_warn)
        )

        val screeningHeld = isCallScreeningRoleHeld()
        binding.tvCallScreeningStatus.text = if (screeningHeld) {
            "Caller ID Screening Role: Enabled"
        } else {
            "Caller ID Screening Role: Not set"
        }
        binding.tvCallScreeningStatus.setTextColor(
            ContextCompat.getColor(this, if (screeningHeld) R.color.status_ok else R.color.status_warn)
        )

        val earbudsConnected = EarbudConnectionMonitor.isEarbudConnected(this)
        val deviceName = EarbudConnectionMonitor.getConnectedDeviceName(this)
        binding.tvEarbudStatus.text = if (earbudsConnected) {
            "Earbuds: Connected${if (deviceName != null) " ($deviceName)" else ""}"
        } else {
            "Earbuds: Not connected"
        }
        binding.tvEarbudStatus.setTextColor(
            ContextCompat.getColor(this, if (earbudsConnected) R.color.status_ok else R.color.text_secondary)
        )
    }

    private fun isCallScreeningRoleHeld(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val roleManager = getSystemService(RoleManager::class.java) ?: return false
        return roleManager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
    }

    private fun allPermissionsGranted(): Boolean {
        return requiredPermissions.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val expected = ComponentName(this, PocketControlAccessibilityService::class.java).flattenToString()
        val enabledServices = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.split(':').any { it.equals(expected, ignoreCase = true) }
    }
}
