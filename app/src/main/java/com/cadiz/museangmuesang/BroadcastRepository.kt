package com.cadiz.museangmuesang

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Antrian broadcast (Tahap 2) — disimpan di SharedPreferences supaya alur
 * berurutan antar-slot TIDAK hilang saat pengguna berpindah activity atau
 * activity broadcast dibuat ulang di tengah jalan. BroadcastActivity adalah
 * pemilik tunggal state ini (berjalan di proses utama); SlotActivity hanya
 * menerima perintah lewat intent extras dan mengembalikan hasil lewat
 * setResult — jadi tidak ada perebutan tulis antar-proses.
 *
 * Status per slot: "TERISI" (Mode Aman — teks masuk kolom chat, pengguna
 * kirim sendiri), "TERKIRIM" (Mode Otomatis — tombol kirim terklik),
 * "GAGAL" (+ alasan singkat).
 */
class BroadcastRepository(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        const val PREFS_NAME = "museang_muesang_broadcast"
        private const val KEY_MESSAGE = "message"
        private const val KEY_AUTO = "auto_mode"
        private const val KEY_ACTIVE = "active"
        private const val KEY_QUEUE = "queue_json"
        private const val KEY_RESULTS = "results_json"

        const val STATUS_FILLED = "TERISI"
        const val STATUS_SENT = "TERKIRIM"
        const val STATUS_FAILED = "GAGAL"
    }

    data class Result(
        val slotId: String,
        val slotName: String,
        val status: String,
        val reason: String
    )

    data class State(
        val message: String = "",
        val autoMode: Boolean = false,
        val active: Boolean = false,
        val queue: List<String> = emptyList(),
        val results: List<Result> = emptyList()
    )

    fun load(): State {
        val queue = mutableListOf<String>()
        prefs.getString(KEY_QUEUE, null)?.let { raw ->
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) queue.add(arr.getString(i))
        }
        val results = mutableListOf<Result>()
        prefs.getString(KEY_RESULTS, null)?.let { raw ->
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                results.add(
                    Result(
                        slotId = o.getString("slotId"),
                        slotName = o.getString("slotName"),
                        status = o.getString("status"),
                        reason = o.optString("reason", "")
                    )
                )
            }
        }
        return State(
            message = prefs.getString(KEY_MESSAGE, "") ?: "",
            autoMode = prefs.getBoolean(KEY_AUTO, false),
            active = prefs.getBoolean(KEY_ACTIVE, false),
            queue = queue,
            results = results
        )
    }

    fun save(state: State) {
        val q = JSONArray()
        state.queue.forEach { q.put(it) }
        val r = JSONArray()
        for (res in state.results) {
            val o = JSONObject()
            o.put("slotId", res.slotId)
            o.put("slotName", res.slotName)
            o.put("status", res.status)
            o.put("reason", res.reason)
            r.put(o)
        }
        prefs.edit()
            .putString(KEY_MESSAGE, state.message)
            .putBoolean(KEY_AUTO, state.autoMode)
            .putBoolean(KEY_ACTIVE, state.active)
            .putString(KEY_QUEUE, q.toString())
            .putString(KEY_RESULTS, r.toString())
            .apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }
}
