package com.campus.timetable.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.campus.timetable.data.local.entity.AppSettingsEntity
import com.campus.timetable.ui.schedule.parseColorSafe
import kotlin.math.roundToInt

private val RETAKE_LEVELS = listOf("ALWAYS" to "始终显示", "LOW" to "低", "MEDIUM" to "中", "HIGH" to "高", "RETAKE" to "重修")
private val RISK_LEVELS = listOf("ALWAYS" to "始终显示", "SAFE" to "安全", "NORMAL" to "一般", "DANGER" to "危", "HIGH_DANGER" to "高危")
private val TASK_CARD_COLORS = listOf(
    "#EAF2FF" to "浅蓝",
    "#EAF7F0" to "浅绿",
    "#FFF5E6" to "浅橙",
    "#F4EEFF" to "浅紫",
    "#FFEFF2" to "浅粉",
    "#EAFBFC" to "浅青",
    "#FFF8CC" to "浅黄",
    "#F2F4F7" to "浅灰"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppearanceDisplaySettingsScreen(
    settings: AppSettingsEntity,
    acrylicBarsEnabled: Boolean,
    cardShadowsEnabled: Boolean,
    onBack: () -> Unit,
    onUpdateSettings: (AppSettingsEntity) -> Unit,
    onAcrylicBarsChanged: (Boolean) -> Unit,
    onCardShadowsChanged: (Boolean) -> Unit
) {
    Scaffold(topBar = {
        TopAppBar(
            title = { Text("界面显示与透明度") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") } }
        )
    }) { insets ->
        Column(
            Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SettingsCard(title = "界面透明度") {
                AlphaSetting("课表界面整体", settings.globalUiAlpha) { onUpdateSettings(settings.copy(globalUiAlpha = it)) }
                AlphaSetting("课程卡片", settings.cardAlpha) { onUpdateSettings(settings.copy(cardAlpha = it)) }
                AlphaSetting("底部导航栏", settings.bottomBarAlpha) { onUpdateSettings(settings.copy(bottomBarAlpha = it)) }
                AlphaSetting("周数顶部栏", settings.weekHeaderAlpha) { onUpdateSettings(settings.copy(weekHeaderAlpha = it)) }
                AlphaSetting("弹出菜单背景", settings.popupMenuAlpha) { onUpdateSettings(settings.copy(popupMenuAlpha = it)) }
                AlphaSetting("任务界面任务卡片", settings.taskCardAlpha) { onUpdateSettings(settings.copy(taskCardAlpha = it)) }
                AlphaSetting("课表任务小卡片", settings.scheduleTaskCardAlpha) { onUpdateSettings(settings.copy(scheduleTaskCardAlpha = it)) }
                ToggleLine("顶部栏与底栏雾透效果", acrylicBarsEnabled, onAcrylicBarsChanged)
                Text("透明度可分别用上方的顶部栏和底部导航栏滑条调节。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ToggleLine("课程卡片与日期色块阴影", cardShadowsEnabled, onCardShadowsChanged)
            }
            SettingsCard(title = "任务卡片颜色") {
                Text(
                    "选择任务界面卡片使用的底色",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TASK_CARD_COLORS.forEach { (hex, label) ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.clickable {
                                onUpdateSettings(settings.copy(taskCardColorHex = hex))
                            }
                        ) {
                            val selected = settings.taskCardColorHex.equals(hex, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(parseColorSafe(hex, Color.LightGray))
                                    .border(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        shape = CircleShape
                                    )
                            )
                            Text(label, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, fontSize = 11.sp)
                        }
                    }
                }
            }
            SettingsCard(title = "周数与时间文字") {
                Text(
                    "根据背景选择更清楚的文字颜色",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
            SettingsCard(title = "重修警告") {
                ToggleLine("显示重修警告", settings.showRetakeWarning) { onUpdateSettings(settings.copy(showRetakeWarning = it)) }
                Text("始终显示，或达到所选等级及以上时显示", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ChoiceChips(RETAKE_LEVELS, settings.retakeWarningMinLevel) { onUpdateSettings(settings.copy(retakeWarningMinLevel = it)) }
                AlphaSetting("提示背景透明度", settings.retakeWarningAlpha) { onUpdateSettings(settings.copy(retakeWarningAlpha = it)) }
            }
            SettingsCard(title = "风险提示") {
                ToggleLine("显示风险提示", settings.showRiskWarning) { onUpdateSettings(settings.copy(showRiskWarning = it)) }
                Text("始终显示，或达到所选等级及以上时显示", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ChoiceChips(RISK_LEVELS, settings.riskWarningMinLevel) { onUpdateSettings(settings.copy(riskWarningMinLevel = it)) }
                AlphaSetting("提示背景透明度", settings.riskWarningAlpha) { onUpdateSettings(settings.copy(riskWarningAlpha = it)) }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
private fun AlphaSetting(title: String, value: Float, onChange: (Float) -> Unit) {
    BarSliderSettingRow(
        title = title,
        valueLabel = "${(value * 100).roundToInt()}%",
        value = value.coerceIn(0f, 1f),
        valueRange = 0f..1f,
        onValueChange = onChange
    )
}

@Composable
private fun ToggleLine(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun ChoiceChips(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { (value, label) ->
            FilterChip(selected = selected == value, onClick = { onSelect(value) }, label = { Text(label) })
        }
    }
}
