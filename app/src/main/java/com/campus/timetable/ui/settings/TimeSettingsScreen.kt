package com.campus.timetable.ui.settings

import android.widget.Toast
import androidx.compose.foundation.border
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.campus.timetable.data.local.TimeSchedulePreset
import com.campus.timetable.data.local.entity.TimetableEntity
import com.campus.timetable.ui.schedule.PeriodTime
import com.campus.timetable.ui.schedule.defaultPeriodTimes
import com.campus.timetable.ui.schedule.parsePeriodTimes
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

private val DURATION_PRESETS = listOf(40, 45, 50)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TimeSettingsScreen(
    timetable: TimetableEntity,
    timePresets: List<TimeSchedulePreset> = emptyList(),
    onSaveTimePreset: (String, TimetableEntity) -> Unit = { _, _ -> },
    onDeleteTimePreset: (String) -> Unit = {},
    onBack: () -> Unit,
    onSave: (TimetableEntity) -> Unit
) {
    val context = LocalContext.current
    var name by remember(timetable) { mutableStateOf(timetable.name) }
    var semesterStartDate by remember(timetable) { mutableStateOf(timetable.semesterStartDate) }
    var totalWeeks by remember(timetable) { mutableIntStateOf(timetable.totalWeeks.coerceIn(1, 30)) }
    var currentWeek by remember(timetable) { mutableIntStateOf(timetable.currentWeek.coerceIn(1, timetable.totalWeeks.coerceAtLeast(1))) }
    var periodsPerDay by remember(timetable) { mutableIntStateOf(timetable.periodsPerDay.coerceIn(6, 16)) }

    val initialPeriodTimes = remember(timetable) {
        parsePeriodTimes(timetable.periodTimesJson, timetable.periodsPerDay)
    }
    val periodTimes = remember(timetable) {
        mutableStateListOf<PeriodTime>().apply { addAll(initialPeriodTimes) }
    }

    val detectedUniformDuration = remember(initialPeriodTimes) {
        detectUniformDuration(initialPeriodTimes)
    }
    var useFixedDuration by remember(timetable) { mutableStateOf(detectedUniformDuration != null) }
    var fixedDurationMinutes by remember(timetable) { mutableIntStateOf(detectedUniformDuration ?: 45) }

    var showDatePicker by remember { mutableStateOf(false) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var editingTimeTarget by remember { mutableStateOf<Pair<Int, Boolean>?>(null) }

    fun buildCurrentTimetableSnapshot(): TimetableEntity {
        val jsonArr = JSONArray()
        periodTimes.forEach { pt ->
            jsonArr.put(
                JSONObject().apply {
                    put("period", pt.period)
                    put("startTime", pt.startTime)
                    put("endTime", pt.endTime)
                }
            )
        }
        return timetable.copy(
            name = name.trim().ifBlank { "默认课表" },
            semesterStartDate = semesterStartDate,
            totalWeeks = totalWeeks,
            currentWeek = currentWeek.coerceIn(1, totalWeeks),
            periodsPerDay = periodsPerDay,
            periodTimesJson = jsonArr.toString()
        )
    }

    fun applyFixedDurationToAll(durationMin: Int) {
        for (i in periodTimes.indices) {
            val pt = periodTimes[i]
            periodTimes[i] = pt.copy(endTime = addMinutesToTime(pt.startTime, durationMin))
        }
    }

    fun resizePeriodTimes(newCount: Int) {
        val defaults = defaultPeriodTimes(newCount)
        while (periodTimes.size < newCount) {
            val added = defaults[periodTimes.size]
            periodTimes.add(
                if (useFixedDuration) {
                    added.copy(endTime = addMinutesToTime(added.startTime, fixedDurationMinutes))
                } else {
                    added
                }
            )
        }
        while (periodTimes.size > newCount) {
            periodTimes.removeAt(periodTimes.lastIndex)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("时间设置") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(onClick = { showSavePresetDialog = true }) {
                        Text("存为模板", fontSize = 13.sp)
                    }
                    TextButton(onClick = { onSave(buildCurrentTimetableSnapshot()) }) {
                        Text("保存", fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (timePresets.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "已保存的时间设置（点击一键套用）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        timePresets.forEach { preset ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                modifier = Modifier.clickable {
                                    if (preset.semesterStartDate.isNotBlank()) {
                                        semesterStartDate = preset.semesterStartDate
                                    }
                                    totalWeeks = preset.totalWeeks.coerceIn(1, 30)
                                    currentWeek = calculateCurrentWeekFromSystemDate(semesterStartDate, totalWeeks)
                                    periodsPerDay = preset.periodsPerDay.coerceIn(6, 16)
                                    val parsed = parsePeriodTimes(preset.periodTimesJson, periodsPerDay)
                                    periodTimes.clear()
                                    periodTimes.addAll(parsed)
                                    val uniform = detectUniformDuration(parsed)
                                    useFixedDuration = uniform != null
                                    if (uniform != null) fixedDurationMinutes = uniform
                                    Toast.makeText(context, "已套用「${preset.name}」，请点右上角保存", Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(preset.name, style = MaterialTheme.typography.labelMedium)
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "删除模板",
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .clickable { onDeleteTimePreset(preset.id) }
                                            .padding(1.dp),
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("课表名称") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text("学期开始日期", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "修改后将按系统今天日期自动换算当前周",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                CompactTimeBox(
                    text = semesterStartDate,
                    onClick = { showDatePicker = true }
                )
            }

            HorizontalDivider()

            SettingStepperRow(
                title = "修改当前周",
                subtitle = "当前处于第 $currentWeek 周（共 $totalWeeks 周）",
                value = currentWeek,
                min = 1,
                max = totalWeeks,
                onChange = { currentWeek = it }
            )

            SettingStepperRow(
                title = "学期总周数",
                subtitle = "支持 1 ~ 30 周",
                value = totalWeeks,
                min = 1,
                max = 30,
                onChange = {
                    totalWeeks = it
                    if (currentWeek > it) currentWeek = it
                }
            )

            SettingStepperRow(
                title = "每天课程节数",
                subtitle = "支持 6 ~ 16 节",
                value = periodsPerDay,
                min = 6,
                max = 16,
                onChange = {
                    periodsPerDay = it
                    resizePeriodTimes(it)
                }
            )

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("上课时间段", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                TextButton(
                    onClick = {
                        periodTimes.clear()
                        periodTimes.addAll(defaultPeriodTimes(periodsPerDay))
                        if (useFixedDuration) {
                            applyFixedDurationToAll(fixedDurationMinutes)
                        }
                    }
                ) {
                    Text("恢复默认作息")
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "每节课固定时长",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (useFixedDuration) {
                                    "仅设置上课时间，下课自动延后 $fixedDurationMinutes 分钟"
                                } else {
                                    "可为每节课分别自定义上下课时间"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = useFixedDuration,
                            onCheckedChange = { enabled ->
                                useFixedDuration = enabled
                                if (enabled) {
                                    applyFixedDurationToAll(fixedDurationMinutes)
                                }
                            },
                            modifier = Modifier.scale(0.78f)
                        )
                    }

                    if (useFixedDuration) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                DURATION_PRESETS.forEach { preset ->
                                    FilterChip(
                                        selected = fixedDurationMinutes == preset,
                                        onClick = {
                                            fixedDurationMinutes = preset
                                            applyFixedDurationToAll(preset)
                                        },
                                        label = { Text("${preset}分", fontSize = 12.sp) }
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = {
                                        val next = (fixedDurationMinutes - 5).coerceAtLeast(20)
                                        fixedDurationMinutes = next
                                        applyFixedDurationToAll(next)
                                    },
                                    enabled = fixedDurationMinutes > 20
                                ) { Text("-") }
                                Text(
                                    text = "${fixedDurationMinutes}分",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                TextButton(
                                    onClick = {
                                        val next = (fixedDurationMinutes + 5).coerceAtMost(120)
                                        fixedDurationMinutes = next
                                        applyFixedDurationToAll(next)
                                    },
                                    enabled = fixedDurationMinutes < 120
                                ) { Text("+") }
                            }
                        }
                    }
                }
            }

            periodTimes.forEachIndexed { index, pt ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "第 ${pt.period} 节",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CompactTimeBox(
                                text = pt.startTime,
                                width = 68.dp,
                                onClick = { editingTimeTarget = index to true }
                            )
                            Text("~", style = MaterialTheme.typography.bodySmall)
                            if (useFixedDuration) {
                                Box(
                                    modifier = Modifier.width(68.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = pt.endTime,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                CompactTimeBox(
                                    text = pt.endTime,
                                    width = 68.dp,
                                    onClick = { editingTimeTarget = index to false }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showSavePresetDialog) {
        var presetName by remember { mutableStateOf("作息模板 ${timePresets.size + 1}") }
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            title = { Text("保存当前时间设置") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("将保存当前学期日期、总周数、节数与全天作息时间，方便日后一键套用。")
                    OutlinedTextField(
                        value = presetName,
                        onValueChange = { presetName = it },
                        label = { Text("模板名称（如：冬令时作息）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveTimePreset(presetName, buildCurrentTimetableSnapshot())
                        showSavePresetDialog = false
                        Toast.makeText(context, "时间设置模板已保存", Toast.LENGTH_SHORT).show()
                    }
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }) { Text("取消") }
            }
        )
    }

    if (showDatePicker) {
        val initUtc = remember(semesterStartDate) {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val cal = Calendar.getInstance()
            try {
                sdf.parse(semesterStartDate)?.let { cal.time = it }
            } catch (_: Exception) {
            }
            Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                set(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }
        val state = rememberDatePickerState(initialSelectedDateMillis = initUtc)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { millis ->
                            val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = millis }
                            val newDate = String.format(
                                Locale.getDefault(),
                                "%04d-%02d-%02d",
                                utc.get(Calendar.YEAR),
                                utc.get(Calendar.MONTH) + 1,
                                utc.get(Calendar.DAY_OF_MONTH)
                            )
                            semesterStartDate = newDate
                            val autoWeek = calculateCurrentWeekFromSystemDate(newDate, totalWeeks)
                            currentWeek = autoWeek
                            Toast.makeText(context, "已根据今天日期自动更新为第 $autoWeek 周", Toast.LENGTH_SHORT).show()
                        }
                        showDatePicker = false
                    }
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("取消") }
            }
        ) {
            DatePicker(state = state)
        }
    }

    val timeTarget = editingTimeTarget
    if (timeTarget != null) {
        val (idx, isStart) = timeTarget
        val currentStr = if (isStart) periodTimes[idx].startTime else periodTimes[idx].endTime
        val parts = currentStr.split(":")
        val initH = parts.getOrNull(0)?.toIntOrNull() ?: 8
        val initM = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val tpState = rememberTimePickerState(initialHour = initH, initialMinute = initM, is24Hour = true)

        AlertDialog(
            onDismissRequest = { editingTimeTarget = null },
            title = { Text("第 ${periodTimes[idx].period} 节 ${if (isStart) "上课" else "下课"}时间") },
            text = { TimePicker(state = tpState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val formatted = String.format(Locale.getDefault(), "%02d:%02d", tpState.hour, tpState.minute)
                        val old = periodTimes[idx]
                        periodTimes[idx] = if (isStart) {
                            if (useFixedDuration) {
                                old.copy(
                                    startTime = formatted,
                                    endTime = addMinutesToTime(formatted, fixedDurationMinutes)
                                )
                            } else {
                                old.copy(startTime = formatted)
                            }
                        } else {
                            old.copy(endTime = formatted)
                        }
                        editingTimeTarget = null
                    }
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { editingTimeTarget = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun CompactTimeBox(
    text: String,
    width: Dp? = null,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(6.dp)
    Surface(
        modifier = Modifier
            .then(if (width != null) Modifier.width(width) else Modifier)
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), shape)
            .clickable { onClick() },
        shape = shape,
        color = MaterialTheme.colorScheme.surface
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1
            )
        }
    }
}

private fun calculateCurrentWeekFromSystemDate(startDateStr: String, totalWeeks: Int): Int {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    val parsed = try {
        sdf.parse(startDateStr)
    } catch (_: Exception) {
        null
    } ?: return 1

    val startCal = Calendar.getInstance().apply {
        time = parsed
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val todayCal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val diffDays = ((todayCal.timeInMillis - startCal.timeInMillis) / 86_400_000.0).roundToInt()
    val week = if (diffDays >= 0) (diffDays / 7) + 1 else 1
    return week.coerceIn(1, totalWeeks.coerceAtLeast(1))
}

private fun parseMinutesOfDay(timeStr: String): Int? {
    val parts = timeStr.split(":")
    val h = parts.getOrNull(0)?.toIntOrNull() ?: return null
    val m = parts.getOrNull(1)?.toIntOrNull() ?: return null
    return h * 60 + m
}

private fun addMinutesToTime(startTime: String, durationMinutes: Int): String {
    val startMin = parseMinutesOfDay(startTime) ?: (8 * 60)
    val endMin = (startMin + durationMinutes).coerceAtMost(23 * 60 + 59)
    return String.format(Locale.getDefault(), "%02d:%02d", endMin / 60, endMin % 60)
}

private fun detectUniformDuration(list: List<PeriodTime>): Int? {
    if (list.isEmpty()) return null
    val durations = list.mapNotNull { pt ->
        val s = parseMinutesOfDay(pt.startTime)
        val e = parseMinutesOfDay(pt.endTime)
        if (s != null && e != null && e > s) e - s else null
    }
    if (durations.size != list.size) return null
    val first = durations.first()
    return if (first in 20..120 && durations.all { it == first }) first else null
}

@Composable
private fun SettingStepperRow(
    title: String,
    subtitle: String,
    value: Int,
    min: Int,
    max: Int,
    onChange: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { if (value > min) onChange(value - 1) }, enabled = value > min) { Text("-") }
            Text(text = value.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            TextButton(onClick = { if (value < max) onChange(value + 1) }, enabled = value < max) { Text("+") }
        }
    }
}
