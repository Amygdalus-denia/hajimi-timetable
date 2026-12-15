package com.campus.timetable.ui.course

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.campus.timetable.data.local.dao.CourseWithSchedules
import com.campus.timetable.data.local.entity.AttendanceRecordEntity
import com.campus.timetable.data.local.entity.CourseEntity
import com.campus.timetable.data.local.entity.CourseScheduleEntity
import com.campus.timetable.domain.RetakeWarningCalculator
import com.campus.timetable.ui.schedule.parseWeeks

private val ROLL_CALL_OPTIONS = listOf(
    "UNEDITED" to "未编辑",
    "QR_CODE" to "二维码",
    "FACE_ID" to "人脸识别",
    "MANUAL" to "人工点名"
)

private val RISK_LEVEL_OPTIONS = listOf(
    "UNEDITED" to "未编辑",
    "SAFE" to "安全",
    "NORMAL" to "一般",
    "DANGER" to "危",
    "HIGH_DANGER" to "高危"
)

private val DAY_LABELS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CourseEditorScreen(
    timetableId: Long,
    totalWeeks: Int,
    periodsPerDay: Int,
    existingCourseNames: List<String>,
    initialData: CourseWithSchedules?,
    attendanceRecords: List<AttendanceRecordEntity> = emptyList(),
    onClearPendingLeave: (Long) -> Unit = {},
    onBack: () -> Unit,
    onSave: (CourseEntity, List<CourseScheduleEntity>) -> Unit
) {
    val isEditMode = initialData != null

    var name by remember(initialData) { mutableStateOf(initialData?.course?.name ?: "") }
    var colorHex by remember(initialData) { mutableStateOf(initialData?.course?.colorHex ?: "#1D4ED8") }
    var defaultTeacher by remember(initialData) { mutableStateOf(initialData?.course?.defaultTeacher ?: "") }
    var defaultLocation by remember(initialData) { mutableStateOf(initialData?.course?.defaultLocation ?: "") }
    var creditsText by remember(initialData) { mutableStateOf(initialData?.course?.credits?.toString() ?: "") }
    var notes by remember(initialData) { mutableStateOf(initialData?.course?.notes ?: "") }
    var rollCallType by remember(initialData) { mutableStateOf(initialData?.course?.rollCallType ?: "UNEDITED") }
    var skipRiskLevel by remember(initialData) { mutableStateOf(initialData?.course?.skipRiskLevel ?: "UNEDITED") }

    val schedules = remember(initialData) {
        mutableStateListOf<CourseScheduleEntity>().apply {
            if (initialData != null && initialData.schedules.isNotEmpty()) {
                addAll(initialData.schedules)
            } else {
                add(
                    CourseScheduleEntity(
                        courseId = 0L,
                        dayOfWeek = 1,
                        startPeriod = 1,
                        endPeriod = 2.coerceAtMost(periodsPerDay),
                        weeksJson = (1..16.coerceAtMost(totalWeeks)).toList().toString(),
                        weekType = "ALL",
                        location = "",
                        teacher = ""
                    )
                )
            }
        }
    }

    var errorMessage by remember { mutableStateOf<String?>(null) }
    var editingSlotIndex by remember { mutableStateOf<Int?>(null) }
    var showSlotDialog by remember { mutableStateOf(false) }
    var showAllCoursesDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isEditMode) "编辑课程" else "添加课程") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            val trimmedName = name.trim()
                            if (trimmedName.isEmpty()) {
                                errorMessage = "请先填写课程名称"
                                return@TextButton
                            }
                            if (schedules.isEmpty()) {
                                errorMessage = "请至少添加一个上课时间段"
                                return@TextButton
                            }
                            val parsedCredits = creditsText.trim().toFloatOrNull()
                            val courseEntity = (initialData?.course ?: CourseEntity(
                                timetableId = timetableId,
                                name = trimmedName
                            )).copy(
                                name = trimmedName,
                                colorHex = colorHex,
                                defaultTeacher = defaultTeacher.trim(),
                                defaultLocation = defaultLocation.trim(),
                                credits = parsedCredits,
                                notes = notes.trim(),
                                rollCallType = rollCallType,
                                skipRiskLevel = skipRiskLevel
                            )
                            val finalSchedules = schedules.map { slot ->
                                slot.copy(
                                    location = slot.location.ifBlank { defaultLocation.trim() },
                                    teacher = slot.teacher.ifBlank { defaultTeacher.trim() }
                                )
                            }
                            onSave(courseEntity, finalSchedules)
                        }
                    ) {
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
            if (errorMessage != null) {
                Text(
                    text = errorMessage!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    errorMessage = null
                },
                label = { Text("课程名称 *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // 紧凑 3 行快速选择（2 列 × 最多 3 行；超出 5 门自动收进「其他课程 ›」二级菜单）
            if (existingCourseNames.isNotEmpty()) {
                val hasMoreCourses = existingCourseNames.size > 5
                val visibleNames = if (hasMoreCourses) existingCourseNames.take(5) else existingCourseNames
                val gridItems: List<String?> = buildList {
                    addAll(visibleNames)
                    if (hasMoreCourses) add(null) // null 表示「其他课程」入口
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "从已有课程快速选择",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        gridItems.chunked(2).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rowItems.forEach { itemName ->
                                    if (itemName != null) {
                                        val selected = name == itemName
                                        CompactCourseSelectChip(
                                            text = itemName,
                                            selected = selected,
                                            isMoreButton = false,
                                            modifier = Modifier.weight(1f),
                                            onClick = {
                                                name = itemName
                                                errorMessage = null
                                            }
                                        )
                                    } else {
                                        CompactCourseSelectChip(
                                            text = "其他课程 (${existingCourseNames.size})",
                                            selected = false,
                                            isMoreButton = true,
                                            modifier = Modifier.weight(1f),
                                            onClick = { showAllCoursesDialog = true }
                                        )
                                    }
                                }
                                if (rowItems.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("课程卡片颜色", style = MaterialTheme.typography.titleSmall)
                CourseColorPicker(selectedHex = colorHex, onColorSelected = { colorHex = it })
            }

            // 教师、地点、学分、备注逐行排布，避免拥挤
            OutlinedTextField(
                value = defaultTeacher,
                onValueChange = { defaultTeacher = it },
                label = { Text("默认教师") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = defaultLocation,
                onValueChange = { defaultLocation = it },
                label = { Text("默认地点") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = creditsText,
                onValueChange = { creditsText = it },
                label = { Text("学分（可选）") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("备注（可选）") },
                minLines = 1,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider()

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("点名方式", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ROLL_CALL_OPTIONS.forEach { (code, label) ->
                        FilterChip(
                            selected = rollCallType == code,
                            onClick = { rollCallType = code },
                            label = { Text(label) }
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("旷课风险", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RISK_LEVEL_OPTIONS.forEach { (code, label) ->
                        FilterChip(
                            selected = skipRiskLevel == code,
                            onClick = { skipRiskLevel = code },
                            label = { Text(label) }
                        )
                    }
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "上课时间段 (${schedules.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                OutlinedButton(
                    onClick = {
                        editingSlotIndex = null
                        showSlotDialog = true
                    }
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("添加时间段")
                }
            }

            schedules.forEachIndexed { index, slot ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            val dayName = DAY_LABELS.getOrElse(slot.dayOfWeek - 1) { "周一" }
                            Text(
                                text = "$dayName  第 ${slot.startPeriod}-${slot.endPeriod} 节",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = formatWeeksSummary(parseWeeks(slot.weeksJson), slot.weekType),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val loc = slot.location.ifBlank { defaultLocation.ifBlank { "未填地点" } }
                            val tea = slot.teacher.ifBlank { defaultTeacher.ifBlank { "未填教师" } }
                            Text(
                                text = "$loc · $tea",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = {
                            editingSlotIndex = index
                            showSlotDialog = true
                        }) {
                            Icon(Icons.Default.Edit, contentDescription = "编辑时间段")
                        }
                        if (schedules.size > 1) {
                            IconButton(onClick = { schedules.removeAt(index) }) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "删除时间段",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            if (isEditMode) {
                HorizontalDivider()
                Text(
                    text = "考勤记录 (${attendanceRecords.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (attendanceRecords.isEmpty()) {
                    Text(
                        text = "暂无异常考勤记录",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    attendanceRecords.forEach { rec ->
                        val (statusText, statusColor) = when (rec.status) {
                            RetakeWarningCalculator.STATUS_ABSENT -> "旷课" to Color(0xFFF97316)
                            RetakeWarningCalculator.STATUS_LEAVE_PENDING_CLEAR -> "待销假" to Color(0xFF3B82F6)
                            RetakeWarningCalculator.STATUS_LEAVE_CLEARED -> "已销假" to Color(0xFF10B981)
                            else -> "普通请假" to Color(0xFF10B981)
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "第 ${rec.weekNumber} 周 · $statusText (${rec.periodCount}课时)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = statusColor
                                    )
                                    Text(
                                        text = rec.date,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (rec.status == RetakeWarningCalculator.STATUS_LEAVE_PENDING_CLEAR) {
                                    Button(onClick = { onClearPendingLeave(rec.id) }) {
                                        Text("销假")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    // 二级菜单：展示所有已有课程供选择
    if (showAllCoursesDialog) {
        var searchQuery by remember { mutableStateOf("") }
        val filteredNames = remember(existingCourseNames, searchQuery) {
            val q = searchQuery.trim()
            if (q.isEmpty()) existingCourseNames else existingCourseNames.filter { it.contains(q, ignoreCase = true) }
        }
        AlertDialog(
            onDismissRequest = { showAllCoursesDialog = false },
            title = { Text("选择已有课程 (${existingCourseNames.size})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("筛选课程名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (filteredNames.isEmpty()) {
                            Text(
                                text = "未找到匹配的课程",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        } else {
                            filteredNames.forEach { courseName ->
                                val selected = name == courseName
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            name = courseName
                                            errorMessage = null
                                            showAllCoursesDialog = false
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = courseName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = "已选中",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAllCoursesDialog = false }) { Text("关闭") }
            }
        )
    }

    if (showSlotDialog) {
        val currentSlot = editingSlotIndex?.let { schedules[it] }
        ScheduleSlotDialog(
            initialSlot = currentSlot,
            totalWeeks = totalWeeks,
            periodsPerDay = periodsPerDay,
            onDismiss = { showSlotDialog = false },
            onConfirm = { updatedSlot ->
                val idx = editingSlotIndex
                if (idx != null) {
                    schedules[idx] = updatedSlot
                } else {
                    schedules.add(updatedSlot)
                }
                showSlotDialog = false
            }
        )
    }
}

@Composable
private fun CompactCourseSelectChip(
    text: String,
    selected: Boolean,
    isMoreButton: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bgColor = when {
        selected -> MaterialTheme.colorScheme.primaryContainer
        isMoreButton -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }
    val borderColor = when {
        selected -> MaterialTheme.colorScheme.primary
        isMoreButton -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val textColor = when {
        selected -> MaterialTheme.colorScheme.onPrimaryContainer
        isMoreButton -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(8.dp),
        color = bgColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = text,
                color = textColor,
                fontSize = 13.sp,
                fontWeight = if (selected || isMoreButton) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isMoreButton) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "展开全部课程",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleSlotDialog(
    initialSlot: CourseScheduleEntity?,
    totalWeeks: Int,
    periodsPerDay: Int,
    onDismiss: () -> Unit,
    onConfirm: (CourseScheduleEntity) -> Unit
) {
    val parsedInitialWeeks = remember(initialSlot) {
        if (initialSlot != null) parseWeeks(initialSlot.weeksJson) else (1..16.coerceAtMost(totalWeeks)).toSet()
    }

    var dayOfWeek by remember { mutableIntStateOf(initialSlot?.dayOfWeek ?: 1) }
    var startPeriod by remember { mutableIntStateOf(initialSlot?.startPeriod ?: 1) }
    var endPeriod by remember { mutableIntStateOf(initialSlot?.endPeriod ?: 2.coerceAtMost(periodsPerDay)) }
    var weekType by remember { mutableStateOf(initialSlot?.weekType ?: "ALL") }
    var startWeek by remember { mutableIntStateOf(parsedInitialWeeks.minOrNull() ?: 1) }
    var endWeek by remember { mutableIntStateOf(parsedInitialWeeks.maxOrNull() ?: 16.coerceAtMost(totalWeeks)) }
    val customWeeks = remember {
        mutableStateListOf<Int>().apply {
            addAll(parsedInitialWeeks.ifEmpty { (1..16.coerceAtMost(totalWeeks)).toSet() })
        }
    }
    var location by remember { mutableStateOf(initialSlot?.location ?: "") }
    var teacher by remember { mutableStateOf(initialSlot?.teacher ?: "") }
    var customStartTime by remember { mutableStateOf(initialSlot?.customStartTime ?: "") }
    var customEndTime by remember { mutableStateOf(initialSlot?.customEndTime ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialSlot == null) "添加上课时间段" else "编辑上课时间段") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("星期", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DAY_LABELS.forEachIndexed { idx, label ->
                        val d = idx + 1
                        FilterChip(
                            selected = dayOfWeek == d,
                            onClick = { dayOfWeek = d },
                            label = { Text(label) }
                        )
                    }
                }

                Text("上课节次", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NumberStepper("开始节", startPeriod, 1, periodsPerDay) {
                        startPeriod = it
                        if (endPeriod < it) endPeriod = it
                    }
                    NumberStepper("结束节", endPeriod, startPeriod, periodsPerDay) {
                        endPeriod = it
                    }
                }

                Text("周次类型", style = MaterialTheme.typography.labelLarge)
                val weekModes = listOf("ALL" to "每周", "ODD" to "单周", "EVEN" to "双周", "CUSTOM" to "自定义")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    weekModes.forEach { (code, label) ->
                        FilterChip(
                            selected = weekType == code,
                            onClick = { weekType = code },
                            label = { Text(label) }
                        )
                    }
                }

                if (weekType == "CUSTOM") {
                    Text("点击选择具体周数", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (w in 1..totalWeeks) {
                            val selected = customWeeks.contains(w)
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    if (selected && customWeeks.size > 1) customWeeks.remove(w)
                                    else if (!selected) customWeeks.add(w)
                                },
                                label = { Text("$w") }
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        NumberStepper("起始周", startWeek, 1, totalWeeks) {
                            startWeek = it
                            if (endWeek < it) endWeek = it
                        }
                        NumberStepper("结束周", endWeek, startWeek, totalWeeks) {
                            endWeek = it
                        }
                    }
                }

                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("本时段地点（留空用默认）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = teacher,
                    onValueChange = { teacher = it },
                    label = { Text("本时段教师（留空用默认）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = customStartTime,
                        onValueChange = { customStartTime = it },
                        label = { Text("开始时间(选填)") },
                        placeholder = { Text("08:00") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = customEndTime,
                        onValueChange = { customEndTime = it },
                        label = { Text("结束时间(选填)") },
                        placeholder = { Text("09:40") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val weekList = when (weekType) {
                        "ODD" -> (startWeek..endWeek).filter { it % 2 == 1 }
                        "EVEN" -> (startWeek..endWeek).filter { it % 2 == 0 }
                        "CUSTOM" -> customWeeks.distinct().sorted()
                        else -> (startWeek..endWeek).toList()
                    }.ifEmpty { listOf(startWeek) }

                    onConfirm(
                        CourseScheduleEntity(
                            id = initialSlot?.id ?: 0L,
                            courseId = initialSlot?.courseId ?: 0L,
                            dayOfWeek = dayOfWeek,
                            startPeriod = startPeriod,
                            endPeriod = endPeriod,
                            weeksJson = weekList.toString(),
                            weekType = weekType,
                            customStartTime = customStartTime.trim().ifBlank { null },
                            customEndTime = customEndTime.trim().ifBlank { null },
                            location = location.trim(),
                            teacher = teacher.trim()
                        )
                    )
                }
            ) { Text("确定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
private fun NumberStepper(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    onValueChange: (Int) -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { if (value > min) onValueChange(value - 1) }, enabled = value > min) { Text("-") }
            Text(text = value.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            TextButton(onClick = { if (value < max) onValueChange(value + 1) }, enabled = value < max) { Text("+") }
        }
    }
}

fun formatWeeksSummary(weeks: Set<Int>, weekType: String): String {
    if (weeks.isEmpty()) return "未设置周次"
    val sorted = weeks.sorted()
    val modeLabel = when (weekType) {
        "ODD" -> "单周"
        "EVEN" -> "双周"
        "CUSTOM" -> "自定义"
        else -> "每周"
    }
    return if (weekType == "CUSTOM" && sorted.size <= 8) {
        "第 ${sorted.joinToString(",")} 周 ($modeLabel)"
    } else {
        "第 ${sorted.first()}-${sorted.last()} 周 ($modeLabel，共${sorted.size}周)"
    }
}
