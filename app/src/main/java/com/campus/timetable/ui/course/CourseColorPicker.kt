package com.campus.timetable.ui.course

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.campus.timetable.ui.schedule.parseColorSafe

private val COURSE_COLOR_PRESETS = listOf(
    "#1D4ED8", // 蓝
    "#B91C1C", // 红
    "#047857", // 绿
    "#B45309", // 橙
    "#6D28D9", // 紫
    "#0E7490", // 青
    "#BE185D", // 粉
    "#334155"  // 深灰蓝
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CourseColorPicker(
    selectedHex: String,
    onColorSelected: (String) -> Unit
) {
    val initialHsv = remember(selectedHex) {
        FloatArray(3).also { hsv ->
            AndroidColor.colorToHSV(
                parseColorSafe(selectedHex, Color(0xFF1D4ED8)).toArgb(),
                hsv
            )
        }
    }
    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember { mutableFloatStateOf(initialHsv[1]) }
    var brightness by remember { mutableFloatStateOf(initialHsv[2]) }
    LaunchedEffect(selectedHex) {
        AndroidColor.colorToHSV(
            parseColorSafe(selectedHex, Color(0xFF1D4ED8)).toArgb(),
            initialHsv
        )
        hue = initialHsv[0]
        saturation = initialHsv[1]
        brightness = initialHsv[2]
    }
    val currentSelection = rememberUpdatedState(Triple(hue, saturation, brightness))
    val currentOnColorSelected = rememberUpdatedState(onColorSelected)
    val pureHue = Color.hsv(hue, 1f, 1f)
    val hueSpectrum = remember {
        (0..5).map { index -> Color.hsv(index * 60f, 1f, 1f) } + Color.Red
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("预设颜色", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            COURSE_COLOR_PRESETS.forEach { hex ->
                val selected = selectedHex.equals(hex, ignoreCase = true)
                val color = parseColorSafe(hex, Color(0xFF1D4ED8))
                Canvas(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(
                            width = if (selected) 3.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                            shape = CircleShape
                        )
                        .pointerInput(hex) {
                            detectTapGestures {
                                onColorSelected(hex)
                            }
                        }
                ) {
                    if (selected) {
                        drawCircle(
                            color = Color.White,
                            radius = size.minDimension * 0.22f,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                }
            }
        }

        Text("自定义色盘", style = MaterialTheme.typography.labelLarge)
        Text("拖动色盘选择深浅与饱和度，再选择色相。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(156.dp)
                .clip(RoundedCornerShape(12.dp))
                .pointerInput(Unit) {
                    fun selectAt(x: Float, y: Float) {
                        val newSaturation = (x / size.width.toFloat()).coerceIn(0f, 1f)
                        val newBrightness = (1f - y / size.height.toFloat()).coerceIn(0f, 1f)
                        saturation = newSaturation
                        brightness = newBrightness
                        val activeHue = currentSelection.value.first
                        currentOnColorSelected.value(Color.hsv(activeHue, newSaturation, newBrightness).toHexString())
                    }
                    detectTapGestures { selectAt(it.x, it.y) }
                }
                .pointerInput(Unit) {
                    fun selectAt(x: Float, y: Float) {
                        val newSaturation = (x / size.width.toFloat()).coerceIn(0f, 1f)
                        val newBrightness = (1f - y / size.height.toFloat()).coerceIn(0f, 1f)
                        saturation = newSaturation
                        brightness = newBrightness
                        val activeHue = currentSelection.value.first
                        currentOnColorSelected.value(Color.hsv(activeHue, newSaturation, newBrightness).toHexString())
                    }
                    detectDragGestures(
                        onDragStart = { selectAt(it.x, it.y) },
                        onDrag = { change, _ ->
                            selectAt(change.position.x, change.position.y)
                            change.consume()
                        }
                    )
                }
        ) {
            drawRect(brush = Brush.horizontalGradient(listOf(Color.White, pureHue)))
            drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            val selector = Offset(
                x = saturation.coerceIn(0f, 1f) * size.width,
                y = (1f - brightness.coerceIn(0f, 1f)) * size.height
            )
            drawCircle(Color.Black.copy(alpha = 0.8f), radius = 10.dp.toPx(), center = selector)
            drawCircle(Color.White, radius = 8.dp.toPx(), center = selector)
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .clip(CircleShape)
                .pointerInput(Unit) {
                    fun selectHue(x: Float) {
                        val newHue = (x / size.width.toFloat() * 360f).coerceIn(0f, 359.9f)
                        hue = newHue
                        val (_, activeSaturation, activeBrightness) = currentSelection.value
                        currentOnColorSelected.value(Color.hsv(newHue, activeSaturation, activeBrightness).toHexString())
                    }
                    detectTapGestures { selectHue(it.x) }
                }
                .pointerInput(Unit) {
                    fun selectHue(x: Float) {
                        val newHue = (x / size.width.toFloat() * 360f).coerceIn(0f, 359.9f)
                        hue = newHue
                        val (_, activeSaturation, activeBrightness) = currentSelection.value
                        currentOnColorSelected.value(Color.hsv(newHue, activeSaturation, activeBrightness).toHexString())
                    }
                    detectDragGestures(
                        onDragStart = { selectHue(it.x) },
                        onDrag = { change, _ ->
                            selectHue(change.position.x)
                            change.consume()
                        }
                    )
                }
        ) {
            drawRect(brush = Brush.horizontalGradient(hueSpectrum))
            val markerX = (hue / 360f).coerceIn(0f, 1f) * size.width
            drawLine(Color.Black.copy(alpha = 0.7f), Offset(markerX, 0f), Offset(markerX, size.height), strokeWidth = 5.dp.toPx())
            drawLine(Color.White, Offset(markerX, 0f), Offset(markerX, size.height), strokeWidth = 2.dp.toPx())
        }

        Text("当前颜色：${selectedHex.uppercase()}", style = MaterialTheme.typography.labelMedium)
    }
}

private fun Color.toHexString(): String = "#%06X".format(0xFFFFFF and toArgb())
