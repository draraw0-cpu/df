package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.GroundingSource
import com.example.ui.theme.MonoFontFamily
import kotlin.math.PI
import kotlin.math.sin

fun Modifier.tacticalGridBackground(
    accentColor: Color,
    gridColor: Color
): Modifier = this.drawBehind {
    val step = 36.dp.toPx()
    var x = 0f
    while (x <= size.width) {
        drawLine(
            color = gridColor.copy(alpha = 0.08f),
            start = Offset(x, 0f),
            end = Offset(x, size.height),
            strokeWidth = 1f
        )
        x += step
    }
    var y = 0f
    while (y <= size.height) {
        drawLine(
            color = gridColor.copy(alpha = 0.08f),
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = 1f
        )
        y += step
    }
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(
                accentColor.copy(alpha = 0.14f),
                Color.Transparent
            ),
            center = Offset(size.width * 0.85f, 0f),
            radius = size.width * 0.9f
        )
    )
}

@Composable
fun TacticalCard(
    modifier: Modifier = Modifier,
    borderColor: Color = MaterialTheme.colorScheme.outline,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 2.dp
    ) {
        content()
    }
}

@Composable
fun ReadinessArcGauge(
    score: Int,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = (score.coerceIn(0, 100) / 100f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "readiness_score_arc"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val primaryColor = when {
        score >= 75 -> MaterialTheme.colorScheme.primary
        score >= 55 -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.error
    }

    Box(
        modifier = modifier.size(112.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 10.dp.toPx()
            val inset = strokeWidth / 2f + 4.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)

            drawArc(
                color = trackColor,
                startAngle = 145f,
                sweepAngle = 250f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(primaryColor.copy(alpha = 0.65f), primaryColor)
                ),
                startAngle = 145f,
                sweepAngle = 250f * animatedProgress,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$score",
                style = MaterialTheme.typography.headlineMedium,
                color = primaryColor
            )
            Text(
                text = "ĐIỂM 60FPS",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun FpsMotionComparator(
    maxRefreshRateHz: Int,
    modifier: Modifier = Modifier
) {
    var isRunning by remember { mutableStateOf(true) }
    var smoothPhase by remember { mutableFloatStateOf(0f) }
    var locked25Phase by remember { mutableFloatStateOf(0f) }
    var measuredDisplayFps by remember { mutableLongStateOf(maxRefreshRateHz.toLong()) }

    LaunchedEffect(isRunning) {
        if (!isRunning) return@LaunchedEffect
        var startNanos = 0L
        var last25TickNanos = 0L
        var frameCount = 0L
        var fpsWindowStart = 0L

        while (true) {
            withFrameNanos { now ->
                if (startNanos == 0L) {
                    startNanos = now
                    last25TickNanos = now
                    fpsWindowStart = now
                }
                val elapsedSec = (now - startNanos) / 1_000_000_000f
                smoothPhase = (sin(elapsedSec * 2.4f * PI.toFloat()) + 1f) * 0.5f

                // Quantize strictly to 25 FPS (40ms per frame) to show Delta Force's 25 FPS lock
                if (now - last25TickNanos >= 40_000_000L) {
                    locked25Phase = smoothPhase
                    last25TickNanos = now
                }

                frameCount++
                val windowNanos = now - fpsWindowStart
                if (windowNanos >= 500_000_000L) {
                    measuredDisplayFps = (frameCount * 1_000_000_000L) / windowNanos
                    frameCount = 0L
                    fpsWindowStart = now
                }
            }
        }
    }

    val amber = MaterialTheme.colorScheme.secondary
    val emerald = MaterialTheme.colorScheme.primary
    val trackBg = MaterialTheme.colorScheme.background
    val gridLine = MaterialTheme.colorScheme.outline

    TacticalCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "SO SÁNH MƯỢT MÀ THỰC TẾ",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Màn hình đang quét thực tế: ${measuredDisplayFps} FPS (Tối đa ${maxRefreshRateHz}Hz)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                IconButton(
                    onClick = { isRunning = !isRunning },
                    modifier = Modifier.testTag("toggle_fps_comparator_button")
                ) {
                    Icon(
                        imageVector = if (isRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isRunning) "Tạm dừng so sánh FPS" else "Chạy so sánh FPS",
                        tint = emerald,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 25 FPS Track
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "KHÓA 25 FPS (Khựng khi lia tâm)",
                    style = MaterialTheme.typography.labelMedium,
                    color = amber
                )
                Text(
                    text = "40.0 ms/khung",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(trackBg)
                    .border(1.dp, amber.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val pad = 22.dp.toPx()
                    val cx = pad + locked25Phase * (size.width - pad * 2)
                    val cy = size.height / 2f
                    for (i in 1..7) {
                        val gx = size.width * (i / 8f)
                        drawLine(gridLine.copy(alpha = 0.35f), Offset(gx, 0f), Offset(gx, size.height), 1f)
                    }
                    drawCircle(color = amber.copy(alpha = 0.25f), radius = 16.dp.toPx(), center = Offset(cx, cy))
                    drawCircle(color = amber, radius = 9.dp.toPx(), center = Offset(cx, cy))
                    drawLine(trackBg, Offset(cx - 5.dp.toPx(), cy), Offset(cx + 5.dp.toPx(), cy), 2f)
                    drawLine(trackBg, Offset(cx, cy - 5.dp.toPx()), Offset(cx, cy + 5.dp.toPx()), 2f)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 60+ FPS Track
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "MỞ KHÓA 60+ FPS (Mượt chuẩn thi đấu)",
                    style = MaterialTheme.typography.labelMedium,
                    color = emerald
                )
                Text(
                    text = "16.6 ms/khung",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(trackBg)
                    .border(1.dp, emerald.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val pad = 22.dp.toPx()
                    val cx = pad + smoothPhase * (size.width - pad * 2)
                    val cy = size.height / 2f
                    for (i in 1..7) {
                        val gx = size.width * (i / 8f)
                        drawLine(gridLine.copy(alpha = 0.35f), Offset(gx, 0f), Offset(gx, size.height), 1f)
                    }
                    drawCircle(color = emerald.copy(alpha = 0.25f), radius = 16.dp.toPx(), center = Offset(cx, cy))
                    drawCircle(color = emerald, radius = 9.dp.toPx(), center = Offset(cx, cy))
                    drawLine(trackBg, Offset(cx - 5.dp.toPx(), cy), Offset(cx + 5.dp.toPx(), cy), 2f)
                    drawLine(trackBg, Offset(cx, cy - 5.dp.toPx()), Offset(cx, cy + 5.dp.toPx()), 2f)
                }
            }
        }
    }
}

@Composable
fun FormattedMarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurface
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val lines = remember(markdown) { markdown.lines() }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        lines.forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
            } else if (trimmed.startsWith("### ") || trimmed.startsWith("## ") || trimmed.startsWith("# ")) {
                val heading = trimmed.trimStart('#', ' ')
                Text(
                    text = heading.replace("**", ""),
                    style = MaterialTheme.typography.titleMedium,
                    color = primaryColor,
                    modifier = Modifier.padding(top = 6.dp)
                )
            } else {
                val isBullet = trimmed.startsWith("- ") || trimmed.startsWith("* ")
                val contentLine = if (isBullet) "• " + trimmed.drop(2) else trimmed
                val annotated = remember(contentLine, textColor, secondaryColor) {
                    buildAnnotatedString {
                        var cursor = 0
                        val boldRegex = Regex("\\*\\*(.+?)\\*\\*")
                        boldRegex.findAll(contentLine).forEach { match ->
                            if (match.range.first > cursor) {
                                append(contentLine.substring(cursor, match.range.first))
                            }
                            withStyle(
                                SpanStyle(
                                    fontWeight = FontWeight.Bold,
                                    color = if (match.groupValues[1].contains("Cảnh báo", ignoreCase = true) ||
                                        match.groupValues[1].contains("25 FPS", ignoreCase = true)
                                    ) secondaryColor else textColor
                                )
                            ) {
                                append(match.groupValues[1])
                            }
                            cursor = match.range.last + 1
                        }
                        if (cursor < contentLine.length) {
                            append(contentLine.substring(cursor))
                        }
                    }
                }
                Text(
                    text = annotated,
                    style = MaterialTheme.typography.bodyMedium,
                    color = textColor,
                    lineHeight = 21.sp
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroundingSourcesRow(
    sources: List<GroundingSource>,
    modifier: Modifier = Modifier
) {
    if (sources.isEmpty()) return
    val context = LocalContext.current

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "NGUỒN TRA CỨU GOOGLE SEARCH",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            sources.take(6).forEachIndexed { index, source ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .testTag("grounding_source_chip_$index")
                        .clickable {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(source.url))
                                )
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = source.title,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(148.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = "Mở nguồn tham khảo",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StatusPill(
    label: String,
    accentColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                color = accentColor
            )
        }
    }
}
