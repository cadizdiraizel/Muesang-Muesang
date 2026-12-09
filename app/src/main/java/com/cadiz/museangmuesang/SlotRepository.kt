package com.cadiz.museangmuesang

import android.app.ActivityManager
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Penyimpanan konfigurasi slot — lokal saja, SharedPreferences, tanpa server
 * dan tanpa pelacakan (PRD §2). Password TIDAK PERNAH disimpan di sini:
 * sesi login hidup di direktori data WebView masing-masing slot.
 */
class SlotRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        const val PREFS_NAME = "museang_muesang_slots"
        private const val KEY_SLOTS = "slots_json"
        const val MAX_SLOTS = 10

        /** 10 warna kartu bawaan. */
        val PALETTE = intArrayOf(
            0xFF1B2A4A.toInt(), // navy
            0xFF0891B2.toInt(), // cyan
            0xFFB45309.toInt(), // emas
            0xFF15803D.toInt(), // hijau
            0xFFB91C1C.toInt(), // merah
            0xFF6D28D9.toInt(), // ungu
            0xFFC2410C.toInt(), // oranye
            0xFF0F766E.toInt(), // teal
            0xFFBE185D.toInt(), // pink
            0xFF57534E.toInt()  // cokelat
        )
    }

    fun loadSlots(): MutableList<Slot> {
        val out = mutableListOf<Slot>()
        val raw = prefs.getString(KEY_SLOTS, null) ?: return out
        val arr = JSONArray(raw)
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(
                Slot(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    color = o.getInt("color"),
                    processIndex = o.getInt("processIndex"),
                    status = SlotStatus.valueOf(o.optString("status", "UNKNOWN")),
                    lastActive = o.optLong("lastActive", 0L),
                    lastChecked = o.optLong("lastChecked", 0L),
                    lastUrl = o.optString("lastUrl", "")
                )
            )
        }
        return out
    }

    private fun saveSlots(slots: List<Slot>) {
        val arr = JSONArray()
        for (s in slots) {
            val o = JSONObject()
            o.put("id", s.id)
            o.put("name", s.name)
            o.put("color", s.color)
            o.put("processIndex", s.processIndex)
            o.put("status", s.status.name)
            o.put("lastActive", s.lastActive)
            o.put("lastChecked", s.lastChecked)
            o.put("lastUrl", s.lastUrl)
            arr.put(o)
        }
        prefs.edit().putString(KEY_SLOTS, arr.toString()).apply()
    }

    fun getSlot(id: String): Slot? = loadSlots().firstOrNull { it.id == id }

    fun updateSlot(updated: Slot) {
        val slots = loadSlots()
        val i = slots.indexOfFirst { it.id == updated.id }
        if (i >= 0) {
            slots[i] = updated
            saveSlots(slots)
        }
    }

    /** Tambah slot baru. Mengembalikan null bila sudah 10 slot (PRD: maks 10). */
    fun addSlot(name: String, color: Int): Slot? {
        val slots = loadSlots()
        if (slots.size >= MAX_SLOTS) return null
        val used = slots.map { it.processIndex }.toSet()
        val freeIndex = (0 until MAX_SLOTS).first { it !in used }
        val slot = Slot(
            id = UUID.randomUUID().toString(),
            name = name.ifBlank { "Akun ${slots.size + 1}" },
            color = color,
            processIndex = freeIndex
        )
        slots.add(slot)
        saveSlots(slots)
        return slot
    }

    fun deleteSlot(id: String) {
        val slots = loadSlots()
        val slot = slots.firstOrNull { it.id == id } ?: return
        slots.remove(slot)
        saveSlots(slots)
        // Hapus sesi login slot ini: direktori data WebView-nya. Nama direktori
        // yang dipakai WebView: app_webview_<suffix> di dalam dataDir aplikasi.
        // Best-effort: bila proses slot sedang berjalan, sebagian file mungkin
        // dibuat ulang oleh proses itu — tapi suffix berasal dari UUID slot yang
        // sudah dihapus, jadi direktori itu tidak akan pernah dipakai lagi oleh
        // slot mana pun (tidak ada kebangkitan sesi lama).
        try {
            val dir = File(appContext.applicationInfo.dataDir, "app_webview_" + slot.dataSuffix())
            dir.deleteRecursively()
        } catch (_: Exception) {
            // Abaikan: direktori yatim bernama UUID mati tidak membahayakan.
        }
    }

    /** Geser slot satu posisi ke atas (true) atau ke bawah (false). */
    fun moveSlot(id: String, up: Boolean): Boolean {
        val slots = loadSlots()
        val i = slots.indexOfFirst { it.id == id }
        if (i < 0) return false
        val j = if (up) i - 1 else i + 1
        if (j < 0 || j >= slots.size) return false
        val tmp = slots[i]
        slots[i] = slots[j]
        slots[j] = tmp
        saveSlots(slots)
        return true
    }

    /**
     * Apakah proses Android slot ini sedang berjalan (slot sedang dibuka)?
     * Dipakai beranda untuk menampilkan status "Sedang jalan" (PRD §3.1).
     */
    fun isSlotProcessRunning(processIndex: Int): Boolean {
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val target = appContext.packageName + ":slot" + (processIndex + 1)
        return am.runningAppProcesses?.any { it.processName == target } == true
    }
}
