package com.faracreative.workvault.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

data class WvColors(
    val id: String, val name: String, val desc: String, val dark: Boolean,
    val bg: Color, val s1: Color, val card: Color, val card2: Color, val inp: Color,
    val bd: Color, val bd2: Color, val tx: Color, val mu: Color, val di: Color,
    val pr: Color, val pu: Color, val ok: Color, val wa: Color, val er: Color,
    val onpr: Color, val onwa: Color, val hl: Color, val overlay: Color,
    val gradA: Color, val gradB: Color,
    val cBaru: Color, val cProses: Color, val cSelesai: Color,
    val tInaproc: Color, val tMaps: Color, val tWeb: Color, val tPdf: Color, val tXlsx: Color, val tOcr: Color,
    val folders: List<Color>,
) {
    val prbg get() = pr.copy(alpha = if (dark) .16f else .11f)
    val okbg get() = ok.copy(alpha = if (dark) .16f else .12f)
    val wabg get() = wa.copy(alpha = if (dark) .16f else .15f)
    val erbg get() = er.copy(alpha = if (dark) .16f else .10f)
    val soft get() = if (dark) Color.White.copy(alpha = .05f) else tx.copy(alpha = .055f)
    val soft2 get() = if (dark) Color.White.copy(alpha = .09f) else tx.copy(alpha = .09f)
    val grad get() = Brush.linearGradient(listOf(gradA, gradB))
    /** Kilau lembut untuk kartu utama (hero): dari warna aksen ke aksen kedua, sangat tipis. */
    val sheen get() = Brush.linearGradient(listOf(pr.copy(alpha = if (dark) .20f else .10f), pu.copy(alpha = if (dark) .10f else .07f)))
    /** Aksen emas/kedua untuk sentuhan premium (garis tipis, ikon kecil). */
    val gold get() = pu
    val shadow get() = !dark
}

private fun c(v: Long) = Color(0xFF000000 or v)

private val lightTypes = listOf(c(0x0369a1), c(0x15803d), c(0x6d28d9), c(0xbe185d), c(0x4d7c0f), c(0xc2410c))
private val lightFolders = listOf(c(0x0369a1), c(0x6d28d9), c(0x15803d), c(0xbe185d), c(0xc2410c), c(0x4d7c0f), c(0x0e7490))

private fun light(id: String, name: String, desc: String, bg: Long, s1: Long, card2: Long, inp: Long, bd: Long, bd2: Long, tx: Long, mu: Long, di: Long, pr: Long, pu: Long, ok: Long, ga: Long, gb: Long, ov: Long) =
    WvColors(id, name, desc, false, c(bg), c(s1), c(s1), c(card2), c(inp), c(bd), c(bd2), c(tx), c(mu), c(di), c(pr), c(pu), c(ok), c(0xb45309), c(0xb91c1c),
        Color.White, Color.White, c(0xfde68a), Color(ov), c(ga), c(gb), c(0x0369a1), c(0xb45309), c(0x15803d),
        lightTypes[0], lightTypes[1], lightTypes[2], lightTypes[3], lightTypes[4], lightTypes[5], lightFolders)

/**
 * Tema gelap dirancang mengikuti praktik layar gelap yang nyaman:
 * - permukaan berlapis (bg < sheet < kartu < kartu aktif), bukan satu warna hitam datar;
 * - teks putih-keabuan (bukan #FFF) agar tidak menyilaukan, kontras tetap >= 7:1;
 * - aksen pastel desaturasi, bukan neon, supaya tidak melelahkan mata;
 * - warna jenis/status ikut dilembutkan.
 */
private fun dark(
    id: String, name: String, desc: String,
    bg: Long, s1: Long, card: Long, card2: Long, inp: Long, bd: Long, bd2: Long, tx: Long, mu: Long, di: Long,
    pr: Long, pu: Long, ok: Long, wa: Long, er: Long, onpr: Long, hl: Long, ov: Long, ga: Long, gb: Long,
    baru: Long, types: List<Long>, folders: List<Long>,
) = WvColors(id, name, desc, true, c(bg), c(s1), c(card), c(card2), c(inp), c(bd), c(bd2), c(tx), c(mu), c(di),
    c(pr), c(pu), c(ok), c(wa), c(er), c(onpr), c(0x1a1300), c(hl), Color(ov), c(ga), c(gb),
    c(baru), c(wa), c(ok), c(types[0]), c(types[1]), c(types[2]), c(types[3]), c(types[4]), c(types[5]), folders.map { c(it) })

val WvThemes: List<WvColors> = listOf(
    // Premium (bawaan sejak 1.15): gading hangat + zamrud tua + aksen emas sampanye. Tenang, berkelas, kontras teks >= 7:1.
    light("zamrud", "Zamrud Emas", "Premium terang: gading, zamrud, emas", 0xF5F2EA, 0xFFFFFF, 0xEEE8DA, 0xFBF9F4, 0xE7E0CF, 0xD4C9AE, 0x13221B, 0x4F5E56, 0x8A928C, 0x0E5A43, 0x9A7A2C, 0x13794F, 0x0E5A43, 0x22906B, 0x73101A14),
    // Premium gelap: hitam obsidian berlapis, teks gading, aksen emas sampanye.
    dark("obsidian", "Obsidian", "Premium gelap: hitam, gading, emas",
        0x0E0F12, 0x15171B, 0x1B1E23, 0x24282E, 0x0B0C0E, 0x2A2E35, 0x3B4049, 0xECE8E1, 0xA9A398, 0x787268,
        0xD9B46A, 0x9CC9B4, 0x7FD1A8, 0xE9B44C, 0xF08A7E, 0x1A1406, 0xF2D58E, 0xCC000000, 0xE7C67D, 0xB8893A,
        0x8DB7E8, listOf(0x8DB7E8, 0x7FD1A8, 0xC3B1F0, 0xF0A3BC, 0xB9D98F, 0xF0B27A),
        listOf(0xD9B46A, 0x8DB7E8, 0x7FD1A8, 0xC3B1F0, 0xF0A3BC, 0xF0B27A, 0x78CFCB)),
    // Terang: latar bernuansa lembut, kartu putih bersih, aksen lebih hidup (gradasi cerah) tetapi teks tetap kontras (>= 4,5:1).
    light("segar", "Segar", "Terang, hijau zamrud", 0xEBF6EF, 0xFFFFFF, 0xDDF0E4, 0xF3FAF5, 0xD3E8DA, 0xB4D6C0, 0x0F2A1D, 0x426552, 0x7C9A89, 0x0B8A4E, 0x0E8F8A, 0x0B8A4E, 0x16B36B, 0x0AA3A3, 0x730C2818),
    light("langit", "Langit", "Terang, biru cerah", 0xEEF4FF, 0xFFFFFF, 0xE1ECFD, 0xF5F8FF, 0xD6E3F8, 0xB7CBEE, 0x0E2038, 0x445D80, 0x7B91B0, 0x1D5FD8, 0x5B4FD6, 0x0B7A55, 0x3B82F6, 0x6366F1, 0x730A1E32),
    light("lavender", "Lavender", "Terang, ungu lembut", 0xF5F2FF, 0xFFFFFF, 0xEAE4FD, 0xF9F7FF, 0xE0D9F7, 0xC7BBEE, 0x1E1636, 0x5A4F7F, 0x8E85AD, 0x6D3FE0, 0xC026D3, 0x0F8F5B, 0x8B5CF6, 0xEC4899, 0x73201040),
    light("kertas", "Kertas", "Krem hangat, jingga", 0xFFF6EA, 0xFFFDF9, 0xFBE9D2, 0xFFF9F1, 0xF1DFC7, 0xE0C7A3, 0x2E2013, 0x6F5640, 0x9C846B, 0xC2410C, 0xB45309, 0x15803D, 0xF97316, 0xE11D48, 0x73321E05),
    // Arang: abu-arang netral ala editor kode modern, aksen hijau lembut. Paling netral dan teduh.
    dark("arang", "Arang", "Gelap netral, aksen hijau lembut",
        0x14171B, 0x1B1F24, 0x22272D, 0x2C323A, 0x101316, 0x30363D, 0x434B54, 0xE6EDF3, 0xA2ACB8, 0x717B87,
        0x62DDA0, 0x8FB8DE, 0x62DDA0, 0xE3B341, 0xF47067, 0x08201A, 0xF2CC60, 0xB30B0D10, 0x62DDA0, 0x45BFD0,
        0x6CB6FF, listOf(0x6CB6FF, 0x6FCF97, 0xB6A6F5, 0xF592B1, 0xA9D88C, 0xF0A768),
        listOf(0x6CB6FF, 0xB6A6F5, 0x6FCF97, 0xF592B1, 0xF0A768, 0xA9D88C, 0x5FCFD6)),
    // Mocha: ungu-kebiruan hangat (terinspirasi palet Catppuccin Mocha), aksen biru pastel.
    dark("mocha", "Mocha", "Gelap hangat, aksen biru pastel",
        0x1E1E2E, 0x262637, 0x2D2E42, 0x383A52, 0x181825, 0x3A3C54, 0x4C4F69, 0xCDD6F4, 0xA6ADC8, 0x7F849C,
        0x89B4FA, 0xCBA6F7, 0xA6E3A1, 0xF9E2AF, 0xF38BA8, 0x11111B, 0xF9E2AF, 0xB3111121, 0x89B4FA, 0x74C7EC,
        0x89B4FA, listOf(0x89B4FA, 0xA6E3A1, 0xCBA6F7, 0xF5C2E7, 0x94E2D5, 0xFAB387),
        listOf(0x89B4FA, 0xCBA6F7, 0xA6E3A1, 0xF5C2E7, 0xFAB387, 0x94E2D5, 0xF9E2AF)),
    // Hitam: hitam pekat untuk layar OLED (piksel mati = hemat baterai), kartu abu sangat gelap.
    dark("hitam", "Hitam", "Hitam pekat OLED, hemat baterai",
        0x000000, 0x101012, 0x161618, 0x202024, 0x0A0A0B, 0x26262B, 0x36363D, 0xEDEDEF, 0xA1A1AA, 0x71717A,
        0x5ED3A1, 0x7DD3FC, 0x5ED3A1, 0xF2C14E, 0xF08080, 0x04140D, 0xF2C14E, 0xCC000000, 0x5ED3A1, 0x4CC3C9,
        0x7DD3FC, listOf(0x7DD3FC, 0x5ED3A1, 0xC4B5FD, 0xF9A8D4, 0xBEF264, 0xFDBA74),
        listOf(0x7DD3FC, 0xC4B5FD, 0x5ED3A1, 0xF9A8D4, 0xFDBA74, 0xBEF264, 0x67E8F9)),
)

/** Id tema lama dipetakan ke padanan baru supaya pilihan pengguna tidak hilang. */
private val OLD_IDS = mapOf("malam" to "arang", "hutan" to "arang", "senja" to "mocha")

fun resolveTheme(id: String, systemDark: Boolean): WvColors {
    val target = when (val k = OLD_IDS[id] ?: id) { "auto" -> if (systemDark) "obsidian" else "zamrud"; else -> k }
    return WvThemes.firstOrNull { it.id == target } ?: WvThemes[0]
}

val LocalWv = staticCompositionLocalOf { WvThemes[0] }
val Wv: WvColors @Composable get() = LocalWv.current

@Composable
fun WvTheme(themeId: String, fontScale: Float, content: @Composable () -> Unit) {
    val colors = resolveTheme(themeId, isSystemInDarkTheme())
    val scheme = if (colors.dark) darkColorScheme(primary = colors.pr, onPrimary = colors.onpr, background = colors.bg, surface = colors.s1, onSurface = colors.tx, onBackground = colors.tx, surfaceVariant = colors.card, outline = colors.bd2, error = colors.er)
    else lightColorScheme(primary = colors.pr, onPrimary = colors.onpr, background = colors.bg, surface = colors.s1, onSurface = colors.tx, onBackground = colors.tx, surfaceVariant = colors.card, outline = colors.bd2, error = colors.er)
    val d = LocalDensity.current
    CompositionLocalProvider(LocalWv provides colors, LocalDensity provides Density(d.density, fontScale = d.fontScale * fontScale)) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
