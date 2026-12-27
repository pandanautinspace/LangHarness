package app.cinqpyat

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/** Cut-paper pictures on a 100 by 100 sheet. Colours come from the language, so one scene suits both. */
private class Paper(private val d: DrawScope, val p: Palette, val t: Float) {
    val ink = DeepInk
    val white = Color.White
    val pale = Color.White.copy(alpha = 0.22f)
    /** A slow swing between -1 and 1; [phase] is in turns. */
    fun sway(phase: Float = 0f) = sin((t + phase) * 2 * PI).toFloat()
    fun box(x: Float, y: Float, w: Float, h: Float, c: Color, r: Float = 0f) = d.drawRoundRect(c, Offset(x, y), Size(w, h), CornerRadius(r))
    fun dot(x: Float, y: Float, r: Float, c: Color) = d.drawCircle(c, r, Offset(x, y))
    fun ring(x: Float, y: Float, r: Float, w: Float, c: Color) = d.drawCircle(c, r, Offset(x, y), style = Stroke(w))
    fun oval(x: Float, y: Float, w: Float, h: Float, c: Color) = d.drawOval(c, Offset(x, y), Size(w, h))
    /** Half or quarter discs, in degrees clockwise from three o'clock. */
    fun pie(x: Float, y: Float, r: Float, from: Float, sweep: Float, c: Color) = d.drawArc(c, from, sweep, true, Offset(x - r, y - r), Size(2 * r, 2 * r))
    fun arc(x: Float, y: Float, r: Float, from: Float, sweep: Float, w: Float, c: Color) =
        d.drawArc(c, from, sweep, false, Offset(x - r, y - r), Size(2 * r, 2 * r), style = Stroke(w, cap = StrokeCap.Round))
    fun shape(c: Color, vararg v: Float) = d.drawPath(Path().apply {
        moveTo(v[0], v[1]); for (i in 2 until v.size step 2) lineTo(v[i], v[i + 1]); close()
    }, c)
    fun line(x: Float, y: Float, x2: Float, y2: Float, w: Float, c: Color) = d.drawLine(c, Offset(x, y), Offset(x2, y2), w, StrokeCap.Round)
    fun turned(deg: Float, x: Float, y: Float, draw: Paper.() -> Unit) = d.rotate(deg, Offset(x, y)) { Paper(this, p, t).draw() }
    fun moved(x: Float, y: Float, draw: Paper.() -> Unit) = d.translate(x, y) { Paper(this, p, t).draw() }
}

@Composable
fun Picture(name: String, p: Palette, modifier: Modifier = Modifier) {
    val t by rememberInfiniteTransition(label = "picture").animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "t")
    Canvas(modifier) {
        val s = min(size.width, size.height) / 100f
        translate((size.width - 100 * s) / 2, (size.height - 100 * s) / 2) {
            scale(s, s, Offset.Zero) { (scenes[name] ?: scenes.getValue("moon"))(Paper(this, p, t)) }
        }
    }
}

val pictureNames get() = scenes.keys

private val scenes: Map<String, Paper.() -> Unit> = mapOf(
    "people" to {
        fun Paper.head(x: Float, skin: Color, hair: Color, coat: Color, face: Float) {
            pie(x, 98f, 25f, 180f, 180f, coat)
            box(x - 5f, 58f, 10f, 18f, skin)
            dot(x, 50f, 14f, skin)
            pie(x, 48f, 16f, 180f, 180f, hair)
            dot(x + 6f * face, 50f, 1.6f, ink)
            arc(x + 7f * face, 55f, 3.5f, if (face > 0) 60f else 60f, 60f, 1.4f, ink)
        }
        head(27f, p.pop2, ink, white, 1f)
        head(73f, p.pop, white, ink, -1f)
        moved(0f, sway() * 1.5f) { box(28f, 8f, 30f, 18f, white, 7f); shape(white, 34f, 24f, 32f, 32f, 43f, 24f); listOf(36f, 43f, 50f).forEach { dot(it, 17f, 1.9f, ink) } }
    },
    "cup" to {
        dot(50f, 50f, 42f, pale)
        oval(14f, 74f, 72f, 14f, white)
        ring(72f, 56f, 10f, 5f, white)
        shape(white, 26f, 40f, 72f, 40f, 66f, 74f, 60f, 80f, 38f, 80f, 32f, 74f)
        oval(26f, 34f, 46f, 12f, p.pop2)
        oval(30f, 36.5f, 38f, 7.5f, ink)
        for (i in 0..2) {
            fun wave(j: Int) = 38f + i * 11 + sin(j / 14f * 2 * PI + t * 4 * PI + i).toFloat() * 2.6f
            for (k in 0..13) line(wave(k), 29f - k * 1.5f, wave(k + 1), 27.5f - k * 1.5f, 2.2f, p.pop)
        }
        turned(-18f, 84f, 78f) { box(78f, 74f, 12f, 6f, p.pop, 1f) }
    },
    "type" to {
        box(8f, 14f, 38f, 38f, white, 3f); box(54f, 14f, 38f, 38f, p.pop, 3f); box(8f, 58f, 38f, 34f, p.pop2, 3f); box(54f, 58f, 38f, 34f, ink, 3f)
        // Я, Ж, Ф, И as plain shapes
        ring(24f, 28f, 6f, 4f, ink); line(32f, 21f, 32f, 45f, 4.5f, ink); line(26f, 35f, 20f, 45f, 4.5f, ink)
        line(73f, 21f, 73f, 45f, 4.5f, ink); line(62f, 21f, 84f, 45f, 4.5f, ink); line(84f, 21f, 62f, 45f, 4.5f, ink)
        line(27f, 64f, 27f, 87f, 4.5f, ink); ring(27f, 75f, 8f, 4f, ink)
        line(64f, 65f, 64f, 86f, 4.5f, white); line(82f, 65f, 82f, 86f, 4.5f, white); line(64f, 86f, 82f, 65f, 4.5f, white)
    },
    "house" to {
        dot(80f, 20f, 9f + sway() * 0.5f, p.pop)
        box(64f, 26f, 8f, 18f, ink)
        shape(white, 20f, 48f, 80f, 48f, 80f, 90f, 20f, 90f)
        shape(p.pop2, 12f, 50f, 50f, 18f, 88f, 50f)
        box(43f, 64f, 14f, 26f, ink, 1f); dot(54f, 78f, 1.2f, p.pop)
        for (x in listOf(26f, 62f)) { box(x, 58f, 12f, 12f, p.pop); line(x + 6, 58f, x + 6, 70f, 1.2f, ink); line(x, 64f, x + 12, 64f, 1.2f, ink) }
        box(4f, 90f, 92f, 3f, ink, 1f)
    },
    "signpost" to {
        dot(50f, 46f, 40f, pale)
        box(47f, 12f, 6f, 80f, ink, 2f)
        shape(white, 30f, 20f, 76f, 20f, 88f, 28.5f, 76f, 37f, 30f, 37f)
        shape(p.pop, 70f, 42f, 24f, 42f, 12f, 50.5f, 24f, 59f, 70f, 59f)
        turned(sway() * 2f, 50f, 72f) { shape(p.pop2, 36f, 64f, 68f, 64f, 78f, 71.5f, 68f, 79f, 36f, 79f) }
        line(37f, 28.5f, 66f, 28.5f, 2.4f, ink); line(32f, 50.5f, 62f, 50.5f, 2.4f, ink); line(43f, 71.5f, 62f, 71.5f, 2.4f, ink)
        oval(30f, 89f, 40f, 6f, ink)
    },
    "clock" to {
        dot(50f, 50f, 40f, white); ring(50f, 50f, 40f, 5f, ink)
        pie(50f, 50f, 34f, -90f, 30f, p.pop)
        for (i in 0 until 12) turned(i * 30f, 50f, 50f) { line(50f, 17f, 50f, if (i % 3 == 0) 24f else 20f, 2f, ink) }
        line(50f, 50f, 50f, 24f, 3.4f, ink); turned(t * 360f, 50f, 50f) { line(50f, 50f, 50f, 20f, 1.4f, p.hue) }
        turned(30f, 50f, 50f) { line(50f, 50f, 50f, 32f, 4.5f, ink) }
        dot(50f, 50f, 4f, p.pop2)
    },
    "market" to {
        for (i in 0..5) shape(if (i % 2 == 0) white else p.pop, 14f + i * 12, 18f, 26f + i * 12, 18f, 26f + i * 12 + (i - 2f) * 1.5f, 38f, 14f + i * 12 + (i - 3f) * 1.5f, 38f)
        for (i in 0..5) pie(15.5f + i * 13.8f, 38f, 6.9f, 0f, 180f, if (i % 2 == 0) white else p.pop)
        box(14f, 38f, 3f, 50f, ink); box(83f, 38f, 3f, 50f, ink)
        for (i in 0..5) dot(24f + i * 10.5f, 62f, 6f, if (i % 3 == 1) p.pop else p.pop2)
        for (i in 0..4) dot(29f + i * 10.5f, 55f, 6f, if (i % 2 == 0) p.pop else white)
        box(10f, 64f, 80f, 26f, ink, 2f)
        for (i in 0..4) line(18f + i * 16, 68f, 18f + i * 16, 86f, 1.6f, white.copy(alpha = 0.4f))
    },
    "book" to {
        dot(50f, 40f, 34f, pale)
        shape(ink, 6f, 34f, 50f, 42f, 94f, 34f, 94f, 84f, 50f, 92f, 6f, 84f)
        shape(white, 10f, 30f, 50f, 40f, 50f, 88f, 10f, 78f); shape(p.pop, 90f, 30f, 50f, 40f, 50f, 88f, 90f, 78f)
        for (i in 0..3) { line(17f, 42f + i * 9, 43f, 48f + i * 9, 1.8f, ink); line(83f, 42f + i * 9, if (i == 3) 70f else 57f, if (i == 3) 72f else 48f + i * 9, 1.8f, ink) }
        shape(p.pop2, 60f, 37.5f, 68f, 35.5f, 68f, 14f + sway() * 2, 64f, 19f + sway() * 2, 60f, 14f + sway() * 2)
    },
    "window" to {
        box(16f, 8f, 68f, 78f, white, 2f); box(22f, 14f, 56f, 66f, ink)
        dot(64f, 30f, 9f, p.pop)
        for (i in 0..8) { val x = 25f + (i * 23) % 50; val y = 16f + ((t * 3 + i * 0.37f) % 1f) * 54; line(x, y, x - 2.5f, y + 8, 1.4f, p.pop2) }
        box(48f, 14f, 4f, 66f, white); box(22f, 44f, 56f, 4f, white)
        box(10f, 86f, 80f, 6f, white, 1f)
        shape(p.pop2, 26f, 72f, 40f, 72f, 38f, 86f, 28f, 86f); oval(24f, 56f, 8f, 17f, p.pop); oval(33f, 54f, 8f, 19f, p.pop)
    },
    "gift" to {
        dot(50f, 56f, 40f, pale)
        box(20f, 46f, 60f, 44f, white, 2f); box(15f, 34f, 70f, 15f, p.pop, 2f)
        box(44f, 34f, 12f, 56f, p.pop2)
        turned(-24f + sway() * 3, 50f, 34f) { oval(30f, 16f, 18f, 18f, p.pop2); oval(35f, 21f, 9f, 8f, p.hue) }
        turned(24f - sway() * 3, 50f, 34f) { oval(52f, 16f, 18f, 18f, p.pop2); oval(56f, 21f, 9f, 8f, p.hue) }
        dot(50f, 33f, 5f, ink)
    },
    "train" to {
        for (i in 0..5) box(((i * 24 - t * 48) % 144 + 144) % 144 - 24, 84f, 14f, 4f, ink, 1f)
        box(0f, 88f, 100f, 2.5f, white)
        box(22f, 14f, 56f, 64f, white, 14f); box(22f, 52f, 56f, 26f, p.pop, 8f); box(22f, 50f, 56f, 12f, p.pop)
        box(28f, 24f, 44f, 24f, ink, 6f); shape(white.copy(alpha = 0.25f), 34f, 48f, 48f, 24f, 56f, 24f, 42f, 48f)
        dot(33f, 66f, 4.5f, white); dot(67f, 66f, 4.5f, white); box(43f, 17f, 14f, 4f, p.pop2, 2f)
        shape(ink, 30f, 78f, 38f, 78f, 32f, 88f, 24f, 88f); shape(ink, 62f, 78f, 70f, 78f, 76f, 88f, 68f, 88f)
    },
    "scales" to {
        val a = sway() * 7
        box(47f, 18f, 6f, 68f, ink, 2f); box(28f, 84f, 44f, 7f, ink, 3f)
        turned(a, 50f, 24f) { line(14f, 24f, 86f, 24f, 4f, white) }
        val dy = a * 0.63f
        for ((x, y, c) in listOf(Triple(14f, 24f - dy, p.pop), Triple(86f, 24f + dy, p.pop2))) {
            line(x, y, x - 11, y + 32, 1.4f, white); line(x, y, x + 11, y + 32, 1.4f, white); pie(x, y + 32, 13f, 0f, 180f, white); pie(x, y + 32, 8f, 180f, 180f, c)
        }
        dot(50f, 22f, 6f, p.pop)
    },
    "heart" to {
        val r = 1f + 0.03f * sway(t * 4)
        dot(50f, 50f, 42f * r, pale)
        dot(35f, 40f, 17f * r, p.pop2); dot(65f, 40f, 17f * r, p.pop2); shape(p.pop2, 21f, 50f, 79f, 50f, 50f, 84f); box(34f, 36f, 32f, 20f, p.pop2)
        line(6f, 54f, 30f, 54f, 3f, white); line(30f, 54f, 38f, 36f, 3f, white); line(38f, 36f, 50f, 70f, 3f, white); line(50f, 70f, 58f, 48f, 3f, white); line(58f, 48f, 64f, 54f, 3f, white); line(64f, 54f, 94f, 54f, 3f, white)
    },
    "skyline" to {
        pie(50f, 70f, 30f + sway(), 180f, 180f, p.pop)
        box(6f, 50f, 16f, 40f, white); box(24f, 34f, 14f, 56f, ink); box(40f, 58f, 18f, 32f, p.pop2); box(60f, 26f, 13f, 64f, white); box(75f, 46f, 19f, 44f, ink)
        shape(white, 60f, 26f, 66.5f, 10f, 73f, 26f)
        for (y in 0..5) { box(27.5f, 40f + y * 8, 2.6f, 3.6f, p.pop); box(32.5f, 40f + y * 8, 2.6f, 3.6f, if (y % 2 == 0) p.pop else pale) }
        for (y in 0..3) for (x in 0..2) box(78.5f + x * 5, 52f + y * 9, 2.6f, 4f, if ((x + y) % 2 == 0) p.pop2 else pale)
        for (y in 0..4) box(65f, 34f + y * 10, 3f, 5f, ink)
        box(2f, 90f, 96f, 3f, ink, 1f)
    },
    "bridge" to {
        dot(76f, 24f, 11f, p.pop)
        for (x in listOf(26f, 74f)) box(x - 3f, 22f, 6f, 56f, white, 1f)
        arc(50f, -6f, 58f, 52f, 76f, 2f, white); arc(0f, 12f, 28f, 20f, 60f, 2f, white); arc(100f, 12f, 28f, 100f, 60f, 2f, white)
        for (x in 0..8) line(6f + x * 11, if (x in 3..5) 52f else 46f, 6f + x * 11, 62f, 1.2f, white)
        box(0f, 60f, 100f, 6f, ink)
        for (i in 0..3) arc(12f + i * 26 + sway() * 3, 78f, 9f, 200f, 140f, 2.4f, p.pop2)
        for (i in 0..3) arc(24f + i * 26 - sway() * 3, 90f, 9f, 200f, 140f, 2.4f, pale)
    },
    "letter" to {
        moved(0f, sway() * 1.6f) {
            box(20f, 12f, 60f, 50f, white, 2f)
            for (i in 0..3) line(28f, 22f + i * 8, if (i == 3) 52f else 72f, 22f + i * 8, 2f, ink)
        }
        shape(p.pop, 10f, 44f, 50f, 70f, 90f, 44f, 90f, 90f, 10f, 90f)
        shape(p.pop2, 10f, 90f, 46f, 64f, 54f, 64f, 90f, 90f)
        dot(50f, 72f, 6f, ink)
    },
    "mask" to {
        turned(-10f + sway() * 2, 34f, 44f) {
            shape(white, 12f, 18f, 56f, 18f, 56f, 48f, 34f, 74f, 12f, 48f); pie(34f, 48f, 22f, 0f, 180f, white)
            pie(24f, 36f, 6f, 180f, 180f, ink); pie(44f, 36f, 6f, 180f, 180f, ink); pie(34f, 48f, 11f, 0f, 180f, ink)
        }
        turned(10f - sway() * 2, 68f, 60f) {
            shape(p.pop, 46f, 36f, 90f, 36f, 90f, 66f, 46f, 66f); pie(68f, 66f, 22f, 0f, 180f, p.pop)
            pie(58f, 52f, 6f, 0f, 180f, ink); pie(78f, 52f, 6f, 0f, 180f, ink); pie(68f, 78f, 10f, 180f, 180f, ink)
        }
    },
    "phone" to {
        for (i in 0..2) ring(50f, 50f, 24f + ((t * 2 + i / 3f) % 1f) * 24, 1.6f, pale)
        box(30f, 10f, 40f, 80f, ink, 7f); box(33.5f, 16f, 33f, 66f, white, 3f)
        box(37f, 22f, 21f, 11f, p.pop, 4f); box(42f, 37f, 21f, 11f, p.hue, 4f); box(37f, 52f, 25f, 11f, p.pop, 4f)
        box(42f, 67f, 12f, 9f, p.pop2, 4f); box(45f, 85f, 10f, 1.6f, white, 0.8f)
    },
    "desk" to {
        box(4f, 76f, 92f, 5f, ink, 1f); box(12f, 81f, 5f, 14f, ink); box(83f, 81f, 5f, 14f, ink)
        box(26f, 36f, 46f, 32f, white, 3f); box(30f, 40f, 38f, 24f, p.pop); shape(white, 20f, 76f, 26f, 68f, 72f, 68f, 78f, 76f)
        for (i in 0..2) line(35f, 46f + i * 6, if (i == 2) 48f else 62f, 46f + i * 6, 1.8f, ink)
        line(88f, 76f, 88f, 40f, 2.6f, ink); line(88f, 40f, 76f, 24f, 2.6f, ink); turned(sway() * 3, 76f, 24f) { shape(p.pop2, 62f, 30f, 76f, 16f, 82f, 26f, 72f, 34f) }
        box(8f, 64f, 9f, 12f, p.pop2, 1f)
    },
    "river" to {
        dot(28f, 24f, 11f, p.pop)
        shape(ink, 0f, 52f, 26f, 32f, 48f, 52f); shape(white, 34f, 52f, 64f, 24f, 100f, 52f); shape(p.pop2, 56f, 31.5f, 64f, 24f, 74f, 32f, 66f, 36f)
        box(0f, 52f, 100f, 46f, pale)
        for (i in 0..5) line(8f + (i * 31) % 78 + sway(i / 6f) * 3, 58f + i * 7, 24f + (i * 31) % 78 + sway(i / 6f) * 3, 58f + i * 7, 2f, white)
        moved(sway() * 4, 0f) { shape(ink, 36f, 72f, 66f, 72f, 60f, 81f, 42f, 81f); line(51f, 72f, 51f, 46f, 1.8f, ink); shape(p.pop, 53f, 46f, 53f, 69f, 68f, 69f); shape(p.pop2, 49f, 50f, 49f, 69f, 39f, 69f) }
    },
    "paper" to {
        turned(-6f + sway(), 50f, 50f) {
            box(20f, 12f, 66f, 78f, ink, 2f); box(16f, 9f, 66f, 78f, white, 2f)
            box(22f, 15f, 54f, 10f, ink); box(22f, 30f, 30f, 24f, p.pop); dot(32f, 40f, 5f, p.pop2); shape(p.hue, 26f, 54f, 40f, 40f, 52f, 54f)
            for (i in 0..4) line(57f, 32f + i * 5.2f, 75f, 32f + i * 5.2f, 1.6f, ink)
            for (i in 0..4) { line(23f, 61f + i * 5, 46f, 61f + i * 5, 1.6f, ink); line(52f, 61f + i * 5, if (i == 4) 62f else 75f, 61f + i * 5, 1.6f, ink) }
        }
    },
    "moon" to {
        for ((i, s) in listOf(16f to 20f, 82f to 16f, 88f to 48f, 12f to 58f, 60f to 8f).withIndex()) dot(s.first, s.second, 1.5f + 0.7f * sway(i / 5f), white)
        dot(50f, 44f, 30f, p.pop); dot(62f, 36f, 25f, p.hue)
        oval(8f, 72f + sway() * 1.2f, 50f, 16f, white); oval(24f, 64f + sway() * 1.2f, 26f, 22f, white)
        oval(50f, 80f - sway() * 1.2f, 44f, 12f, p.pop2); oval(62f, 74f - sway() * 1.2f, 20f, 16f, p.pop2)
    },
)
