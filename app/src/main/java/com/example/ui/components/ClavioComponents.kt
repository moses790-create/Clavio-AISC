package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.ClavioCoralSpark
import com.example.ui.theme.ClavioMidnightNavy
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalClavioColors

/**
 * Displays the authentic attached Clavio logo using ContentScale.Fit with generous padding
 * on its sampled #0C1B30 Midnight Navy pill so edges and white spark rays are never clipped.
 */
@Composable
fun ClavioLogoBadge(
    modifier: Modifier = Modifier,
    height: Dp = 36.dp,
    horizontalPadding: Dp = 12.dp,
    verticalPadding: Dp = 6.dp,
    cornerRadius: Dp = 12.dp
) {
    Surface(
        modifier = modifier,
        color = ClavioMidnightNavy,
        shape = RoundedCornerShape(cornerRadius),
        border = BorderStroke(1.dp, ClavioCoralSpark.copy(alpha = 0.28f))
    ) {
        Image(
            painter = painterResource(id = R.drawable.clavio_logo),
            contentDescription = "Clavio logo",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .height(height)
                .padding(horizontal = horizontalPadding, vertical = verticalPadding)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClavioTopAppBar(
    subtitle: String? = null,
    trailingContent: @Composable () -> Unit = {}
) {
    TopAppBar(
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ClavioLogoBadge(
                    height = 34.dp,
                    horizontalPadding = 10.dp,
                    verticalPadding = 5.dp,
                    cornerRadius = 10.dp
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        actions = {
            Row(
                modifier = Modifier.padding(end = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                trailingContent()
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            scrolledContainerColor = MaterialTheme.colorScheme.surface
        )
    )
}

@Composable
fun DailyGoalRing(
    progress: Float,
    completedCount: Int,
    goalCount: Int,
    modifier: Modifier = Modifier,
    size: Dp = 96.dp
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 700),
        label = "goal_ring"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val primaryColor = MaterialTheme.colorScheme.primary
    val goldColor = LocalClavioColors.current.gold

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val strokePx = 10.dp.toPx()
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(primaryColor, ClavioCoralSpark, goldColor, primaryColor)
                ),
                startAngle = -90f,
                sweepAngle = animatedProgress * 360f,
                useCenter = false,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$completedCount/$goalCount",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Today",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Clean rich academic Markdown renderer supporting headings (##), bullet items (- / *),
 * inline bold (**text**), and fenced code/formula/ASCII diagram blocks (```).
 */
@Composable
fun FormattedAcademicText(
    markdown: String,
    modifier: Modifier = Modifier
) {
    val clavioColors = LocalClavioColors.current
    val segments = parseMarkdownBlocks(markdown)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        segments.forEach { block ->
            when (block) {
                is MarkdownBlock.CodeOrDiagram -> {
                    Surface(
                        color = clavioColors.codeBackground,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ClavioCoralSpark.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = block.content,
                            fontFamily = JetBrainsMono,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = Color(0xFFF3F6FA),
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                is MarkdownBlock.Heading -> {
                    Text(
                        text = block.text,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }

                is MarkdownBlock.Bullet -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                        Text(
                            text = parseInlineBold(block.text, MaterialTheme.colorScheme.onSurface),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = parseInlineBold(block.text, MaterialTheme.colorScheme.onSurface),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

private sealed interface MarkdownBlock {
    data class Heading(val text: String) : MarkdownBlock
    data class Bullet(val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class CodeOrDiagram(val content: String) : MarkdownBlock
}

private fun parseMarkdownBlocks(raw: String): List<MarkdownBlock> {
    val result = mutableListOf<MarkdownBlock>()
    val lines = raw.lines()
    var inCode = false
    val codeBuffer = StringBuilder()

    for (line in lines) {
        val trimmed = line.trim()
        if (trimmed.startsWith("```")) {
            if (inCode) {
                if (codeBuffer.isNotEmpty()) {
                    result.add(MarkdownBlock.CodeOrDiagram(codeBuffer.toString().trimEnd()))
                    codeBuffer.clear()
                }
                inCode = false
            } else {
                inCode = true
            }
            continue
        }
        if (inCode) {
            codeBuffer.appendLine(line)
            continue
        }
        if (trimmed.isEmpty()) continue
        when {
            trimmed.startsWith("### ") -> result.add(MarkdownBlock.Heading(trimmed.removePrefix("### ").trim()))
            trimmed.startsWith("## ") -> result.add(MarkdownBlock.Heading(trimmed.removePrefix("## ").trim()))
            trimmed.startsWith("# ") -> result.add(MarkdownBlock.Heading(trimmed.removePrefix("# ").trim()))
            trimmed.startsWith("- ") || trimmed.startsWith("* ") ->
                result.add(MarkdownBlock.Bullet(trimmed.drop(2).trim()))
            else -> result.add(MarkdownBlock.Paragraph(trimmed))
        }
    }
    if (inCode && codeBuffer.isNotEmpty()) {
        result.add(MarkdownBlock.CodeOrDiagram(codeBuffer.toString().trimEnd()))
    }
    return result
}

private fun parseInlineBold(text: String, baseColor: Color) = buildAnnotatedString {
    val parts = text.split("**")
    parts.forEachIndexed { index, part ->
        if (index % 2 == 1) {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = baseColor)) {
                append(part)
            }
        } else {
            append(part)
        }
    }
}
