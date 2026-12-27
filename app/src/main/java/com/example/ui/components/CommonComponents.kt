package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.CefrLevel
import com.example.data.model.SkillType
import com.example.data.model.StudyLanguage
import com.example.ui.theme.FrenchCobalt
import com.example.ui.theme.RussianTerracotta
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun languageAccent(language: StudyLanguage): Color =
    if (language == StudyLanguage.RUSSIAN) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary

@Composable
fun languageContainer(language: StudyLanguage): Color =
    if (language == StudyLanguage.RUSSIAN) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.tertiaryContainer

@Composable
fun languageOnContainer(language: StudyLanguage): Color =
    if (language == StudyLanguage.RUSSIAN) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onTertiaryContainer

@Composable
fun EditorialDrawableImage(
    @DrawableRes resId: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val previewPainter = if (LocalInspectionMode.current) painterResource(resId) else null
    AsyncImage(
        model = resId,
        contentDescription = contentDescription,
        placeholder = previewPainter,
        error = previewPainter,
        contentScale = contentScale,
        modifier = modifier
    )
}

@Composable
fun LanguageSwitcherPill(
    activeLanguage: StudyLanguage,
    onSelect: (StudyLanguage) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StudyLanguage.entries.forEach { lang ->
                val selected = lang == activeLanguage
                val bg by animateColorAsState(
                    targetValue = if (selected) languageAccent(lang) else Color.Transparent,
                    label = "lang_pill_bg"
                )
                val fg by animateColorAsState(
                    targetValue = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    label = "lang_pill_fg"
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(bg)
                        .clickable { onSelect(lang) }
                        .testTag("switch_lang_${lang.code}")
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = lang.nativeName,
                        style = MaterialTheme.typography.labelLarge,
                        color = fg,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
fun CefrBadge(
    level: CefrLevel,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = accent.copy(alpha = 0.14f)
    ) {
        Text(
            text = level.code,
            style = MaterialTheme.typography.labelMedium,
            color = accent,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun SkillRadarChart(
    levels: Map<String, Int>,
    accentColor: Color,
    modifier: Modifier = Modifier,
    chartSize: Dp = 230.dp
) {
    val skills = SkillType.entries
    val gridColor = MaterialTheme.colorScheme.outline
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = modifier.size(chartSize + 56.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(chartSize)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = (size.minDimension / 2f) * 0.86f
            val angleStep = (2.0 * PI) / skills.size

            // Concentric hexagonal CEFR rings
            listOf(0.25f, 0.5f, 0.75f, 1.0f).forEach { fraction ->
                val ringPath = Path()
                skills.forEachIndexed { idx, _ ->
                    val angle = -PI / 2.0 + idx * angleStep
                    val x = center.x + (radius * fraction * cos(angle)).toFloat()
                    val y = center.y + (radius * fraction * sin(angle)).toFloat()
                    if (idx == 0) ringPath.moveTo(x, y) else ringPath.lineTo(x, y)
                }
                ringPath.close()
                drawPath(
                    path = ringPath,
                    color = gridColor.copy(alpha = if (fraction == 1f) 0.9f else 0.5f),
                    style = Stroke(width = 1.5f)
                )
            }

            // Spokes
            skills.forEachIndexed { idx, _ ->
                val angle = -PI / 2.0 + idx * angleStep
                val end = Offset(
                    center.x + (radius * cos(angle)).toFloat(),
                    center.y + (radius * sin(angle)).toFloat()
                )
                drawLine(color = gridColor.copy(alpha = 0.6f), start = center, end = end, strokeWidth = 1.2f)
            }

            // User mastery polygon
            val dataPath = Path()
            val dots = mutableListOf<Offset>()
            skills.forEachIndexed { idx, skill ->
                val rawScore = (levels[skill.key] ?: 30).coerceIn(0, 600)
                val normalized = (rawScore / 600f).coerceIn(0.12f, 1f)
                val angle = -PI / 2.0 + idx * angleStep
                val pt = Offset(
                    center.x + (radius * normalized * cos(angle)).toFloat(),
                    center.y + (radius * normalized * sin(angle)).toFloat()
                )
                dots.add(pt)
                if (idx == 0) dataPath.moveTo(pt.x, pt.y) else dataPath.lineTo(pt.x, pt.y)
            }
            dataPath.close()

            drawPath(path = dataPath, color = accentColor.copy(alpha = 0.22f))
            drawPath(
                path = dataPath,
                color = accentColor,
                style = Stroke(width = 4.5f, cap = StrokeCap.Round)
            )
            dots.forEach { pt ->
                drawCircle(color = accentColor, radius = 6.5f, center = pt)
                drawCircle(color = Color.White, radius = 2.8f, center = pt)
            }
        }

        // Compass labels around hexagon
        val labelPositions = listOf(
            Alignment.TopCenter,
            Alignment.TopEnd,
            Alignment.BottomEnd,
            Alignment.BottomCenter,
            Alignment.BottomStart,
            Alignment.TopStart
        )
        skills.forEachIndexed { idx, skill ->
            val score = levels[skill.key] ?: 30
            val cefr = CefrLevel.fromScore(score)
            val padModifier = when (idx) {
                1, 5 -> Modifier.padding(top = 48.dp)
                2, 4 -> Modifier.padding(bottom = 48.dp)
                else -> Modifier
            }
            Column(
                modifier = Modifier
                    .align(labelPositions[idx])
                    .then(padModifier),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = skill.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = labelColor,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = cefr.code,
                    style = MaterialTheme.typography.labelMedium,
                    color = accentColor,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun DualAccentDivider(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(3.dp)
            .clip(RoundedCornerShape(50))
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(3.dp)
                .background(RussianTerracotta)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(3.dp)
                .background(FrenchCobalt)
        )
    }
}

@Composable
fun SectionStatusDot(completed: Boolean, accent: Color) {
    Box(
        modifier = Modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(if (completed) accent else MaterialTheme.colorScheme.outline)
    )
}
