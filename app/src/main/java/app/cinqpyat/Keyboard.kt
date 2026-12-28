package app.cinqpyat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val layouts = mapOf(
    Lang.FR to listOf("éèêàâùûç", "îïôœë'-", "qwertyuiop", "asdfghjkl", "zxcvbnm"),
    Lang.RU to listOf("йцукенгшщзхъ", "фывапролджэё", "ячсмитьбю-"),
)

/**
 * The app's own keyboard. No Russian layout to install, French accents one tap away, and, unlike the
 * phone's keyboard, no autocorrect quietly writing the answer.
 */
@Composable
fun Keyboard(lang: Lang, text: String, spaces: Boolean, marks: Boolean = false, onText: (String) -> Unit) {
    val p = LocalPalette.current
    val buzz = LocalHapticFeedback.current
    fun put(t: String) { buzz.performHapticFeedback(HapticFeedbackType.TextHandleMove); onText(t) }

    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), Arrangement.spacedBy(6.dp)) {
        val rows = layouts.getValue(lang)
        rows.forEachIndexed { i, row ->
            val accents = lang == Lang.FR && i < 2
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
                row.forEach { c ->
                    Box(
                        Modifier.weight(1f).height(if (accents) 42.dp else 48.dp).clip(RoundedCornerShape(8.dp))
                            .background(if (accents) p.soft else p.card)
                            .clickable(role = Role.Button) { put(text + c) },
                        Alignment.Center,
                    ) { Text(c.toString(), style = Type.line.copy(fontSize = 20.sp), color = p.ink) }
                }
                if (i == rows.lastIndex) Box(
                    Modifier.weight(1.6f).height(48.dp).clip(RoundedCornerShape(8.dp)).background(p.soft)
                        .clickable(role = Role.Button) { put(text.dropLast(1)) }.semantics { contentDescription = "Delete" },
                    Alignment.Center,
                ) { Icon(Glyph.DELETE, p.ink, 22.dp) }
            }
        }
        if (spaces) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
            Box(
                Modifier.weight(5f).height(44.dp).clip(RoundedCornerShape(8.dp)).background(p.card)
                    .clickable(role = Role.Button) { if (text.isNotEmpty() && !text.endsWith(' ')) put("$text ") },
                Alignment.Center,
            ) { Text("space", style = Type.small, color = p.quiet) }
            if (marks) ",.?!".forEach { c ->
                Box(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(8.dp)).background(p.soft).clickable(role = Role.Button) { put(text + c) }, Alignment.Center) {
                    Text(c.toString(), style = Type.line, color = p.ink)
                }
            }
        }
    }
}
