package app.cinqpyat

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Each language is its own poster series: French in cobalt, Russian in vermilion. */
data class Palette(
    val hue: Color, val onHue: Color, val pop: Color, val pop2: Color,
    val soft: Color, val ink: Color, val paper: Color, val card: Color, val dark: Boolean,
) {
    val quiet get() = ink.copy(alpha = 0.7f)
    val line get() = ink.copy(alpha = 0.14f)
    val right get() = if (dark) Color(0xFF7FDCA8) else Color(0xFF146C43)
    val rightSoft get() = if (dark) Color(0xFF12402B) else Color(0xFFD3F3E1)
    val wrongSoft get() = if (dark) Color(0xFF4A3508) else Color(0xFFFFEBC2)
}

val DeepInk = Color(0xFF12183A)

fun palette(lang: Lang, dark: Boolean) = when (lang) {
    Lang.FR -> if (dark) Palette(Color(0xFF3F55DB), Color.White, Color(0xFFFFC93C), Color(0xFFFF8E7A), Color(0xFF1F2A5C), Color(0xFFE9EDFF), Color(0xFF0D1126), Color(0xFF171D3D), true)
    else Palette(Color(0xFF2B3FBF), Color.White, Color(0xFFFFC93C), Color(0xFFFF8E7A), Color(0xFFDDE4FF), DeepInk, Color(0xFFF5F7FF), Color.White, false)
    Lang.RU -> if (dark) Palette(Color(0xFFC23A28), Color.White, Color(0xFFF9B934), Color(0xFF63CDBD), Color(0xFF4B231C), Color(0xFFFFECE7), Color(0xFF1B0E0C), Color(0xFF2C1714), true)
    else Palette(Color(0xFFC8321F), Color.White, Color(0xFFF9B934), Color(0xFF63CDBD), Color(0xFFFFE0D9), Color(0xFF2B100C), Color(0xFFFFF7F5), Color.White, false)
}

val LocalPalette = staticCompositionLocalOf { palette(Lang.FR, false) }

@OptIn(ExperimentalTextApi::class)
private fun family(res: Int) = FontFamily(
    listOf(400, 500, 600, 700, 800).map { w ->
        Font(res, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
    },
)

/** Literata speaks the language being learned; Onest speaks for the app. */
val Voice = family(R.font.literata)
val Plain = family(R.font.onest)

object Type {
    val giant = TextStyle(fontFamily = Voice, fontWeight = FontWeight.Bold, fontSize = 38.sp, lineHeight = 48.sp)
    val phrase = TextStyle(fontFamily = Voice, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, lineHeight = 38.sp)
    val line = TextStyle(fontFamily = Voice, fontWeight = FontWeight.Medium, fontSize = 18.sp, lineHeight = 26.sp)
    val title = TextStyle(fontFamily = Plain, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp)
    val head = TextStyle(fontFamily = Plain, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp)
    val body = TextStyle(fontFamily = Plain, fontWeight = FontWeight.Normal, fontSize = 17.sp, lineHeight = 26.sp)
    val strong = TextStyle(fontFamily = Plain, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 24.sp)
    val small = TextStyle(fontFamily = Plain, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp)
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val p = palette(Lang.FR, isSystemInDarkTheme())
    MaterialTheme(
        colorScheme = if (p.dark) darkColorScheme(primary = Color(0xFFB9C4FF), surface = p.card, background = p.paper)
        else lightColorScheme(primary = p.hue, surface = p.card, background = p.paper),
        content = content,
    )
}

/** The marked part sits on a block of colour, so the eye finds what changed. */
fun Rich.styled(p: Palette, marks: Boolean) = buildAnnotatedString {
    parts.forEach { part ->
        val t = part.text.shown(marks)
        if (part.marked) withStyle(SpanStyle(background = p.pop, color = DeepInk)) { append(t) } else append(t)
    }
}

enum class Glyph { CLOSE, BACK, SOUND, MIC, CHECK, CROSS, DELETE, SHIFT, STOP }

@Composable
fun Icon(glyph: Glyph, color: Color, size: Dp = 24.dp) = Canvas(Modifier.size(size)) {
    val u = this.size.width / 24f
    val stroke = Stroke(2.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun path(vararg v: Float) = Path().apply {
        moveTo(v[0] * u, v[1] * u)
        for (i in 2 until v.size step 2) lineTo(v[i] * u, v[i + 1] * u)
    }
    fun line(vararg v: Float) = drawPath(path(*v), color, style = stroke)
    when (glyph) {
        Glyph.CLOSE, Glyph.CROSS -> { line(6f, 6f, 18f, 18f); line(18f, 6f, 6f, 18f) }
        Glyph.BACK -> line(14f, 5f, 7f, 12f, 14f, 19f)
        Glyph.CHECK -> line(5f, 13f, 10f, 18f, 19f, 7f)
        Glyph.SOUND -> {
            drawPath(path(4f, 9f, 8f, 9f, 13f, 5f, 13f, 19f, 8f, 15f, 4f, 15f).apply { close() }, color)
            drawArc(color, -45f, 90f, false, Offset(11f * u, 8f * u), Size(6f * u, 8f * u), style = stroke)
            drawArc(color, -50f, 100f, false, Offset(11f * u, 5f * u), Size(10f * u, 14f * u), style = stroke)
        }
        Glyph.MIC -> {
            drawRoundRect(color, Offset(9f * u, 3f * u), Size(6f * u, 11f * u), androidx.compose.ui.geometry.CornerRadius(3f * u))
            drawArc(color, 0f, 180f, false, Offset(6f * u, 6f * u), Size(12f * u, 11f * u), style = stroke)
            line(12f, 17f, 12f, 21f)
        }
        Glyph.DELETE -> { line(9f, 6f, 21f, 6f, 21f, 18f, 9f, 18f, 3f, 12f, 9f, 6f); line(12f, 9.5f, 17f, 14.5f); line(17f, 9.5f, 12f, 14.5f) }
        Glyph.SHIFT -> line(12f, 5f, 5f, 12f, 9f, 12f, 9f, 18f, 15f, 18f, 15f, 12f, 19f, 12f, 12f, 5f)
        Glyph.STOP -> drawRoundRect(color, Offset(7f * u, 7f * u), Size(10f * u, 10f * u), androidx.compose.ui.geometry.CornerRadius(2f * u))
    }
}

@Composable
fun RoundButton(glyph: Glyph, label: String, back: Color, front: Color, size: Dp = 48.dp, onClick: () -> Unit) = Box(
    Modifier.size(size).clip(CircleShape).background(back).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label },
    Alignment.Center,
) { Icon(glyph, front, size * 0.5f) }

@Composable
fun BigButton(
    text: String, modifier: Modifier = Modifier, back: Color = LocalPalette.current.hue,
    front: Color = LocalPalette.current.onHue, enabled: Boolean = true, onClick: () -> Unit,
) = Box(
    modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp).clip(RoundedCornerShape(18.dp))
        .background(if (enabled) back else back.copy(alpha = 0.35f))
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
    Alignment.Center,
) { Text(text, style = Type.strong, color = front, textAlign = TextAlign.Center) }

@Composable
fun QuietButton(text: String, modifier: Modifier = Modifier, color: Color = LocalPalette.current.quiet, onClick: () -> Unit) = Box(
    modifier.defaultMinSize(minHeight = 48.dp).clip(RoundedCornerShape(14.dp))
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
    Alignment.Center,
) { Text(text, style = Type.small, color = color, textAlign = TextAlign.Center) }
