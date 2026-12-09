package com.cadiz.museangmuesang

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.widget.Button

/**
 * Palet & gaya bersama — tema gelap "Markas Cadiz" (Tahap 2, poles tampilan):
 * navy gelap sebagai latar, cyan sebagai aksen utama, emas untuk aksi
 * penting & judul. Semua UI aplikasi dibangun dari kode (pola Tahap 1),
 * jadi warna terpusat di sini agar konsisten antar-layar.
 */
object MarkasUi {

    val NAVY_BG = Color.rgb(0x0B, 0x1D, 0x33)        // latar utama
    val NAVY_PANEL = Color.rgb(0x12, 0x2A, 0x47)     // panel / bilah alat
    val NAVY_CARD = Color.rgb(0x16, 0x33, 0x55)      // kartu di atas latar
    val CYAN = Color.rgb(0x22, 0xB8, 0xD8)           // aksen utama
    val CYAN_DARK = Color.rgb(0x08, 0x91, 0xB2)
    val GOLD = Color.rgb(0xD4, 0xA0, 0x17)           // aksen emas
    val TEXT = Color.WHITE
    val TEXT_MUTED = Color.rgb(0x9F, 0xB3, 0xC8)
    val GREEN = Color.rgb(0x4A, 0xDE, 0x80)
    val RED = Color.rgb(0xF8, 0x71, 0x71)
    val GRAY_CHIP = Color.rgb(0x8A, 0x9B, 0xAD)

    fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    /** Latar sudut membulat sederhana. */
    fun rounded(color: Int, radiusDp: Float, strokeColor: Int? = null, strokeDp: Int = 1): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radiusDp
            if (strokeColor != null) setStroke(strokeDp, strokeColor)
        }

    /** Tombol aksi utama (emas, teks navy). */
    fun primaryButton(ctx: Context, text: String): Button = Button(ctx).apply {
        this.text = text
        setTextColor(NAVY_BG)
        textSize = 15f
        isAllCaps = false
        background = rounded(GOLD, 14f)
    }

    /** Tombol aksi sekunder (cyan gelap, teks putih). */
    fun secondaryButton(ctx: Context, text: String): Button = Button(ctx).apply {
        this.text = text
        setTextColor(Color.WHITE)
        textSize = 15f
        isAllCaps = false
        background = rounded(CYAN_DARK, 14f)
    }

    /** Tombol kecil untuk bilah alat (panel navy, teks putih). */
    fun toolbarButton(ctx: Context, text: String): Button = Button(ctx).apply {
        this.text = text
        setTextColor(Color.WHITE)
        textSize = 13f
        isAllCaps = false
        background = rounded(NAVY_CARD, 10f)
    }
}
