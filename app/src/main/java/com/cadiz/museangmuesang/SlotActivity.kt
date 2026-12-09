package com.cadiz.museangmuesang

import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.cadiz.museangmuesang.MarkasUi.dp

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
 * tidak menyimpan password.
 *
 * TAHAP 2 menambah dua kemampuan di atas fondasi yang sama:
 *  - Isi otomatis (broadcast & operan): bila dibuka dengan EXTRA_FILL_TEXT,
 *    teks itu disuntikkan ke kolom chat halaman Muse lewat MuseChatJs
 *    setelah halaman selesai dimuat. EXTRA_AUTO_SEND=true → tombol kirim
 *    ikut diklik (Mode Otomatis broadcast). EXTRA_BROADCAST=true → activity
 *    ini bagian dari antrian broadcast: hasil dilaporkan balik lewat
 *    setResult (TERISI / TERKIRIM / GAGAL + alasan). Di Mode Aman,
 *    pengguna menekan kirim sendiri lalu menekan tombol "Lanjut" di bilah
 *    bawah. Tanpa EXTRA_BROADCAST (operan), teks hanya diisi — pengguna
 *    memeriksa dulu dan mengirim sendiri.
 *  - Mode operan: tombol "Oper" mengambil jawaban Muse terakhir dari
 *    halaman ini (best-effort via JS), lalu membuka slot tujuan dengan
 *    prompt operan terisi. Bila ekstraksi gagal, pengguna diberi tahu
 *    alasannya dan ditawari templat operan kosong untuk ditempel manual.
 *
 * RAM (PRD §6.4): WebView dijeda saat activity tidak terlihat
 * (onPause/onResume) dan dihancurkan saat activity selesai, jadi slot yang
 * tidak dibuka tidak memakan RAM.
 */
class SlotActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_SLOT_ID = "slot_id"

        /** Teks yang harus diisi ke kolom chat setelah halaman dimuat. */
        const val EXTRA_FILL_TEXT = "fill_text"

        /** true = setelah terisi, klik tombol kirim juga (Mode Otomatis). */
        const val EXTRA_AUTO_SEND = "auto_send"

        /** true = activity ini bagian dari antrian broadcast; laporkan hasil via setResult. */
        const val EXTRA_BROADCAST = "broadcast"

        const val RESULT_STATUS = "result_status"
        const val RESULT_REASON = "result_reason"
        const val STATUS_ABORT = "ABORT"
    }

    private lateinit var repo: SlotRepository
    private lateinit var slot: Slot
    private lateinit var webView: WebView
    private lateinit var titleView: TextView
    private lateinit var amanBar: LinearLayout
    private val handler = Handler(Looper.getMainLooper())

    private var pendingFillText: String? = null
    private var pendingAutoSend: Boolean = false
    private var isBroadcast: Boolean = false
    private var fillStarted: Boolean = false
    private var fillDone: Boolean = false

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
        pendingFillText = intent.getStringExtra(EXTRA_FILL_TEXT)
        pendingAutoSend = intent.getBooleanExtra(EXTRA_AUTO_SEND, false)
        isBroadcast = intent.getBooleanExtra(EXTRA_BROADCAST, false)
        if (isBroadcast) {
            // Hasil bawaan bila pengguna keluar tanpa menyelesaikan alur.
            setResult(RESULT_CANCELED)
        }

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

        // Bilah alat tipis (tema Markas: panel navy, teks putih).
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(MarkasUi.NAVY_PANEL)
            setPadding(8.dp(), 8.dp(), 8.dp(), 8.dp())
        }
        toolbar.addView(MarkasUi.toolbarButton(this, "‹ Beranda").apply {
            setOnClickListener { finish() }
        })
        titleView = TextView(this).apply {
            text = slot.name
            textSize = 16f
            setTextColor(MarkasUi.TEXT)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setPadding(12.dp(), 0, 12.dp(), 0)
        }
        toolbar.addView(titleView)
        toolbar.addView(MarkasUi.toolbarButton(this, "Oper").apply {
            setOnClickListener { startHandoff() }
        })
        toolbar.addView(MarkasUi.toolbarButton(this, "‹").apply {
            setOnClickListener { if (::webView.isInitialized && webView.canGoBack()) webView.goBack() }
        })
        toolbar.addView(MarkasUi.toolbarButton(this, "›").apply {
            setOnClickListener { if (::webView.isInitialized && webView.canGoForward()) webView.goForward() }
        })
        toolbar.addView(MarkasUi.toolbarButton(this, "↻").apply {
            setOnClickListener { if (::webView.isInitialized) webView.reload() }
        })

        // Bilah bawah Mode Aman broadcast: muncul setelah teks terisi.
        amanBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(MarkasUi.NAVY_PANEL)
            setPadding(12.dp(), 10.dp(), 12.dp(), 10.dp())
            visibility = View.GONE
        }
        amanBar.addView(TextView(this).apply {
            text = "Broadcast Mode AMAN: teks sudah diisi di kolom chat. " +
                "Ketuk tombol kirim di halaman ini, lalu tekan Lanjut."
            setTextColor(MarkasUi.GOLD)
            textSize = 13f
        })
        val amanButtons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 8.dp(), 0, 0)
        }
        amanButtons.addView(MarkasUi.primaryButton(this, "Lanjut ke slot berikutnya ›").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                reportBroadcastResult(BroadcastRepository.STATUS_FILLED, "")
                finish()
            }
        })
        amanButtons.addView(MarkasUi.secondaryButton(this, "Akhiri").apply {
            setOnClickListener {
                reportBroadcastResult(STATUS_ABORT, "")
                finish()
            }
        })
        amanBar.addView(amanButtons)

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
                    maybeFill()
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
                        if (isBroadcast && pendingFillText != null && !fillDone) {
                            fillDone = true
                            reportBroadcastResult(
                                BroadcastRepository.STATUS_FAILED,
                                "Halaman gagal dimuat: ${error.description}"
                            )
                            handler.postDelayed({ finish() }, 900)
                        }
                    }
                }
            }
            webChromeClient = WebChromeClient()
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(MarkasUi.NAVY_BG)
            addView(toolbar)
            addView(webView, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0, 1f
            ))
            addView(amanBar)
        }
        setContentView(root)

        // Muat URL terakhir slot, atau halaman utama Muse bila slot baru.
        webView.loadUrl(slot.lastUrl.ifBlank { Slot.MUSE_HOME_URL })
    }

    // ---------------- Isi otomatis (broadcast & operan) ----------------

    /** Setelah halaman selesai dimuat, jalankan pengisian (sekali saja). */
    private fun maybeFill() {
        val text = pendingFillText ?: return
        if (fillDone || fillStarted) return
        fillStarted = true
        // Beri waktu halaman chat selesai dirender (SPA) sebelum menyuntik JS.
        handler.postDelayed({ attemptFill(text, retriesLeft = 1) }, 1500)
    }

    private fun attemptFill(text: String, retriesLeft: Int) {
        if (fillDone || isFinishing) return
        webView.evaluateJavascript(MuseChatJs.fillScript(text, pendingAutoSend)) { raw ->
            val res = MuseChatJs.parseFillResult(raw)
            if (!res.ok && retriesLeft > 0) {
                handler.postDelayed({ attemptFill(text, retriesLeft - 1) }, 2000)
                return@evaluateJavascript
            }
            fillDone = true
            onFillFinished(res)
        }
    }

    private fun onFillFinished(res: MuseChatJs.FillResult) {
        if (isBroadcast) {
            if (pendingAutoSend) {
                val status = when {
                    res.sent -> BroadcastRepository.STATUS_SENT
                    res.ok -> BroadcastRepository.STATUS_FILLED
                    else -> BroadcastRepository.STATUS_FAILED
                }
                Toast.makeText(
                    this,
                    when (status) {
                        BroadcastRepository.STATUS_SENT -> "Slot “${slot.name}”: pesan terkirim"
                        BroadcastRepository.STATUS_FILLED -> "Slot “${slot.name}”: terisi, belum terkirim — ${res.reason}"
                        else -> "Slot “${slot.name}” gagal: ${res.reason}"
                    },
                    Toast.LENGTH_LONG
                ).show()
                reportBroadcastResult(status, res.reason)
                handler.postDelayed({ finish() }, 900)
            } else {
                // Mode Aman: pengguna kirim sendiri, lalu tekan Lanjut.
                if (res.ok) {
                    amanBar.visibility = View.VISIBLE
                    Toast.makeText(
                        this,
                        "Teks terisi di slot “${slot.name}” — ketuk kirim di halaman, lalu Lanjut",
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    Toast.makeText(this, "Slot “${slot.name}” gagal diisi: ${res.reason}", Toast.LENGTH_LONG).show()
                    reportBroadcastResult(BroadcastRepository.STATUS_FAILED, res.reason)
                    handler.postDelayed({ finish() }, 1200)
                }
            }
        } else {
            // Operan: teks hanya diisi, pengguna memeriksa & mengirim sendiri.
            if (res.ok) {
                Toast.makeText(
                    this,
                    "Prompt operan sudah terisi di slot “${slot.name}” — periksa dulu, lalu kirim sendiri",
                    Toast.LENGTH_LONG
                ).show()
            } else {
                Toast.makeText(this, "Gagal mengisi prompt operan: ${res.reason}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun reportBroadcastResult(status: String, reason: String) {
        val data = Intent().apply {
            putExtra(RESULT_STATUS, status)
            putExtra(RESULT_REASON, reason)
        }
        setResult(RESULT_OK, data)
    }

    // ---------------- Mode operan ----------------

    /** Ambil jawaban terakhir dari halaman ini, lalu tawarkan slot tujuan. */
    private fun startHandoff() {
        if (!::webView.isInitialized) return
        Toast.makeText(this, "Mengambil jawaban terakhir…", Toast.LENGTH_SHORT).show()
        webView.evaluateJavascript(MuseChatJs.extractLastAnswerScript()) { raw ->
            val res = MuseChatJs.parseExtractResult(raw)
            if (res.ok && res.text.isNotBlank()) {
                showHandoffPicker(res.text)
            } else {
                showHandoffFallback(res.reason)
            }
        }
    }

    private fun showHandoffFallback(reason: String) {
        AlertDialog.Builder(this)
            .setTitle("Jawaban tidak bisa diambil otomatis")
            .setMessage(
                "Alasan: $reason\n\n" +
                    "Kamu tetap bisa membuka slot tujuan dengan templat operan kosong, " +
                    "lalu tempel jawabannya secara manual di kolom chat slot tujuan."
            )
            .setPositiveButton("Pilih slot tujuan") { _, _ -> showHandoffPicker(null) }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun showHandoffPicker(answerText: String?) {
        val others = repo.loadSlots().filter { it.id != slot.id }
        if (others.isEmpty()) {
            Toast.makeText(this, "Belum ada slot lain untuk dioperi", Toast.LENGTH_LONG).show()
            return
        }
        val names = others.map { it.name }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Oper jawaban terakhir ke slot lain")
            .setItems(names) { _, which ->
                val target = others[which]
                val prompt = if (answerText != null) {
                    "Ini operan dari slot ${slot.name}:\n$answerText\n\nTolong lanjutkan / bantu tugas ini."
                } else {
                    // Templat kosong untuk ditempel manual — bisa diedit di slot tujuan.
                    "Ini operan dari slot ${slot.name}:\n\nTolong lanjutkan / bantu tugas ini."
                }
                openSlotWithFill(target, prompt)
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    /** Buka slot tujuan lewat alias prosesnya, dengan prompt operan terisi (tanpa auto-kirim). */
    private fun openSlotWithFill(target: Slot, fillText: String) {
        val alias = "$packageName.Slot${target.processIndex + 1}"
        val intent = Intent().apply {
            component = ComponentName(packageName, alias)
            putExtra(EXTRA_SLOT_ID, target.id)
            putExtra(EXTRA_FILL_TEXT, fillText)
            putExtra(EXTRA_AUTO_SEND, false)
            putExtra(EXTRA_BROADCAST, false)
        }
        try {
            startActivity(intent)
            Toast.makeText(this, "Membuka slot “${target.name}”…", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Tidak bisa membuka slot tujuan: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    // ---------------- Siklus hidup (sama seperti Tahap 1) ----------------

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
        handler.removeCallbacksAndMessages(null)
        if (::webView.isInitialized) {
            webView.destroy()
        }
        super.onDestroy()
    }
}
