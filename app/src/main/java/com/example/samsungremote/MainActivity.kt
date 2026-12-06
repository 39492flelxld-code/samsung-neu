package com.example.samsungremote

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.samsungremote.databinding.ActivityMainBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Fernbedienungs-App für Samsung TVs (Legacy HTTP-API auf Port 55000).
 *
 * Features:
 *  - SSDP/UDP-Auto-Scan (MulticastLock) mit Geräte-Spinner + SharedPreferences
 *  - Physische Lautstärketasten werden abgefangen und als KEY_VOLUP /
 *    KEY_VOLDOWN an den TV gesendet (Systemlautstärke bleibt unverändert)
 *  - Texteingabe: zeichenweise Key-Events mit 150 ms Delay + KEY_ENTER
 *  - Exaktes AA59-00741A Tastenlayout (alle Buttons per XML onClick)
 *
 * Netzwerk/Koroutinen laufen auf Dispatchers.IO, UI-Updates auf Main.
 */
class MainActivity : AppCompatActivity() {

    companion object {
        private const val PREFS_NAME = "samsung_remote_prefs"
        private const val PREF_LAST_TV_IP = "last_tv_ip"
        private const val PREF_LAST_TV_NAME = "last_tv_name"
    }

    private lateinit var binding: ActivityMainBinding
    private lateinit var client: SamsungTvClient
    private val scanner by lazy { SsdpScanner(applicationContext) }

    private var devices: MutableList<TvDevice> = mutableListOf()
    private lateinit var deviceAdapter: ArrayAdapter<TvDevice>
    private var scanJob: Job? = null
    private var textJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val lastIp = prefs.getString(PREF_LAST_TV_IP, null)
        val lastName = prefs.getString(PREF_LAST_TV_NAME, null)

        client = SamsungTvClient(lastIp)

        // ── Spinner vorbereiten ─────────────────────────────────────
        deviceAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, devices)
        deviceAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        binding.spinnerDevices.adapter = deviceAdapter
        binding.spinnerDevices.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val device = devices[position]
                client.setDeviceIp(device.ip)
                saveLastDevice(device.name, device.ip)
                setStatus(getString(R.string.status_connected_to, device.name, device.ip))
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        // Letzte Auswahl wiederherstellen (als Platzereintrag anzeigen).
        if (!lastIp.isNullOrBlank()) {
            val restored = TvDevice(lastName ?: "Samsung TV", lastIp)
            addOrUpdateDevice(restored, select = true)
            setStatus(getString(R.string.status_last_device, lastIp))
        } else {
            setStatus(getString(R.string.status_no_device))
        }

        // ── Scan-Button ─────────────────────────────────────────────
        binding.btnScan.setOnClickListener { startScan() }

        // ── Text senden (Absenden-Button ist im Layout links positioniert) ─
        binding.btnSendText.setOnClickListener { sendTypedText() }

        // Beim Start automatisch einmal scannen.
        if (savedInstanceState == null && lastIp.isNullOrBlank()) {
            startScan()
        }
    }

    // ══════════════════════════════════════════════════════════════════
    //  Auto-Scan (SSDP UDP-Broadcast, MulticastLock im Scanner)
    // ══════════════════════════════════════════════════════════════════
    private fun startScan() {
        if (scanJob?.isActive == true) return
        setStatus(getString(R.string.status_scanning))
        binding.btnScan.isEnabled = false

        scanJob = lifecycleScope.launch {
            // Scanner interner Blockteil läuft auf Dispatchers.IO.
            val results = withContext(Dispatchers.IO) { scanner.scan() }

            // UI-Update zurück auf Main (lifecycleScope ist bereits Main).
            binding.btnScan.isEnabled = true
            if (results.isEmpty()) {
                setStatus(getString(R.string.status_scan_empty))
                Toast.makeText(this@MainActivity, R.string.toast_no_tv_found, Toast.LENGTH_SHORT).show()
            } else {
                for (d in results) addOrUpdateDevice(d, select = true)
                setStatus(resources.getQuantityString(
                    R.plurals.devices_found, results.size, results.size))
            }
        }
    }

    private fun addOrUpdateDevice(device: TvDevice, select: Boolean) {
        val existingIndex = devices.indexOfFirst { it.ip == device.ip }
        if (existingIndex >= 0) {
            if (select) binding.spinnerDevices.setSelection(existingIndex)
            return
        }
        devices.add(device)
        deviceAdapter.notifyDataSetChanged()
        if (select) binding.spinnerDevices.setSelection(devices.size - 1)
    }

    private fun saveLastDevice(name: String, ip: String) {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
            .putString(PREF_LAST_TV_IP, ip)
            .putString(PREF_LAST_TV_NAME, name)
            .apply()
    }

    // ══════════════════════════════════════════════════════════════════
    //  Key-Versand (Button-Clicks aus dem XML-Layout)
    // ══════════════════════════════════════════════════════════════════

    /**
     * Wird von allen Fernbedienungs-Buttons im XML über
     * android:onClick="onKeyClick" aufgerufen. Der Key-Code steht in
     * android:tag des jeweiligen Buttons.
     */
    @SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
    fun onKeyClick(view: View) {
        val keyCode = view.tag as? String ?: return
        sendKeyToTv(keyCode)
    }

    private fun sendKeyToTv(keyCode: String) {
        lifecycleScope.launch {
            val ok = client.sendKey(keyCode) // inside: withContext(Dispatchers.IO)
            if (!ok) {
                // UI-Meldung auf Main
                setStatus(getString(R.string.status_send_failed, keyCode))
            }
        }
    }

    // ══════════════════════════════════════════════════════════════════
    //  Physische Lautstärketasten abfangen → an TV senden
    //  (Systemlautstärke des Handys wird NICHT geändert)
    // ══════════════════════════════════════════════════════════════════
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> {
                sendKeyToTv(SamsungKeys.KEY_VOLUP)
                return true // Event konsumieren: Handy-Lautstärke bleibt gleich
            }
            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                sendKeyToTv(SamsungKeys.KEY_VOLDOWN)
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    // Repeat-Ereignisse (Gedrückt-Halten) ebenfalls abfangen.
    override fun onKeyLongPress(keyCode: Int, event: KeyEvent?): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN -> true
            else -> super.onKeyLongPress(keyCode, event)
        }
    }

    // ══════════════════════════════════════════════════════════════════
    //  Text → sequenzielle Key-Events (150 ms Delay) + KEY_ENTER
    // ══════════════════════════════════════════════════════════════════
    private fun sendTypedText() {
        val text = binding.editTextText.text?.toString().orEmpty()
        if (text.isBlank()) {
            Toast.makeText(this, R.string.toast_enter_text, Toast.LENGTH_SHORT).show()
            return
        }
        if (textJob?.isActive == true) return

        binding.btnSendText.isEnabled = false
        setStatus(getString(R.string.status_sending_text, text))

        textJob = lifecycleScope.launch {
            // sendText wechselt intern auf Dispatchers.IO und respektiert
            // dort das 150-ms-Delay zwischen den einzelnen Key-Events.
            val count = client.sendText(text, TEXT_DELAY_MS)
            binding.btnSendText.isEnabled = true
            setStatus(getString(R.string.status_text_sent, count))
            binding.editTextText.setText("")
        }
    }

    private fun setStatus(message: String) {
        binding.textStatus.text = message
    }

    override fun onDestroy() {
        scanJob?.cancel()
        textJob?.cancel()
        super.onDestroy()
    }
}

private const val TEXT_DELAY_MS = 150L
