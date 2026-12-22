package com.faracreative.workvault.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.faracreative.workvault.data.PricePoint
import com.faracreative.workvault.util.Fmt

@Composable
fun T(text: String, size: Number = 14, weight: FontWeight = FontWeight.Normal, color: Color = Wv.tx, modifier: Modifier = Modifier, align: TextAlign? = null, maxLines: Int = Int.MAX_VALUE, lineHeight: Int = 0) {
    Text(text, modifier, color = color, fontSize = size.toFloat().sp, fontWeight = weight, textAlign = align, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
        lineHeight = if (lineHeight > 0) lineHeight.sp else (size.toFloat() * 1.4f).sp)
}

val Bold = FontWeight.Bold
val Semi = FontWeight.SemiBold

@Composable
fun Chip(label: String, on: Boolean, count: Int? = null, icon: String? = null, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    val w = Wv
    val bg = if (on) w.prbg else w.s1
    val fg = if (on) w.pr else w.mu
    @OptIn(ExperimentalFoundationApi::class)
    Row(
        Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(bg).border(1.dp, if (on) w.pr else w.bd, RoundedCornerShape(18.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLong).padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) Ic(icon, fg, 15.dp)
        T(label, 13, Bold, fg, maxLines = 1)
        if (count != null) Box(Modifier.clip(CircleShape).background(if (on) w.pr else w.soft2).padding(horizontal = 7.dp, vertical = 1.dp)) { T(count.toString(), 11, Bold, if (on) w.onpr else w.mu) }
    }
}

enum class BtnKind { Pri, Normal, Danger, Ghost }

@Composable
fun Btn(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, kind: BtnKind = BtnKind.Normal, icon: String? = null, small: Boolean = false, enabled: Boolean = true) {
    val w = Wv
    val shape = RoundedCornerShape(12.dp)
    val (fg, border) = when (kind) {
        BtnKind.Pri -> w.onpr to null
        BtnKind.Danger -> w.er to w.er.copy(alpha = .35f)
        BtnKind.Ghost -> w.mu to null
        BtnKind.Normal -> w.tx to w.bd2
    }
    var m = modifier.height(if (small) 42.dp else 46.dp).clip(shape)
    m = when (kind) {
        BtnKind.Pri -> m.background(w.grad)
        BtnKind.Danger -> m.background(w.erbg)
        BtnKind.Ghost -> m
        BtnKind.Normal -> m.background(w.card2)
    }
    if (border != null) m = m.border(1.dp, border, shape)
    Row(m.clickable(enabled = enabled, onClick = onClick).padding(horizontal = 14.dp), Arrangement.Center, Alignment.CenterVertically) {
        val a = if (enabled) 1f else .45f
        if (icon != null) { Ic(icon, fg.copy(alpha = a), 18.dp); Spacer(Modifier.width(7.dp)) }
        T(text, if (small) 13 else 14, Bold, fg.copy(alpha = a), maxLines = 1)
    }
}

@Composable
fun IconBtn(icon: String, onClick: () -> Unit, tint: Color = Wv.mu, bg: Color? = null, size: Dp = 44.dp, iconSize: Dp = 22.dp, desc: String? = null) {
    // Tombol ikon selalu punya nama untuk pembaca layar (TalkBack), supaya tidak dibacakan sebagai "tombol" saja.
    val label = desc ?: ICON_LABELS[icon] ?: icon
    Box(Modifier.size(size).clip(RoundedCornerShape(13.dp)).then(if (bg != null) Modifier.background(bg) else Modifier).clickable(onClick = onClick)
        .semantics { contentDescription = label }, Alignment.Center) { Ic(icon, tint, iconSize) }
}

private val ICON_LABELS = mapOf(
    "x" to "Tutup atau hapus", "back" to "Kembali", "bell" to "Pengingat", "gear" to "Pengaturan", "edit" to "Ubah nama", "trash" to "Hapus",
    "download" to "Ekspor", "open" to "Buka di aplikasi lain", "star" to "Sematkan", "more" to "Pilihan lain", "search" to "Cari",
)

@Composable
fun Badge(text: String, color: Color, bg: Color = color.copy(alpha = .15f)) {
    Box(Modifier.clip(CircleShape).background(bg).padding(horizontal = 9.dp, vertical = 2.dp)) { T(text, 11, Bold, color) }
}

@Composable
fun Switch(on: Boolean) {
    val w = Wv
    Box(Modifier.width(48.dp).height(28.dp).clip(CircleShape).background(if (on) w.ok else w.bd2)) {
        Box(Modifier.align(if (on) Alignment.CenterEnd else Alignment.CenterStart).padding(3.dp).size(22.dp).clip(CircleShape).background(Color.White))
    }
}

@Composable
fun Seg(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit, colors: Map<String, Color> = emptyMap()) {
    val w = Wv
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(w.inp).border(1.dp, w.bd, RoundedCornerShape(13.dp)).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { (k, l) ->
            val on = k == selected; val c = colors[k] ?: w.pr
            Box(Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(10.dp)).background(if (on) c.copy(alpha = .16f) else Color.Transparent).clickable { onSelect(k) }, Alignment.Center) {
                T(l, 13, Bold, if (on) c else w.mu, maxLines = 1)
            }
        }
    }
}

@Composable
fun Box2(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val w = Wv
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(w.inp).border(1.dp, w.bd, RoundedCornerShape(14.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp), content = content)
}

@Composable
fun Note(text: String, warn: Boolean = false) {
    val w = Wv
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (warn) w.wabg else w.okbg).padding(12.dp)) { T(text, 13, color = w.mu, lineHeight = 19) }
}

@Composable
fun Hint(text: String) {
    val w = Wv
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(w.inp).border(1.dp, w.bd, RoundedCornerShape(14.dp)).padding(12.dp)) { T(text, 13, color = w.mu, lineHeight = 19) }
}

@Composable
fun KV(k: String, v: String, vColor: Color = Wv.tx, bold: Boolean = false) {
    // nilai panjang (link, nama, alamat): label di atas, nilai selebar kotak rata kiri, supaya tidak terpotong-potong di kanan
    if (v.length > 24 || v.contains('\n')) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            T(k, 12.5, color = Wv.mu)
            T(v, 13.5, if (bold) Bold else Semi, vColor, lineHeight = 19)
        }
        return
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Top) {
        T(k, 13, color = Wv.mu, modifier = Modifier.width(130.dp))
        T(v, 13, if (bold) Bold else Semi, vColor, modifier = Modifier.weight(1f), align = TextAlign.End)
    }
}

@Composable
fun SectionLabel(text: String) { T(text.uppercase(), 12, Bold, Wv.di, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp, start = 2.dp)) }

@Composable
fun ListRow(icon: String, title: String, sub: String, onClick: () -> Unit, right: @Composable (() -> Unit)? = null) {
    val w = Wv
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(w.card).border(1.dp, w.bd, RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(12.dp).heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(w.prbg), Alignment.Center) { Ic(icon, w.pr, 20.dp) }
        Column(Modifier.weight(1f)) { T(title, 14, Bold); if (sub.isNotBlank()) T(sub, 12, color = w.mu, lineHeight = 16) }
        if (right != null) right() else Ic("chev", w.di, 18.dp)
    }
}

@Composable
fun SheetFrame(title: String, onClose: () -> Unit, onBack: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (onBack != null) CircleBtn("back", onBack)
            T(title, 17, Bold, modifier = Modifier.weight(1f))
            CircleBtn("x", onClose)
        }
        content()
    }
}

@Composable
fun CircleBtn(icon: String, onClick: () -> Unit) {
    val w = Wv
    Box(Modifier.size(42.dp).clip(CircleShape).background(w.card).border(1.dp, w.bd, CircleShape).clickable(onClick = onClick), Alignment.Center) { Ic(icon, w.mu, 19.dp) }
}

@Composable
fun Field(label: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { T(label, 13, Semi, Wv.mu); content() }
}

@Composable
fun HScroll(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

/** Grafik mini riwayat harga. */
@Composable
fun Spark(points: List<PricePoint>) {
    if (points.size < 2) return
    val w = Wv
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Canvas(Modifier.fillMaxWidth().height(56.dp)) {
            val vs = points.map { it.total.toFloat() }; val mn = vs.min(); val mx = vs.max(); val r = (mx - mn).takeIf { it > 0f } ?: 1f
            val pts = vs.mapIndexed { i, v -> Offset(8f + i * (size.width - 16f) / (vs.size - 1), size.height - 10f - ((v - mn) / r) * (size.height - 22f)) }
            val p = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
            drawPath(p, w.pr, style = Stroke(width = 5f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            pts.forEachIndexed { i, o -> drawCircle(if (i == pts.lastIndex) w.ok else w.pr, if (i == pts.lastIndex) 11f else 7f, o) }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            val show = if (points.size > 4) listOf(points.first(), points[points.size / 2], points.last()) else points
            show.forEach { T(Fmt.date(it.at), 11, color = w.di) }
        }
    }
}

@Composable
fun cardBorder(): BorderStroke = BorderStroke(1.dp, Wv.bd)
