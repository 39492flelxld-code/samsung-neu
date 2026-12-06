package com.example.samsungremote

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

/**
 * Client für die lokale Samsung HTTP-Fernbedienungs-API (Port 55000).
 *
 *   GET http://[TV_IP]:55000/samsung/remote/control?cmd=click&key=[KEY_CODE]
 *
 * Keine Cloud, kein SmartThings, keine WebSocket/WSS-Verbindungen.
 * Alle Aufrufe laufen auf Dispatchers.IO.
 */
class SamsungTvClient(
    private var ip: String?,
    private val port: Int = DEFAULT_PORT
) {

    companion object {
        const val DEFAULT_PORT = 55000
        private const val TAG = "SamsungTvClient"
        private const val CONNECT_TIMEOUT_MS = 2000
        private const val READ_TIMEOUT_MS = 2000
    }

    fun setDeviceIp(newIp: String?) {
        ip = newIp
    }

    /**
     * Sendet einen einzelnen Key-Click an den TV.
     * @return true bei HTTP 2xx, sonst false.
     */
    suspend fun sendKey(keyCode: String): Boolean = withContext(Dispatchers.IO) {
        val target = ip
        if (target.isNullOrBlank()) {
            Log.w(TAG, "Kein TV ausgewählt – Key $keyCode verworfen.")
            return@withContext false
        }

        var conn: HttpURLConnection? = null
        try {
            val url = URL("http://$target:$port/samsung/remote/control?cmd=click&key=$keyCode")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                useCaches = false
            }
            val code = conn.responseCode
            // Response-Body vollständig lesen, damit die Verbindung sauber closes.
            conn.inputStream.use { it.readBytes() }
            val ok = code in 200..299
            if (!ok) Log.w(TAG, "Key $keyCode -> HTTP $code")
            ok
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            Log.e(TAG, "Fehler beim Senden von $keyCode an $target", e)
            false
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Sendet einen Text zeichenweise als sequenzielle Key-Events mit dem
     * angegebenen Delay (Standard: 150 ms) und anschließend KEY_ENTER.
     * Läuft komplett auf Dispatchers.IO (inkl. delay).
     */
    suspend fun sendText(text: String, delayMs: Long = TEXT_KEY_DELAY_MS): Int =
        withContext(Dispatchers.IO) {
            var sent = 0
            for (c in text) {
                val keyCode = SamsungKeys.keyCodeForChar(c) ?: continue
                if (sendKeyRaw(keyCode)) sent++
                kotlinx.coroutines.delay(delayMs)
            }
            sendKeyRaw(SamsungKeys.KEY_ENTER)
            sent
        }

    /** Interne Variante ohne erneuten Dispatcher-Wechsel (für Sequenzen). */
    private suspend fun sendKeyRaw(keyCode: String): Boolean {
        val target = ip ?: return false
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("http://$target:$port/samsung/remote/control?cmd=click&key=$keyCode")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                useCaches = false
            }
            val code = conn.responseCode
            conn.inputStream.use { it.readBytes() }
            code in 200..299
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            Log.e(TAG, "Fehler beim Senden von $keyCode an $target", e)
            false
        } finally {
            conn?.disconnect()
        }
    }
}

private const val TEXT_KEY_DELAY_MS = 150L
