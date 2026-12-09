package com.cadiz.museangmuesang

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.cadiz.museangmuesang.MarkasUi.dp

/**
 * Layar Broadcast (Tahap 2, PRD §3.5): satu pesan → banyak slot.
 *
 * - Mode AMAN (bawaan): teks hanya DIISI ke kolom chat tiap slot; pengguna
 *   menekan kirim sendiri di dalam slot, lalu menekan "Lanjut" untuk pindah
 *   ke slot berikutnya.
 * - Mode OTOMATIS: teks diisi + tombol kirim diklik oleh aplikasi, berjalan
 *   satu per satu antar-slot secara berurutan, dengan jeda 5 detik antar
 *   slot. Mengaktifkannya menampilkan peringatan risiko akun (PRD §6.2).
 *
 * Alur berurutan disimpan di BroadcastRepository (SharedPreferences) —
 * bila activity ini dibuat ulang di tengah jalan, antrian & hasil yang
 * sudah tercatat tetap tampil dan bisa dilanjutkan.
 *
 * Hasil per slot tampil di daftar bawah: TERISI / TERKIRIM / GAGAL + alasan.
 */
class BroadcastActivity : AppCompatActivity() {

    private lateinit var slotRepo: SlotRepository
    private lateinit var bcRepo: BroadcastRepository
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var messageInput: EditText
    private lateinit var modeGroup: RadioGroup
    private lateinit var autoRadio: RadioButton
    private lateinit var checksBox: LinearLayout
    private lateinit var startButton: android.widget.Button
    private lateinit var statusView: TextView
    private lateinit var resultsBox: LinearLayout

    private val checkBoxes = mutableMapOf<String, CheckBox>()
    private var running = false
    private var currentSlot: Slot? = null

    private val slotLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result -> onSlotReturned(result.resultCode, result.data) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        slotRepo = SlotRepository(this)
        bcRepo = BroadcastRepository(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(MarkasUi.NAVY_BG)
            setPadding(20.dp(), 20.dp(), 20.dp(), 20.dp())
        }
        root.addView(TextView(this).apply {
            text = "Broadcast"
            textSize = 24f
            setTextColor(MarkasUi.GOLD)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        root.addView(TextView(this).apply {
            text = "Satu pesan, dikirim ke banyak slot sekaligus."
            textSize = 13f
            setTextColor(MarkasUi.TEXT_MUTED)
            setPadding(0, 4.dp(), 0, 14.dp())
        })

        val scrollContent = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        scrollContent.addView(TextView(this).apply {
            text = "Pesan:"
            setTextColor(MarkasUi.TEXT)
            textSize = 14f
        })
        messageInput = EditText(this).apply {
            hint = "Tulis pesan yang akan dikirim ke slot terpilih…"
            setHintTextColor(MarkasUi.TEXT_MUTED)
            setTextColor(MarkasUi.TEXT)
            minLines = 4
            gravity = android.view.Gravity.TOP or android.view.Gravity.START
            background = MarkasUi.rounded(MarkasUi.NAVY_PANEL, 12f, MarkasUi.CYAN_DARK, 1.dp())
            setPadding(14.dp(), 12.dp(), 14.dp(), 12.dp())
        }
        scrollContent.addView(messageInput)

        scrollContent.addView(TextView(this).apply {
            text = "Mode:"
            setTextColor(MarkasUi.TEXT)
            textSize = 14f
            setPadding(0, 16.dp(), 0, 6.dp())
        })
        modeGroup = RadioGroup(this).apply { orientation = RadioGroup.VERTICAL }
        val safeRadio = RadioButton(this).apply {
            id = View.generateViewId()
            text = "AMAN — isi kolom chat saja, saya kirim sendiri di tiap slot"
            setTextColor(MarkasUi.TEXT)
            textSize = 14f
        }
        autoRadio = RadioButton(this).apply {
            id = View.generateViewId()
            text = "OTOMATIS — isi + klik kirim, jalan satu per satu"
            setTextColor(MarkasUi.TEXT)
            textSize = 14f
        }
        modeGroup.addView(safeRadio)
        modeGroup.addView(autoRadio)
        modeGroup.check(safeRadio.id)
        modeGroup.setOnCheckedChangeListener { _, checkedId ->
            if (checkedId == autoRadio.id) showAutoWarning()
        }
        scrollContent.addView(modeGroup)

        scrollContent.addView(TextView(this).apply {
            text = "Slot tujuan:"
            setTextColor(MarkasUi.TEXT)
            textSize = 14f
            setPadding(0, 16.dp(), 0, 6.dp())
        })
        checksBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scrollContent.addView(checksBox)

        statusView = TextView(this).apply {
            textSize = 13f
            setTextColor(MarkasUi.CYAN)
            setPadding(0, 14.dp(), 0, 0)
        }
        scrollContent.addView(statusView)

        scrollContent.addView(TextView(this).apply {
            text = "Hasil per slot:"
            setTextColor(MarkasUi.TEXT)
            textSize = 14f
            setPadding(0, 12.dp(), 0, 6.dp())
        })
        resultsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scrollContent.addView(resultsBox)

        val scroll = ScrollView(this).apply {
            addView(scrollContent)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        root.addView(scroll)

        startButton = MarkasUi.primaryButton(this, "Mulai Broadcast").apply {
            setOnClickListener { onStartClicked() }
        }
        root.addView(startButton)
        root.addView(MarkasUi.secondaryButton(this, "Bersihkan riwayat hasil").apply {
            setOnClickListener {
                if (running) {
                    Toast.makeText(this@BroadcastActivity, "Broadcast masih berjalan", Toast.LENGTH_SHORT).show()
                } else {
                    bcRepo.clear()
                    renderResults()
                    statusView.text = ""
                    startButton.text = "Mulai Broadcast"
                    startButton.setOnClickListener { onStartClicked() }
                }
            }
        })

        setContentView(root)
        buildSlotChecks()
        renderResults()
        maybeOfferResume()
    }

    private fun buildSlotChecks() {
        checksBox.removeAllViews()
        checkBoxes.clear()
        val slots = slotRepo.loadSlots()
        if (slots.isEmpty()) {
            checksBox.addView(TextView(this).apply {
                text = "Belum ada slot. Tambah slot dulu di beranda."
                setTextColor(MarkasUi.TEXT_MUTED)
                textSize = 13f
            })
            return
        }
        for (slot in slots) {
            val cb = CheckBox(this).apply {
                text = "${slot.name} — ${slot.status.label}"
                setTextColor(MarkasUi.TEXT)
                textSize = 14f
                // Bawaan: semua slot berstatus Masuk tercentang.
                isChecked = slot.status == SlotStatus.LOGGED_IN
            }
            checkBoxes[slot.id] = cb
            checksBox.addView(cb)
        }
    }

    private fun showAutoWarning() {
        AlertDialog.Builder(this)
            .setTitle("Mode Otomatis")
            .setMessage(
                "Aplikasi akan mengklik tombol kirim untukmu, satu slot demi satu slot.\n\n" +
                    "Perhatian: pengiriman otomatis massal ke banyak akun bisa dianggap pola " +
                    "tidak wajar oleh platform dan berisiko akun dibatasi. Mode AMAN lebih " +
                    "disarankan untuk pemakaian harian."
            )
            .setPositiveButton("Saya paham", null)
            .setNegativeButton("Balik ke Mode Aman") { _, _ ->
                modeGroup.check(modeGroup.getChildAt(0).id)
            }
            .show()
    }

    private fun onStartClicked() {
        if (running) return
        val message = messageInput.text.toString().trim()
        if (message.isEmpty()) {
            Toast.makeText(this, "Tulis dulu pesannya", Toast.LENGTH_SHORT).show()
            return
        }
        val targets = slotRepo.loadSlots().filter { checkBoxes[it.id]?.isChecked == true }
        if (targets.isEmpty()) {
            Toast.makeText(this, "Centang minimal satu slot tujuan", Toast.LENGTH_SHORT).show()
            return
        }
        val state = BroadcastRepository.State(
            message = message,
            autoMode = modeGroup.checkedRadioButtonId == autoRadio.id,
            active = true,
            queue = targets.map { it.id },
            results = emptyList()
        )
        bcRepo.save(state)
        renderResults()
        launchNext()
    }

    /** Bila ada antrian tersisa dari sesi sebelumnya, tawarkan lanjut. */
    private fun maybeOfferResume() {
        val state = bcRepo.load()
        if (state.active && state.queue.isNotEmpty() && !running) {
            statusView.text = "Ada broadcast terputus: ${state.queue.size} slot belum diproses."
            startButton.text = "Lanjutkan antrian (${state.queue.size} slot)"
            startButton.setOnClickListener {
                if (state.message.isNotEmpty()) {
                    messageInput.setText(state.message)
                }
                launchNext()
            }
        }
    }

    private fun launchNext() {
        val state = bcRepo.load()
        val nextId = state.queue.firstOrNull()
        if (nextId == null) {
            running = false
            currentSlot = null
            bcRepo.save(state.copy(active = false))
            statusView.text = "Broadcast selesai. Lihat hasil per slot di atas."
            startButton.text = "Mulai Broadcast"
            startButton.setOnClickListener { onStartClicked() }
            setInputsEnabled(true)
            return
        }
        val slot = slotRepo.getSlot(nextId)
        if (slot == null) {
            // Slot sudah dihapus di tengah jalan — catat gagal, lanjut.
            recordResult(nextId, "(slot terhapus)", BroadcastRepository.STATUS_FAILED, "Slot tidak ditemukan")
            bcRepo.save(bcRepo.load().copy(queue = state.queue.drop(1)))
            launchNext()
            return
        }
        running = true
        currentSlot = slot
        setInputsEnabled(false)
        statusView.text = if (state.autoMode) {
            "Mode OTOMATIS: memproses slot “${slot.name}”…"
        } else {
            "Mode AMAN: membuka slot “${slot.name}” — teks akan diisi, ketuk kirim sendiri di sana, lalu tekan Lanjut."
        }
        val alias = "$packageName.Slot${slot.processIndex + 1}"
        val intent = Intent().apply {
            component = ComponentName(packageName, alias)
            putExtra(SlotActivity.EXTRA_SLOT_ID, slot.id)
            putExtra(SlotActivity.EXTRA_FILL_TEXT, state.message)
            putExtra(SlotActivity.EXTRA_AUTO_SEND, state.autoMode)
            putExtra(SlotActivity.EXTRA_BROADCAST, true)
        }
        try {
            slotLauncher.launch(intent)
        } catch (e: Exception) {
            recordResult(slot.id, slot.name, BroadcastRepository.STATUS_FAILED, "Tidak bisa membuka slot: ${e.message}")
            bcRepo.save(bcRepo.load().copy(queue = state.queue.drop(1)))
            handler.postDelayed({ launchNext() }, 600)
        }
    }

    private fun onSlotReturned(resultCode: Int, data: Intent?) {
        val slot = currentSlot ?: return
        val state = bcRepo.load()
        val status = data?.getStringExtra(SlotActivity.RESULT_STATUS)
        val reason = data?.getStringExtra(SlotActivity.RESULT_REASON) ?: ""
        when {
            status == SlotActivity.STATUS_ABORT -> {
                recordResult(slot.id, slot.name, BroadcastRepository.STATUS_FAILED, "Broadcast dihentikan pengguna")
                running = false
                currentSlot = null
                bcRepo.save(bcRepo.load().copy(active = false, queue = emptyList()))
                statusView.text = "Broadcast dihentikan."
                startButton.text = "Mulai Broadcast"
                startButton.setOnClickListener { onStartClicked() }
                setInputsEnabled(true)
                renderResults()
                return
            }
            resultCode == Activity.RESULT_OK && status != null -> {
                recordResult(slot.id, slot.name, status, reason)
            }
            else -> {
                recordResult(
                    slot.id, slot.name, BroadcastRepository.STATUS_FAILED,
                    "Slot ditutup sebelum selesai"
                )
            }
        }
        renderResults()
        bcRepo.save(bcRepo.load().copy(queue = state.queue.drop(1)))
        // Jeda antar-slot: Mode Otomatis 5 detik (lebih wajar), Mode Aman singkat.
        val delay = if (state.autoMode) 5_000L else 700L
        if (state.autoMode && bcRepo.load().queue.isNotEmpty()) {
            statusView.text = "Slot “${slot.name}” selesai. Jeda 5 detik sebelum slot berikutnya…"
        }
        handler.postDelayed({ launchNext() }, delay)
    }

    private fun recordResult(slotId: String, slotName: String, status: String, reason: String) {
        val state = bcRepo.load()
        bcRepo.save(
            state.copy(
                results = state.results + BroadcastRepository.Result(slotId, slotName, status, reason)
            )
        )
    }

    private fun renderResults() {
        resultsBox.removeAllViews()
        val results = bcRepo.load().results
        if (results.isEmpty()) {
            resultsBox.addView(TextView(this).apply {
                text = "Belum ada hasil."
                setTextColor(MarkasUi.TEXT_MUTED)
                textSize = 13f
            })
            return
        }
        for (r in results) {
            val chipColor = when (r.status) {
                BroadcastRepository.STATUS_SENT -> MarkasUi.GREEN
                BroadcastRepository.STATUS_FILLED -> MarkasUi.CYAN
                else -> MarkasUi.RED
            }
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = MarkasUi.rounded(MarkasUi.NAVY_PANEL, 10f)
                setPadding(12.dp(), 10.dp(), 12.dp(), 10.dp())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, 0, 8.dp()) }
            }
            row.addView(TextView(this).apply {
                text = "${r.slotName} — ${r.status}"
                setTextColor(chipColor)
                textSize = 14f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            })
            if (r.reason.isNotBlank()) {
                row.addView(TextView(this).apply {
                    text = r.reason
                    setTextColor(MarkasUi.TEXT_MUTED)
                    textSize = 12f
                })
            }
            resultsBox.addView(row)
        }
    }

    private fun setInputsEnabled(enabled: Boolean) {
        messageInput.isEnabled = enabled
        for (i in 0 until modeGroup.childCount) modeGroup.getChildAt(i).isEnabled = enabled
        checkBoxes.values.forEach { it.isEnabled = enabled }
        startButton.isEnabled = enabled
        startButton.alpha = if (enabled) 1f else 0.5f
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
