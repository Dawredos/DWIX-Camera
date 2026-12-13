package com.dwixlabs.camera.core.design.cute

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * Palet "Soft Candy Camera": blush / baby pink / lilac / peach lembut,
 * dengan aksen hot pink + coral + kuning sparkle untuk elemen aktif.
 */
object CuteColors {
    // Latar (soft)
    val BlushTop = Color(0xFFFFF3F7)
    val BlushMid = Color(0xFFFFE6EE)
    val PeachGlow = Color(0xFFFFE9DE)
    val LilacMist = Color(0xFFF1E8FF)
    val Cream = Color(0xFFFFF8F3)

    // Pink & lilac
    val BabyPink = Color(0xFFFFC9DA)
    val SoftPink = Color(0xFFFFB3CB)
    val Lilac = Color(0xFFC9B6FF)
    val LilacDeep = Color(0xFF9B6BFF)

    // Aksen mencolok (tombol utama / state aktif)
    val HotPink = Color(0xFFFF4F8B)
    val Coral = Color(0xFFFF8A6B)
    val SparkleYellow = Color(0xFFFFD84D)

    // Teks & ikon di atas kaca terang (kontras aman di atas preview kamera)
    val Berry = Color(0xFF7A2E55)
    val BerryMuted = Color(0xFFA8708F)

    // Kaca
    val GlassPink = Color(0xFFFFEAF1)
}

object CuteBrushes {
    /** Latar layar kamera. */
    val Screen: Brush = Brush.verticalGradient(
        listOf(CuteColors.BlushTop, CuteColors.BlushMid, CuteColors.LilacMist),
    )

    /** Tombol / state aktif (coral -> hot pink), senada gradient ikon aplikasi. */
    val Candy: Brush = Brush.linearGradient(listOf(CuteColors.Coral, CuteColors.HotPink))

    /** Aksen dreamy (hot pink -> lilac). */
    val Dreamy: Brush = Brush.linearGradient(listOf(CuteColors.HotPink, CuteColors.LilacDeep))

    /** Tepi kaca: kilau putih di sudut, semburat lilac di tengah (specular rim). */
    val GlassRim: Brush = Brush.linearGradient(
        listOf(
            Color.White.copy(alpha = 0.95f),
            Color.White.copy(alpha = 0.25f),
            CuteColors.Lilac.copy(alpha = 0.55f),
            Color.White.copy(alpha = 0.80f),
        ),
    )
}
