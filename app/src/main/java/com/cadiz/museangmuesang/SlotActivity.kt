package com.cadiz.museangmuesang

import android.os.Build
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

/**
 * Tampilan slot penuh (PRD §3.3): satu WebView per slot, layar penuh,
 * bilah alat tipis (kembali, muat ulang, beranda).
 *
 * ISOLASI SESI — urutan di onCreate ini penting dan tidak boleh diubah:
 *  1. WebView.setDataDirectorySuffix() DIPANGGIL SEBELUM WebView pertama
 *     dibuat di proses ini. Tiap slot berjalan di prosesnya sendiri
 *     (alias .Slot1..Slot10, lihat AndroidManifest) sehingga suffix tiap
 *     slot berbeda → cookie & local storage tidak bocor antar-akun.
 *  2. Baru setelah itu WebView dibuat.
 *
 * Login hanya terjadi di halaman resmi Muse di dalam slot ini. Aplikasi
 * tidak menyimpan password dan tidak membaca isi percakapan — deteksi
 * status hanya melihat URL + ada/tidaknya kolom password (lihat
 * SlotStatusDetector).
 *
 * RAM (PRD §6.4): WebView dijeda saat activity tidak terlihat
 * (onPause/onResume) dan dihancurkan saat activity selesai, jadi slot yang
 * tidak dibuka tidak memakan RAM.
 */
class SlotActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_SLOT_ID = "slot_id"
    }

    private lateinit var repo: SlotRepository
    private lateinit var slot: Slot
    private lateinit var webView: WebView
    private lateinit var titleView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repo = SlotRepository(this)

        val slotId = intent.getStringExtra(EXTRA_SLOT_ID)
        val found = slotId?.let { repo.getSlot(it) }
        if (found == null) {
            Toast.makeText(this, "Slot tidak ditemukan (mungkin sudah dihapus)", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        slot = found

        // (1) Isolasi sesi — HARUS sebelum WebView pertama dibuat di proses ini.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WebView.setDataDirectorySuffix(slot.dataSuffix())
        } else {
            // Android 8.0/8.1 (API 26–27) tidak punya API ini: sesi slot di
            // perangkat itu TIDAK terisolasi penuh. Jujur disampaikan ke user.
            Toast.makeText(
                this,
                "Perhatian: HP ini Android ${Build.VERSION.RELEASE} — isolasi sesi penuh butuh Android 9+",
                Toast.LENGTH_LONG
            ).show()
        }

        // Bilah alat tipis.
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(8, 8, 8, 8)
        }
        toolbar.addView(Button(this).apply {
            text = "‹ Beranda"
            setOnClickListener { finish() }
        })
        titleView = TextView(this).apply {
            text = slot.name
            textSize = 16f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setPadding(12, 0, 12, 0)
        }
        toolbar.addView(titleView)
        toolbar.addView(Button(this).apply {
            text = "‹"
            setOnClickListener { if (::webView.isInitialized && webView.canGoBack()) webView.goBack() }
        })
        toolbar.addView(Button(this).apply {
            text = "›"
            setOnClickListener { if (::webView.isInitialized && webView.canGoForward()) webView.goForward() }
        })
        toolbar.addView(Button(this).apply {
            text = "↻"
            setOnClickListener { if (::webView.isInitialized) webView.reload() }
        })

        // (2) Baru sekarang WebView dibuat.
        webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.allowFileAccess = false
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    return false // semua tautan tetap di dalam slot ini
                }

                override fun onPageFinished(view: WebView, url: String) {
                    super.onPageFinished(view, url)
                    val urlStatus = SlotStatusDetector.fromUrl(url)
                    view.evaluateJavascript(SlotStatusDetector.JS_DETECT) { js ->
                        val status = SlotStatusDetector.fromJsResult(js, urlStatus)
                        val now = System.currentTimeMillis()
                        repo.getSlot(slot.id)?.let {
                            slot = it.copy(
                                status = status,
                                lastActive = now,
                                lastChecked = now,
                                lastUrl = url
                            )
                            repo.updateSlot(slot)
                        }
                    }
                }

                override fun onReceivedError(
                    view: WebView,
                    request: WebResourceRequest,
                    error: WebResourceError
                ) {
                    super.onReceivedError(view, request, error)
                    if (request.isForMainFrame) {
                        Toast.makeText(
                            this@SlotActivity,
                            "Gagal memuat halaman (${error.description}) — periksa internet lalu ketuk ↻",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
            webChromeClient = WebChromeClient()
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(toolbar)
            addView(webView, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0, 1f
            ))
        }
        setContentView(root)

        // Muat URL terakhir slot, atau halaman utama Muse bila slot baru.
        webView.loadUrl(slot.lastUrl.ifBlank { Slot.MUSE_HOME_URL })
    }

    override fun onResume() {
        super.onResume()
        // Slot bisa saja dihapus dari beranda selagi proses ini hidup.
        if (::webView.isInitialized && repo.getSlot(slot.id) == null) {
            finish()
            return
        }
        if (::webView.isInitialized) webView.onResume()
    }

    override fun onPause() {
        if (::webView.isInitialized) webView.onPause()
        super.onPause()
    }

    /** Tombol kembali HP: mundur di riwayat web dulu, baru keluar ke beranda. */
    @Deprecated("Dipakai untuk perilaku kembali WebView")
    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            webView.destroy()
        }
        super.onDestroy()
    }
}
