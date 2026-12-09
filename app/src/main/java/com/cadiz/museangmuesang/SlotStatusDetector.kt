package com.cadiz.museangmuesang

/**
 * Deteksi status sesi dari halaman yang dimuat slot (PRD §3.4).
 *
 * HEURISTIK, bukan API resmi — Muse tidak menyediakan endpoint status login,
 * jadi deteksi memakai URL + isi halaman (PRD §6.3: bila Muse mengubah
 * tampilan web-nya, heuristik ini yang perlu disesuaikan):
 *  - URL mengandung /login, /auth, /signin, atau halaman login Google
 *    → perlu login.
 *  - Halaman punya kolom password, atau teksnya mengajak "Log in"/"Sign in"
 *    → perlu login.
 *  - Selain itu, halaman muse.ai yang berhasil dimuat → dianggap masuk.
 *
 * Status hanya diperbarui saat slot dibuka (SlotActivity), karena memeriksa
 * sesi butuh memuat halaman di proses slot itu sendiri — tidak bisa dicek
 * dari proses beranda tanpa mencampur cookie antar-slot.
 */
object SlotStatusDetector {

    fun fromUrl(url: String?): SlotStatus? {
        if (url == null) return null
        val u = url.lowercase()
        return when {
            "/login" in u || "/auth" in u || "/signin" in u ||
                "accounts.google.com" in u || "login." in u -> SlotStatus.NEEDS_LOGIN
            "muse.ai" in u -> SlotStatus.LOGGED_IN
            else -> null
        }
    }

    /**
     * JavaScript yang dievaluasi setelah halaman selesai dimuat.
     * Mengembalikan string "login" atau "chat".
     */
    const val JS_DETECT = """(function(){
        try {
            if (document.querySelector('input[type="password"]')) return 'login';
            var t = (document.body ? document.body.innerText : '').toLowerCase();
            if (t.indexOf('log in') !== -1 || t.indexOf('sign in') !== -1) return 'login';
            return 'chat';
        } catch (e) { return 'unknown'; }
    })();"""

    fun fromJsResult(result: String?, urlStatus: SlotStatus?): SlotStatus {
        if (result == "\"login\"" || result == "login") return SlotStatus.NEEDS_LOGIN
        if (result == "\"chat\"" || result == "chat") return SlotStatus.LOGGED_IN
        return urlStatus ?: SlotStatus.UNKNOWN
    }
}
