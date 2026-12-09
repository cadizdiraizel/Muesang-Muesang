package com.cadiz.museangmuesang

/**
 * Satu akun Muse = satu slot.
 *
 * @param id UUID stabil slot ini. Dipakai juga sebagai suffix direktori data
 * WebView ("s" + id tanpa tanda "-"), jadi tiap slot punya cookie &
 * local storage sendiri yang tidak pernah dipakai ulang oleh slot lain —
 * menghapus slot lalu membuat slot baru tidak akan menghidupkan sesi lama.
 * @param processIndex 0..9 — menentukan alias proses mana (.Slot1..Slot10)
 * yang dipakai untuk membuka slot ini (lihat AndroidManifest.xml).
 * @param status status terakhir yang terdeteksi dari halaman slot.
 * @param lastActive epoch-ms terakhir kali slot dibuka.
 * @param lastChecked epoch-ms terakhir kali status dideteksi.
 * @param lastUrl URL terakhir yang dimuat slot ("" = halaman utama Muse).
 */
data class Slot(
    val id: String,
    val name: String,
    val color: Int,
    val processIndex: Int,
    val status: SlotStatus = SlotStatus.UNKNOWN,
    val lastActive: Long = 0L,
    val lastChecked: Long = 0L,
    val lastUrl: String = ""
) {
    /** Suffix direktori data WebView untuk slot ini. */
    fun dataSuffix(): String = "s" + id.replace("-", "")

    companion object {
        /** Halaman masuk tiap slot. Asumsi: https://muse.ai (lihat catatan-build). */
        const val MUSE_HOME_URL = "https://muse.ai"
    }
}

enum class SlotStatus(val label: String) {
    UNKNOWN("Belum dicek"),
    LOGGED_IN("Masuk"),
    NEEDS_LOGIN("Perlu login")
}
