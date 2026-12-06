package com.example.samsungremote

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.nio.charset.StandardCharsets

/**
 * Gefundenes TV-Gerät.
 */
data class TvDevice(
    val name: String,
    val ip: String,
    val location: String? = null
) {
    override fun toString(): String = "$name ($ip)"
}

/**
 * UDP-Broadcast-Scanner über SSDP (M-SEARCH an 239.255.255.250:1900).
 *
 * WICHTIG: Vor dem Scan wird zwingend ein WifiManager.MulticastLock
 * aktiviert, damit Broadcast-/Multicast-Pakete auf neueren Android-Versionen
 * überhaupt empfangen werden.
 *
 * Alle Netzwerkoperationen laufen auf Dispatchers.IO; das Ergebnis wird
 * anschließend im Main-Kontext zurückgegeben.
 */
class SsdpScanner(private val context: Context) {

    companion object {
        private const val SSDP_MULTICAST_ADDR = "239.255.255.250"
        private const val SSDP_PORT = 1900
        private const val DISCOVER_TIMEOUT_MS = 4000
        private const val BUFFER_SIZE = 4096

        // Mehrere ST-Header, damit möglichst alle Samsung-Generationen
        // (Legacy ab 2008 bis neuere Tizen-Geräte) antworten.
        private val SEARCH_TARGETS = listOf(
            "urn:schemas-upnp-org:device:TVDevice:1",
            "urn:samsung.com:device:RemoteControlReceiver:1",
            "ssdp:all"
        )
    }

    /**
     * Führt einen kompletten SSDP-Scan durch und liefert die Liste der
     * gefundenen Geräte. Blockierend – daher zwingend innerhalb von
     * withContext(Dispatchers.IO) aufrufen (siehe MainActivity).
     */
    suspend fun scan(): List<TvDevice> = withContext(Dispatchers.IO) {
        val wifiManager =
            context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

        // MulticastLock VOR dem Scan aktivieren.
        val multicastLock: WifiManager.MulticastLock? = wifiManager?.createMulticastLock("samsung_remote_scan")
        multicastLock?.setReferenceCounted(false)
        try {
            multicastLock?.acquire()
        } catch (@Suppress("SwallowedException") e: Exception) {
            // Auf manchen Geräten schlägt acquire() fehl – Scan trotzdem versuchen.
        }

        val found = LinkedHashMap<String, TvDevice>() // key = IP, verhindert Duplikate

        try {
            DatagramSocket().use { socket ->
                socket.broadcast = true
                socket.soTimeout = 1500

                val group = InetAddress.getByName(SSDP_MULTICAST_ADDR)

                // M-SEARCH für jeden Search-Target absetzen.
                for (st in SEARCH_TARGETS) {
                    val request = buildMSearch(st).toByteArray(StandardCharsets.UTF_8)
                    val packet = DatagramPacket(request, request.size, group, SSDP_PORT)
                    repeat(2) { socket.send(packet) } // doppelt senden erhöht Trefferquote
                }

                // Antworten einsammeln, bis Timeout erreicht ist.
                val deadline = System.currentTimeMillis() + DISCOVER_TIMEOUT_MS
                val buffer = ByteArray(BUFFER_SIZE)
                while (System.currentTimeMillis() < deadline) {
                    val response = DatagramPacket(buffer, buffer.size)
                    try {
                        socket.receive(response)
                    } catch (@Suppress("SwallowedException") e: SocketTimeoutException) {
                        continue // weiter lauschen bis Deadline
                    }

                    val text = String(response.data, 0, response.length, StandardCharsets.UTF_8)
                    if (!text.startsWith("HTTP/1.1 200")) continue

                    val headers = parseHeaders(text)
                    val server = headers["server"].orEmpty()
                    val stt = headers["st"].orEmpty()
                    val isSamsung = server.contains("samsung", true) ||
                            stt.contains("samsung", true) ||
                            stt.contains("TVDevice", true)
                    if (!isSamsung) continue

                    val senderIp = response.address.hostAddress ?: continue
                    val location = headers["location"]
                    var name = extractFriendlyName(location) ?: server.ifBlank { "Samsung TV" }
                    if (name.isBlank()) name = "Samsung TV"

                    found.putIfAbsent(senderIp, TvDevice(name = name, ip = senderIp, location = location))
                }
            }
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // Netzwerkfehler nicht crashen lassen – bisher Gefundene zurückgeben.
        } finally {
            // MulticastLock immer wieder freigeben.
            try {
                if (multicastLock?.isHeld == true) multicastLock.release()
            } catch (@Suppress("SwallowedException") e: Exception) { /* noop */ }
        }

        found.values.toList()
    }

    private fun buildMSearch(searchTarget: String): String =
        "M-SEARCH * HTTP/1.1\r\n" +
                "HOST: $SSDP_MULTICAST_ADDR:$SSDP_PORT\r\n" +
                "MAN: \"ssdp:discover\"\r\n" +
                "MX: 3\r\n" +
                "ST: $searchTarget\r\n" +
                "\r\n"

    private fun parseHeaders(text: String): Map<String, String> {
        val map = HashMap<String, String>()
        val lines = text.split("\r\n", "\n")
        for (line in lines.drop(1)) {
            val idx = line.indexOf(':')
            if (idx > 0) {
                // SSDP-Header sind case-insensitive -> keys normalisieren.
                map[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
            }
        }
        return map
    }

    /**
     * Holt den <friendlyName> aus der Device-Description-XML (best effort).
     * Scheitert der HTTP-Fetch, gibt die Methode null zurück und der
     * Scanner fällt auf den Server-Header zurück. Läuft auf IO.
     */
    private fun extractFriendlyName(location: String?): String? {
        if (location.isNullOrBlank()) return null
        return try {
            val conn = java.net.URL(location).openConnection() as java.net.HttpURLConnection
            conn.connectTimeout = 1500
            conn.readTimeout = 1500
            val xml = conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            conn.disconnect()
            parseFriendlyName(xml)
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            null
        }
    }

    private fun parseFriendlyName(xml: String): String? {
        return try {
            val factory = XmlPullParserFactory.newInstance()
            val parser = factory.newPullParser()
            parser.setInput(ByteArrayInputStream(xml.toByteArray(StandardCharsets.UTF_8)), null)
            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                if (eventType == XmlPullParser.START_TAG && parser.name == "friendlyName") {
                    return parser.nextText()
                }
                eventType = parser.next()
            }
            null
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            null
        }
    }
}
