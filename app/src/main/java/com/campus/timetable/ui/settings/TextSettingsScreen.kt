package com.campus.timetable.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.campus.timetable.data.local.entity.AppSettingsEntity
import com.campus.timetable.ui.schedule.parseColorSafe
import kotlin.math.roundToInt

private val COURSE_TEXT_COLORS = listOf(
    "#FFFFFF" to "纯白",
    "#1E293B" to "深灰",
    "#000000" to "纯黑",
    "#FEF9C3" to "暖黄"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TextSettingsScreen(
    settings: AppSettingsEntity,
    onBack: () -> Unit,
    onUpdateSettings: (AppSettingsEntity) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("文字设置") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") } }
            )
        }
    ) { insets ->
        Column(
            Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            TextCard("课程文字") {
                Text("字号会根据课程卡片宽度自动微调，尽量让每行容纳三个汉字。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                BarSliderSettingRow(
                    title = "课程文字大小",
                    valueLabel = "${settings.textSizeSp} sp",
                    value = settings.textSizeSp.toFloat(),
                    valueRange = 10f..16f,
                    onValueChange = { onUpdateSettings(settings.copy(textSizeSp = it.roundToInt())) }
                )
                Text("课程文字颜色", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    COURSE_TEXT_COLORS.forEach { (hex, label) ->
                        val selected = settings.textColorHex.equals(hex, ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { onUpdateSettings(settings.copy(textColorHex = hex)) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            androidx.compose.foundation.layout.Box(
                                Modifier.size(16.dp).clip(CircleShape).background(parseColorSafe(hex, Color.White))
                                    .border(1.dp, Color.Gray.copy(alpha = 0.55f), CircleShape)
                            )
                            Text(label, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            TextCard("周数与时间文字") {
                Text("按背景明暗选择清楚易读的颜色。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.scheduleTextColorMode == "BLACK",
                        onClick = { onUpdateSettings(settings.copy(scheduleTextColorMode = "BLACK")) },
                        label = { Text("黑色") }
                    )
                    FilterChip(
                        selected = settings.scheduleTextColorMode == "WHITE",
                        onClick = { onUpdateSettings(settings.copy(scheduleTextColorMode = "WHITE")) },
                        label = { Text("白色") }
                    )
                }
            }
        }
    }
}

@Composable
private fun TextCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f))
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            content()
        }
    }
}
