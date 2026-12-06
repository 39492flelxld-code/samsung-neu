package com.example.samsungremote

/**
 * Komplette Key-Code-Tabelle der Samsung-Legacy-Fernbedienung (AA59-00741A).
 * Alle Codes werden über die lokale HTTP-API
 *   http://[TV_IP]:55000/samsung/remote/control?cmd=click&key=[KEY_CODE]
 * an den TV gesendet.
 */
object SamsungKeys {

    // ── Power / Input ────────────────────────────────────────────────
    const val KEY_POWEROFF = "KEY_POWEROFF"
    const val KEY_SOURCE   = "KEY_SOURCE"

    // ── Zahlen 0–9 ──────────────────────────────────────────────────
    const val KEY_0 = "KEY_0"
    const val KEY_1 = "KEY_1"
    const val KEY_2 = "KEY_2"
    const val KEY_3 = "KEY_3"
    const val KEY_4 = "KEY_4"
    const val KEY_5 = "KEY_5"
    const val KEY_6 = "KEY_6"
    const val KEY_7 = "KEY_7"
    const val KEY_8 = "KEY_8"
    const val KEY_9 = "KEY_9"

    // ── Kanal-Bereich ───────────────────────────────────────────────
    const val KEY_PRECH   = "KEY_PRECH"     // PreCh (letzter Kanal)
    const val KEY_MIX     = "KEY_MIX"       // TTX/Mix
    const val KEY_CH_LIST = "KEY_CH_LIST"   // ChList
    const val KEY_CHUP    = "KEY_CHUP"      // ChUp
    const val KEY_CHDOWN  = "KEY_CHDOWN"    // ChDown

    // ── Lautstärke-Bereich ──────────────────────────────────────────
    const val KEY_VOLUP   = "KEY_VOLUP"
    const val KEY_VOLDOWN = "KEY_VOLDOWN"
    const val KEY_MUTE    = "KEY_MUTE"

    // ── Menüs / Infos ───────────────────────────────────────────────
    const val KEY_GUIDE = "KEY_GUIDE"
    const val KEY_INFO  = "KEY_INFO"
    const val KEY_MENU  = "KEY_MENU"
    const val KEY_TOOLS = "KEY_TOOLS"
    const val KEY_MEDIA = "KEY_MEDIA"       // Media.P

    // ── Navigation ──────────────────────────────────────────────────
    const val KEY_UP    = "KEY_UP"
    const val KEY_DOWN  = "KEY_DOWN"
    const val KEY_LEFT  = "KEY_LEFT"
    const val KEY_RIGHT = "KEY_RIGHT"
    const val KEY_ENTER = "KEY_ENTER"       // Enter / OK
    const val KEY_RETURN = "KEY_RETURN"
    const val KEY_EXIT   = "KEY_EXIT"

    // ── Farbtasten A/B/C/D (Rot/Grün/Gelb/Blau) ─────────────────────
    const val KEY_RED    = "KEY_RED"        // A
    const val KEY_GREEN  = "KEY_GREEN"      // B
    const val KEY_YELLOW = "KEY_YELLOW"     // C
    const val KEY_BLUE   = "KEY_BLUE"       // D

    // ── Spezialtasten ───────────────────────────────────────────────
    const val KEY_EMANUAL = "KEY_EMANUAL"   // E-Manual
    const val KEY_PSIZE   = "KEY_PSIZE"     // P.Size
    const val KEY_AD      = "KEY_AD"        // AD/Subt

    // ── Mediensteuerung ─────────────────────────────────────────────
    const val KEY_PLAY     = "KEY_PLAY"
    const val KEY_PAUSE    = "KEY_PAUSE"
    const val KEY_STOP     = "KEY_STOP"
    const val KEY_REWIND   = "KEY_REWIND"
    const val KEY_FF       = "KEY_FF"
    const val KEY_SKIPBACK = "KEY_SKIPBACK"
    const val KEY_SKIPFWD  = "KEY_SKIPFWD"

    // ── Buchstaben A–Z (Texteingabe, simuliert Tippen auf der FB) ───
    const val KEY_A = "KEY_A"
    const val KEY_B = "KEY_B"
    const val KEY_C = "KEY_C"
    const val KEY_D = "KEY_D"
    const val KEY_E = "KEY_E"
    const val KEY_F = "KEY_F"
    const val KEY_G = "KEY_G"
    const val KEY_H = "KEY_H"
    const val KEY_I = "KEY_I"
    const val KEY_J = "KEY_J"
    const val KEY_K = "KEY_K"
    const val KEY_L = "KEY_L"
    const val KEY_M = "KEY_M"
    const val KEY_N = "KEY_N"
    const val KEY_O = "KEY_O"
    const val KEY_P = "KEY_P"
    const val KEY_Q = "KEY_Q"
    const val KEY_R = "KEY_R"
    const val KEY_S = "KEY_S"
    const val KEY_T = "KEY_T"
    const val KEY_U = "KEY_U"
    const val KEY_V = "KEY_V"
    const val KEY_W = "KEY_W"
    const val KEY_X = "KEY_X"
    const val KEY_Y = "KEY_Y"
    const val KEY_Z = "KEY_Z"

    const val KEY_SPACE = "KEY_SPACE"

    /**
     * Wandelt ein einzelnes Zeichen in den passenden Legacy-Key-Code um.
     * Unbekannte Zeichen werden ignoriert (Rückgabe null).
     */
    fun keyCodeForChar(c: Char): String? {
        val u = c.uppercaseChar()
        return when {
            u in 'A'..'Z' -> "KEY_$u"
            u in '0'..'9' -> "KEY_$u"
            u == ' '      -> KEY_SPACE
            else          -> null
        }
    }
}
