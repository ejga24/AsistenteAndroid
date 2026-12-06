package com.eliel.asistente

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class ModesActivity : AppCompatActivity() {
    private lateinit var currentModeText: TextView
    private var observer: AutoCloseable? = null

    private val bluetoothPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) selectBluetoothDevice()
        else {
            refresh()
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.nexo_mode_car_permission_title)
                .setMessage(R.string.nexo_mode_car_permission_body)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.nexo_mode_settings) { _, _ ->
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", packageName, null)))
                }.show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_modes)
        currentModeText = findViewById(R.id.currentModeText)

        findViewById<Button>(R.id.modeNormalButton).setOnClickListener { setMode(NexoMode.NORMAL) }
        findViewById<Button>(R.id.modeCarButton).setOnClickListener { setMode(NexoMode.CAR) }
        findViewById<Button>(R.id.modeHomeButton).setOnClickListener { setMode(NexoMode.HOME) }
        findViewById<Button>(R.id.modeWorkButton).setOnClickListener { setMode(NexoMode.WORK) }
        findViewById<Button>(R.id.modeKioskButton).setOnClickListener {
            MaterialAlertDialogBuilder(this).setTitle(R.string.nexo_mode_kiosk)
                .setMessage(R.string.nexo_mode_kiosk_confirm)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.nexo_mode_enter) { _, _ -> setMode(NexoMode.KIOSK) }.show()
        }
        findViewById<Button>(R.id.carBluetoothSetup).setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !NexoCarBluetooth.hasPermission(this)) {
                bluetoothPermission.launch(Manifest.permission.BLUETOOTH_CONNECT)
            } else selectBluetoothDevice()
        }
        findViewById<Button>(R.id.carBluetoothClear).setOnClickListener {
            NexoCarBluetooth.clear(this)
            refresh()
        }
        findViewById<Button>(R.id.exitKiosk).setOnClickListener { exitKiosk() }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (NexoModeManager.current(this@ModesActivity) == NexoMode.KIOSK) exitKiosk()
                else finish()
            }
        })
    }

    override fun onStart() {
        super.onStart()
        NexoCarBluetooth.reconcileBoot(this)
        observer = NexoModeManager.observe(this) { refresh() }
        refresh()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onStop() {
        observer?.close()
        observer = null
        super.onStop()
    }

    private fun setMode(mode: NexoMode) {
        NexoModeManager.set(this, mode)
        refresh()
    }

    private fun exitKiosk() {
        NexoModeManager.exitKiosk(this)
        refresh()
    }

    private fun refresh() {
        val mode = NexoModeManager.current(this)
        val kiosk = mode == NexoMode.KIOSK
        currentModeText.text = getString(R.string.nexo_mode_current, mode.displayName)
        val profiles = findViewById<View>(R.id.modeProfiles)
        val presentation = findViewById<View>(R.id.kioskPresentation)
        val focusKiosk = kiosk && presentation.visibility != View.VISIBLE
        val focusProfiles = !kiosk && profiles.visibility != View.VISIBLE
        profiles.visibility = if (kiosk) View.GONE else View.VISIBLE
        presentation.visibility = if (kiosk) View.VISIBLE else View.GONE
        NexoModeManager.applyWindowProfile(this, mode)
        if (kiosk) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (focusKiosk) findViewById<View>(R.id.exitKiosk).requestFocus()
            return
        }
        if (focusProfiles) findViewById<View>(R.id.modeKioskButton).requestFocus()

        val activeProfileHint = when (mode) {
            NexoMode.NORMAL -> R.string.nexo_mode_hint_normal
            NexoMode.CAR -> R.string.nexo_mode_hint_car
            NexoMode.HOME -> R.string.nexo_mode_hint_home
            NexoMode.WORK -> R.string.nexo_mode_hint_work
            NexoMode.KIOSK -> error("Kiosk uses its own view")
        }
        findViewById<TextView>(R.id.activeProfileHint).setText(activeProfileHint)
        val selected = NexoCarBluetooth.selected(this)
        findViewById<TextView>(R.id.carBluetoothStatus).text = when {
            selected == null -> getString(R.string.nexo_mode_car_unconfigured)
            !NexoCarBluetooth.hasPermission(this) -> getString(R.string.nexo_mode_car_permission_body)
            else -> getString(R.string.nexo_mode_car_selected, selected.label)
        }
        findViewById<View>(R.id.carBluetoothClear).visibility = if (selected == null) View.GONE else View.VISIBLE

        val shortcuts = findViewById<View>(R.id.profileShortcuts)
        val primary = findViewById<Button>(R.id.profilePrimary)
        val secondary = findViewById<Button>(R.id.profileSecondary)
        shortcuts.visibility = if (mode == NexoMode.NORMAL) View.GONE else View.VISIBLE
        when (mode) {
            NexoMode.CAR -> {
                shortcut(primary, R.string.nexo_mode_open_waze) { openApp("com.waze", "navigation") }
                shortcut(secondary, R.string.nexo_mode_open_uber) { openApp("com.ubercab", "apps") }
            }
            NexoMode.HOME -> {
                shortcut(primary, R.string.nexo_mode_open_spotify) { openApp("com.spotify.music", "media") }
                shortcut(secondary, R.string.nexo_mode_open_youtube) { openApp("com.google.android.youtube", "media") }
            }
            NexoMode.WORK -> {
                shortcut(primary, R.string.nexo_mode_open_activity) { startActivity(Intent(this, ActionHistoryActivity::class.java)) }
                shortcut(secondary, R.string.nexo_mode_open_diagnostics) { startActivity(Intent(this, SystemDiagnosticsActivity::class.java)) }
            }
            else -> Unit
        }
    }

    private fun shortcut(button: Button, label: Int, action: () -> Unit) {
        button.setText(label)
        button.setOnClickListener { action() }
    }

    private fun selectBluetoothDevice() {
        val paired = NexoCarBluetooth.pairedDevices(this)
        val previous = NexoCarBluetooth.selected(this)
        if (paired.isEmpty()) {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.nexo_mode_car_no_devices)
                .setMessage(R.string.nexo_mode_car_pair_first)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.nexo_mode_open_bluetooth) { _, _ ->
                    try {
                        startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                    } catch (_: ActivityNotFoundException) {
                        Toast.makeText(this, R.string.nexo_mode_car_no_devices, Toast.LENGTH_SHORT).show()
                    }
                }.show()
            return
        }

        var selectedIndex = paired.indexOfFirst { it.address == previous?.address }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.nexo_mode_car_select)
            .setSingleChoiceItems(paired.map { it.label }.toTypedArray(), selectedIndex) { _, which ->
                selectedIndex = which
            }
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.nexo_mode_save) { _, _ ->
                paired.getOrNull(selectedIndex)?.let {
                    NexoCarBluetooth.select(this, it)
                    Toast.makeText(this, R.string.nexo_mode_car_reconnect, Toast.LENGTH_LONG).show()
                    refresh()
                }
            }.show()
    }

    private fun openApp(packageName: String, skill: String) {
        if (!NexoSkillPolicy.isEnabled(this, skill)) {
            Toast.makeText(this, R.string.nexo_mode_skill_disabled, Toast.LENGTH_SHORT).show()
            return
        }
        val intent = packageManager.getLaunchIntentForPackage(packageName)
        if (intent != null) {
            try {
                startActivity(intent)
                return
            } catch (_: ActivityNotFoundException) {
                // The package may have been disabled or removed while the mode center was open.
            }
        }
        Toast.makeText(this, R.string.nexo_mode_app_unavailable, Toast.LENGTH_SHORT).show()
    }
}
