package com.cadiz.museangmuesang

import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.cadiz.museangmuesang.MarkasUi.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Beranda (PRD §3.1–3.2): kisi kartu slot + tambah/kelola slot.
 * UI dibangun dari kode (pola MochiKu) supaya proyek tetap kecil.
 *
 * Tahap 2: tampilan dipoles ke tema gelap Markas Cadiz (navy, cyan, emas) —
 * header rapi, kartu slot dengan chip status (Masuk = hijau, Perlu login =
 * merah, Belum dicek = abu), dan tombol Broadcast menuju layar broadcast.
 *
 * Status kartu: "Sedang jalan" bila proses slot sedang berjalan,
 * kalau tidak memakai status terakhir yang terdeteksi saat slot dibuka.
 * Status diperbarui tiap kali slot dibuka — bukan dicek di latar belakang —
 * karena memeriksa sesi butuh memuat halaman di proses slot itu sendiri.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var repo: SlotRepository
    private lateinit var grid: GridLayout
    private lateinit var countView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repo = SlotRepository(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(MarkasUi.NAVY_BG)
            setPadding(20.dp(), 20.dp(), 20.dp(), 20.dp())
        }

        // Header aplikasi.
        root.addView(TextView(this).apply {
            text = "Museang Muesang"
            textSize = 26f
            setTextColor(MarkasUi.GOLD)
            typeface = Typeface.DEFAULT_BOLD
        })
        root.addView(TextView(this).apply {
            text = "Multi-akun Muse dalam satu aplikasi"
            textSize = 13f
            setTextColor(MarkasUi.CYAN)
        })
        countView = TextView(this).apply {
            textSize = 13f
            setTextColor(MarkasUi.TEXT_MUTED)
            setPadding(0, 6.dp(), 0, 0)
        }
        root.addView(countView)

        grid = GridLayout(this).apply {
            columnCount = 2
            setPadding(0, 14.dp(), 0, 14.dp())
        }
        val scroll = ScrollView(this).apply {
            addView(grid)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        root.addView(scroll)

        root.addView(MarkasUi.primaryButton(this, "Broadcast ke banyak slot").apply {
            setOnClickListener {
                startActivity(Intent(this@MainActivity, BroadcastActivity::class.java))
            }
        })
        root.addView(MarkasUi.secondaryButton(this, "＋ Tambah slot").apply {
            setOnClickListener { showSlotDialog(null) }
        })
        root.addView(TextView(this).apply {
            text = "Login dilakukan di halaman resmi Muse di dalam slot — " +
                "aplikasi tidak menyimpan password. Status diperbarui setiap kali slot dibuka."
            textSize = 12f
            setTextColor(MarkasUi.TEXT_MUTED)
            setPadding(0, 12.dp(), 0, 0)
        })

        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        refreshGrid()
    }

    private fun refreshGrid() {
        val slots = repo.loadSlots()
        countView.text = "${slots.size} / ${SlotRepository.MAX_SLOTS} slot terpakai"
        grid.removeAllViews()
        for (slot in slots) {
            grid.addView(buildCard(slot))
        }
        if (slots.isEmpty()) {
            grid.addView(TextView(this).apply {
                text = "Belum ada slot.\nKetuk “Tambah slot” untuk menambahkan akun Muse pertama."
                textSize = 15f
                setTextColor(MarkasUi.TEXT_MUTED)
                setPadding(8.dp(), 24.dp(), 8.dp(), 24.dp())
            })
        }
    }

    private fun buildCard(slot: Slot): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14.dp(), 14.dp(), 14.dp(), 14.dp())
            background = GradientDrawable().apply {
                setColor(slot.color)
                cornerRadius = 20.dp().toFloat()
                setStroke(2.dp(), MarkasUi.GOLD)
            }
            layoutParams = GridLayout.LayoutParams().apply {
                width = 0
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(6.dp(), 6.dp(), 6.dp(), 6.dp())
            }
            minimumHeight = 158.dp()
        }
        card.addView(TextView(this).apply {
            text = slot.name
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })

        // Chip status: pil gelap transparan + titik berwarna + label.
        val running = repo.isSlotProcessRunning(slot.processIndex)
        val statusText = if (running) "Sedang jalan" else slot.status.label
        val dotColor = when {
            running -> MarkasUi.GOLD
            slot.status == SlotStatus.LOGGED_IN -> MarkasUi.GREEN
            slot.status == SlotStatus.NEEDS_LOGIN -> MarkasUi.RED
            else -> MarkasUi.GRAY_CHIP
        }
        val chip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.argb(110, 0, 0, 0))
                cornerRadius = 12.dp().toFloat()
            }
            setPadding(10.dp(), 5.dp(), 10.dp(), 5.dp())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 10.dp(), 0, 6.dp()) }
        }
        chip.addView(View(this).apply {
            background = GradientDrawable().apply {
                setColor(dotColor)
                shape = GradientDrawable.OVAL
            }
            layoutParams = LinearLayout.LayoutParams(11.dp(), 11.dp())
        })
        chip.addView(TextView(this).apply {
            text = "  $statusText"
            textSize = 13f
            setTextColor(Color.WHITE)
        })
        card.addView(chip)

        card.addView(TextView(this).apply {
            text = if (slot.lastActive == 0L) "Belum pernah dibuka"
            else "Terakhir aktif: ${relativeTime(slot.lastActive)}"
            textSize = 12f
            setTextColor(Color.argb(225, 255, 255, 255))
        })
        card.addView(Button(this).apply {
            text = "Kelola"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.argb(70, 255, 255, 255))
                cornerRadius = 10.dp().toFloat()
            }
            setOnClickListener { showSlotDialog(slot) }
        })
        card.setOnClickListener { openSlot(slot) }
        return card
    }

    /** Buka slot lewat alias prosesnya (.Slot1..Slot10) — lihat AndroidManifest. */
    private fun openSlot(slot: Slot) {
        val alias = "$packageName.Slot${slot.processIndex + 1}"
        val intent = Intent().apply {
            component = ComponentName(packageName, alias)
            putExtra(SlotActivity.EXTRA_SLOT_ID, slot.id)
        }
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Tidak bisa membuka slot: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    /** Dialog tambah (slot == null) atau kelola slot. */
    private fun showSlotDialog(slot: Slot?) {
        val isNew = slot == null
        if (isNew && repo.loadSlots().size >= SlotRepository.MAX_SLOTS) {
            Toast.makeText(this, "Maksimal ${SlotRepository.MAX_SLOTS} slot", Toast.LENGTH_SHORT).show()
            return
        }
        var chosenColor = slot?.color ?: SlotRepository.PALETTE[repo.loadSlots().size % SlotRepository.PALETTE.size]

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24.dp(), 8.dp(), 24.dp(), 8.dp())
        }
        val nameInput = EditText(this).apply {
            hint = "Nama slot, mis. Akun Konten"
            inputType = InputType.TYPE_CLASS_TEXT
            setText(slot?.name ?: "")
        }
        body.addView(nameInput)
        body.addView(TextView(this).apply { text = "Warna kartu:"; setPadding(0, 16.dp(), 0, 8.dp()) })

        val swatches = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val swatchButtons = mutableListOf<Button>()
        fun paintSwatches() {
            for ((i, b) in swatchButtons.withIndex()) {
                b.text = if (SlotRepository.PALETTE[i] == chosenColor) "✓" else ""
            }
        }
        for (c in SlotRepository.PALETTE) {
            val b = Button(this).apply {
                text = ""
                background = GradientDrawable().apply {
                    setColor(c)
                    shape = GradientDrawable.OVAL
                }
                layoutParams = LinearLayout.LayoutParams(36.dp(), 36.dp()).apply {
                    setMargins(3.dp(), 0, 3.dp(), 0)
                }
                setOnClickListener {
                    chosenColor = c
                    paintSwatches()
                }
            }
            swatchButtons.add(b)
            swatches.addView(b)
        }
        body.addView(swatches)
        paintSwatches()

        val dialog = AlertDialog.Builder(this)
            .setTitle(if (isNew) "Tambah slot" else "Kelola slot")
            .setView(body)
            .setPositiveButton("Simpan", null)
            .setNegativeButton("Batal", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = nameInput.text.toString().trim()
                if (isNew) {
                    val created = repo.addSlot(name, chosenColor)
                    if (created == null) {
                        Toast.makeText(this, "Maksimal ${SlotRepository.MAX_SLOTS} slot", Toast.LENGTH_SHORT).show()
                    }
                } else if (slot != null) {
                    repo.updateSlot(slot.copy(name = name.ifBlank { slot.name }, color = chosenColor))
                }
                dialog.dismiss()
                refreshGrid()
            }
        }
        dialog.show()

        // Tombol tambahan di bawah dialog (kelola saja): naik / turun / hapus.
        if (!isNew) {
            val extra = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(0, 12.dp(), 0, 0)
            }
            fun smallBtn(t: String, action: () -> Unit) = Button(this).apply {
                text = t
                setOnClickListener { action() }
            }
            extra.addView(smallBtn("↑ Naik") {
                repo.moveSlot(slot!!.id, true); refreshGrid(); dialog.dismiss()
            })
            extra.addView(smallBtn("↓ Turun") {
                repo.moveSlot(slot!!.id, false); refreshGrid(); dialog.dismiss()
            })
            extra.addView(smallBtn("Hapus") {
                confirmDelete(slot!!, dialog)
            })
            body.addView(extra)
        }
    }

    /** Hapus dengan konfirmasi — menghapus slot = menghapus sesi login-nya. */
    private fun confirmDelete(slot: Slot, parentDialog: AlertDialog) {
        AlertDialog.Builder(this)
            .setTitle("Hapus slot “${slot.name}”?")
            .setMessage("Sesi login akun ini akan ikut terhapus dari HP. Tindakan ini tidak bisa dibatalkan.")
            .setPositiveButton("Hapus") { _, _ ->
                repo.deleteSlot(slot.id)
                parentDialog.dismiss()
                refreshGrid()
                Toast.makeText(this, "Slot “${slot.name}” dihapus", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun relativeTime(epochMs: Long): String {
        val diffMin = (System.currentTimeMillis() - epochMs) / 60_000
        return when {
            diffMin < 1 -> "baru saja"
            diffMin < 60 -> "$diffMin mnt lalu"
            diffMin < 60 * 24 -> "${diffMin / 60} jam lalu"
            diffMin < 60 * 48 -> "kemarin"
            else -> SimpleDateFormat("d MMM HH.mm", Locale("id", "ID")).format(Date(epochMs))
        }
    }
}
