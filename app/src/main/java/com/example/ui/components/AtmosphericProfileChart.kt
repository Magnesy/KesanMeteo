package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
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
import com.example.ui.theme.MeteoIcons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.data.model.AltitudeLayer
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.MeteoI18n
import com.example.ui.theme.LocalMeteoColors
import com.example.ui.theme.MeteoMonoSmall
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AtmosphericProfileChartCard(
    layers: List<AltitudeLayer>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    freezingLevelRaw: String = "",
    plusFourLevelRaw: String = "",
    targetCruiseAltitudeFt: Int? = null,
    modifier: Modifier = Modifier
) {
    if (layers.isEmpty()) return

    val meteoColors = LocalMeteoColors.current
    val colorScheme = MaterialTheme.colorScheme
    val lang = LocalAppLanguage.current
    val safeSelected = selectedIndex.coerceIn(0, layers.lastIndex)

    // Display highest altitude at top, surface at bottom (memoized per dataset)
    val reversedLayers = remember(layers) { layers.reversed() }
    val minTemp = remember(layers) { (layers.minOf { it.temperatureC } - 4.0).coerceAtMost(-5.0) }
    val maxTemp = remember(layers) { (layers.maxOf { it.temperatureC } + 4.0).coerceAtLeast(12.0) }
    val tempSpan = (maxTemp - minTemp).coerceAtLeast(10.0)
    val maxWind = remember(layers) { (layers.maxOf { it.windGustKt ?: it.windSpeedKt }).coerceAtLeast(30.0) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = colorScheme.surface,
        border = BorderStroke(1.dp, meteoColors.cardBorder),
        shadowElevation = if (meteoColors.isDark) 0.dp else 2.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = MeteoIcons.Layers,
                        contentDescription = MeteoI18n.text(lang, "Dikey atmosfer profili", "Vertical atmospheric profile"),
                        tint = colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = MeteoI18n.text(lang, "Dikey Atmosfer Kesiti", "Vertical Atmospheric Cross-Section"),
                            style = MaterialTheme.typography.titleMedium,
                            color = colorScheme.onSurface
                        )
                        val frz = MeteoI18n.baseCeiling(freezingLevelRaw, lang)
                        val p4 = MeteoI18n.baseCeiling(plusFourLevelRaw, lang)
                        val subtitleText = when {
                            freezingLevelRaw.isNotBlank() && plusFourLevelRaw.isNotBlank() ->
                                "0 °C: $frz • +4 °C: $p4"
                            freezingLevelRaw.isNotBlank() ->
                                MeteoI18n.text(lang, "0 °C Donma: $frz • Seviyeye dokunun", "0 °C Freezing: $frz • Tap a level")
                            else -> MeteoI18n.text(lang, "Seviyeye dokunarak detayları inceleyin", "Tap a level to inspect details")
                        }
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Legend row (wraps cleanly on compact screens)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ChartLegendItem(color = meteoColors.warm, label = MeteoI18n.text(lang, "Sıcaklık (°C)", "Temp (°C)"))
                ChartLegendItem(color = meteoColors.frost, label = MeteoI18n.text(lang, "0°C Donma", "0°C Freezing"))
                ChartLegendItem(color = colorScheme.primary, label = MeteoI18n.text(lang, "Rüzgar (kt)", "Wind (kt)"))
                ChartLegendItem(color = meteoColors.cloudSlab, label = MeteoI18n.text(lang, "Bulut", "Cloud"))
            }

            Spacer(modifier = Modifier.height(8.dp))

            val chartHeightDp = (layers.size * 26).coerceIn(240, 330).dp

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(chartHeightDp)
            ) {
                val primaryColor = colorScheme.primary
                val onSurfaceColor = colorScheme.onSurface
                val onSurfaceVarColor = colorScheme.onSurfaceVariant
                val warmColor = meteoColors.warm
                val frostColor = meteoColors.frost
                val cloudColor = meteoColors.cloudSlab
                val borderColor = meteoColors.cardBorder

                val isDark = meteoColors.isDark
                val plotBgBrush = remember(frostColor, primaryColor, warmColor, isDark) {
                    Brush.verticalGradient(
                        colors = if (isDark) {
                            listOf(
                                frostColor.copy(alpha = 0.08f),
                                primaryColor.copy(alpha = 0.04f),
                                warmColor.copy(alpha = 0.06f)
                            )
                        } else {
                            listOf(
                                frostColor.copy(alpha = 0.14f),
                                primaryColor.copy(alpha = 0.09f),
                                warmColor.copy(alpha = 0.10f)
                            )
                        }
                    )
                }
                val curveBrush = remember(frostColor, primaryColor, warmColor) {
                    Brush.verticalGradient(colors = listOf(frostColor, primaryColor, warmColor))
                }
                val zeroDash = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 6f)) }
                val targetDash = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 5f)) }
                val curvePath = remember { Path() }
                val labelPaint = remember(onSurfaceVarColor) {
                    android.graphics.Paint().apply {
                        color = android.graphics.Color.argb(
                            210,
                            (onSurfaceVarColor.red * 255).toInt(),
                            (onSurfaceVarColor.green * 255).toInt(),
                            (onSurfaceVarColor.blue * 255).toInt()
                        )
                        isAntiAlias = true
                    }
                }
                val boldPaint = remember(onSurfaceColor) {
                    android.graphics.Paint().apply {
                        color = android.graphics.Color.argb(
                            255,
                            (onSurfaceColor.red * 255).toInt(),
                            (onSurfaceColor.green * 255).toInt(),
                            (onSurfaceColor.blue * 255).toInt()
                        )
                        isAntiAlias = true
                        isFakeBoldText = true
                    }
                }
                val windLabelRightPaint = remember(onSurfaceVarColor) {
                    android.graphics.Paint().apply {
                        color = android.graphics.Color.argb(
                            210,
                            (onSurfaceVarColor.red * 255).toInt(),
                            (onSurfaceVarColor.green * 255).toInt(),
                            (onSurfaceVarColor.blue * 255).toInt()
                        )
                        textAlign = android.graphics.Paint.Align.RIGHT
                        isAntiAlias = true
                    }
                }
                val windBoldRightPaint = remember(onSurfaceColor) {
                    android.graphics.Paint().apply {
                        color = android.graphics.Color.argb(
                            255,
                            (onSurfaceColor.red * 255).toInt(),
                            (onSurfaceColor.green * 255).toInt(),
                            (onSurfaceColor.blue * 255).toInt()
                        )
                        textAlign = android.graphics.Paint.Align.RIGHT
                        isAntiAlias = true
                        isFakeBoldText = true
                    }
                }
                val zeroPaint = remember(frostColor) {
                    android.graphics.Paint().apply {
                        color = android.graphics.Color.argb(
                            220,
                            (frostColor.red * 255).toInt(),
                            (frostColor.green * 255).toInt(),
                            (frostColor.blue * 255).toInt()
                        )
                        textAlign = android.graphics.Paint.Align.CENTER
                        isAntiAlias = true
                        isFakeBoldText = true
                    }
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(layers) {
                            detectTapGestures { offset ->
                                val topPad = 14.dp.toPx()
                                val bottomPad = 14.dp.toPx()
                                val usableH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                                val rowH = usableH / reversedLayers.size
                                val tappedRevIdx = ((offset.y - topPad) / rowH).toInt()
                                    .coerceIn(0, reversedLayers.lastIndex)
                                val originalIdx = layers.lastIndex - tappedRevIdx
                                onSelectIndex(originalIdx)
                            }
                        }
                ) {
                    val leftLabelW = 70.dp.toPx()
                    val rightWindW = 98.dp.toPx()
                    val topPad = 14.dp.toPx()
                    val bottomPad = 14.dp.toPx()
                    val plotLeft = leftLabelW
                    val plotRight = size.width - rightWindW
                    val plotW = (plotRight - plotLeft).coerceAtLeast(60f)
                    val usableH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                    val stepY = usableH / reversedLayers.size.coerceAtLeast(1)

                    labelPaint.textSize = 10.dp.toPx()
                    boldPaint.textSize = 10.5.dp.toPx()
                    windLabelRightPaint.textSize = 10.dp.toPx()
                    windBoldRightPaint.textSize = 10.5.dp.toPx()
                    zeroPaint.textSize = 9.5.dp.toPx()

                    // Subtle vertical altitude gradient behind temperature plot
                    drawRoundRect(
                        brush = plotBgBrush,
                        topLeft = Offset(plotLeft, topPad),
                        size = Size(plotW, usableH),
                        cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
                    )

                    // Dashed 0°C Freezing Level vertical reference line
                    val zeroFrac = ((0.0 - minTemp) / tempSpan).toFloat().coerceIn(0f, 1f)
                    val zeroX = plotLeft + plotW * zeroFrac
                    drawLine(
                        color = frostColor.copy(alpha = 0.55f),
                        start = Offset(zeroX, topPad),
                        end = Offset(zeroX, size.height - bottomPad),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = zeroDash
                    )
                    drawContext.canvas.nativeCanvas.drawText("0°C", zeroX, topPad - 3.dp.toPx(), zeroPaint)

                    val tempPoints = ArrayList<Offset>(reversedLayers.size)

                    reversedLayers.forEachIndexed { revIdx, layer ->
                        val origIdx = layers.lastIndex - revIdx
                        val isSelected = origIdx == safeSelected
                        val isTarget = targetCruiseAltitudeFt != null && layer.altitudeFeet == targetCruiseAltitudeFt
                        val cy = topPad + stepY * (revIdx + 0.5f)
                        val suitColor = meteoColors.suitabilityColor(layer.suitability)

                        // Row highlight when selected (or very gentle tint for target cruise level)
                        if (isSelected) {
                            drawRoundRect(
                                color = primaryColor.copy(alpha = 0.14f),
                                topLeft = Offset(0f, cy - stepY * 0.45f),
                                size = Size(size.width, stepY * 0.9f),
                                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                            )
                        } else if (isTarget) {
                            drawRoundRect(
                                color = primaryColor.copy(alpha = 0.06f),
                                topLeft = Offset(0f, cy - stepY * 0.42f),
                                size = Size(size.width, stepY * 0.84f),
                                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                            )
                        }

                        if (isTarget) {
                            drawRoundRect(
                                color = primaryColor.copy(alpha = 0.85f),
                                topLeft = Offset(0f, cy - 7.dp.toPx()),
                                size = Size(2.5.dp.toPx(), 14.dp.toPx()),
                                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                            )
                        }

                        // Horizontal level guide line (subtle primary dash on target cruise altitude)
                        drawLine(
                            color = if (isTarget) primaryColor.copy(alpha = 0.45f) else borderColor.copy(alpha = 0.28f),
                            start = Offset(plotLeft, cy),
                            end = Offset(plotRight, cy),
                            strokeWidth = if (isTarget) 1.2.dp.toPx() else 0.8.dp.toPx(),
                            pathEffect = if (isTarget) targetDash else null
                        )

                        // Cloud band slab if cloud coverage > 0
                        if (layer.cloudCoveragePct > 0) {
                            val cloudBarW = plotW * (layer.cloudCoveragePct / 100f).coerceIn(0.14f, 1f)
                            drawRoundRect(
                                color = cloudColor.copy(alpha = 0.25f),
                                topLeft = Offset(plotLeft + 2.dp.toPx(), cy - stepY * 0.34f),
                                size = Size(cloudBarW, stepY * 0.68f),
                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                            )
                        }

                        // Temperature point coordinate
                        val tFrac = ((layer.temperatureC - minTemp) / tempSpan).toFloat().coerceIn(0.05f, 0.95f)
                        val tx = plotLeft + plotW * tFrac
                        tempPoints += Offset(tx, cy)

                        // Left suitability dot + altitude label
                        drawCircle(
                            color = suitColor,
                            radius = 3.dp.toPx(),
                            center = Offset(8.dp.toPx(), cy)
                        )
                        val displayAlt = when {
                            layer.altitudeFeet == 0 -> MeteoI18n.text(lang, "Yer", "SFC")
                            layer.altitudeFeet % 1000 == 0 -> "${layer.altitudeFeet / 1000}k ft"
                            else -> "${MeteoFormat.decimal(layer.altitudeFeet / 1000.0, lang)}k ft"
                        }
                        drawContext.canvas.nativeCanvas.drawText(
                            displayAlt,
                            15.dp.toPx(),
                            cy + 3.5.dp.toPx(),
                            if (isSelected) boldPaint else labelPaint
                        )

                        // Right wind bar & right-aligned speed text (prevents right-edge clipping)
                        val windStartX = plotRight + 6.dp.toPx()
                        val maxBarW = (rightWindW - 60.dp.toPx()).coerceAtLeast(16.dp.toPx())
                        val barW = ((layer.windSpeedKt / maxWind).toFloat().coerceIn(0.08f, 1f)) * maxBarW
                        drawRoundRect(
                            color = primaryColor.copy(alpha = if (isSelected) 0.9f else 0.55f),
                            topLeft = Offset(windStartX, cy - 4.dp.toPx()),
                            size = Size(barW, 8.dp.toPx()),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                        drawContext.canvas.nativeCanvas.drawText(
                            "${MeteoFormat.decimal(layer.windSpeedKt, lang)} kt",
                            size.width - 2.dp.toPx(),
                            cy + 3.5.dp.toPx(),
                            if (isSelected) windBoldRightPaint else windLabelRightPaint
                        )
                    }

                    // Smooth temperature profile curve
                    if (tempPoints.size >= 2) {
                        curvePath.reset()
                        curvePath.moveTo(tempPoints.first().x, tempPoints.first().y)
                        for (i in 1 until tempPoints.size) {
                            val prev = tempPoints[i - 1]
                            val curr = tempPoints[i]
                            val midY = (prev.y + curr.y) / 2f
                            curvePath.cubicTo(prev.x, midY, curr.x, midY, curr.x, curr.y)
                        }
                        drawPath(
                            path = curvePath,
                            brush = curveBrush,
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }

                    // Draw interactive nodes along the temperature curve
                    tempPoints.forEachIndexed { revIdx, pt ->
                        val origIdx = layers.lastIndex - revIdx
                        val layer = reversedLayers[revIdx]
                        val isSelected = origIdx == safeSelected
                        val nodeColor = if (layer.temperatureC <= 0.0) frostColor else warmColor
                        if (isSelected) {
                            drawCircle(
                                color = nodeColor.copy(alpha = 0.30f),
                                radius = 10.dp.toPx(),
                                center = pt
                            )
                        }
                        drawCircle(
                            color = nodeColor,
                            radius = if (isSelected) 5.5.dp.toPx() else 4.dp.toPx(),
                            center = pt
                        )
                        // Draw temperature value beside selected point without overlapping node or wind bars
                        if (isSelected) {
                            val drawOnLeft = pt.x > plotLeft + plotW * 0.55f
                            val labelX = if (drawOnLeft) pt.x - 10.dp.toPx() else pt.x + 10.dp.toPx()
                            drawContext.canvas.nativeCanvas.drawText(
                                MeteoFormat.temperature(layer.temperatureC, lang),
                                labelX,
                                pt.y + 4.dp.toPx(),
                                if (drawOnLeft) windBoldRightPaint else boldPaint
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChartLegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape),
            color = color
        ) {}
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MeteoMonoSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
