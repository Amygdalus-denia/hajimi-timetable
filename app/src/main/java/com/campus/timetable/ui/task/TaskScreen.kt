package com.campus.timetable.ui.task

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.campus.timetable.data.local.entity.CourseEntity
import com.campus.timetable.data.local.entity.AppSettingsEntity
import com.campus.timetable.data.local.entity.TaskEntity
import com.campus.timetable.data.local.entity.TimetableEntity
import com.campus.timetable.ui.schedule.parseColorSafe
import java.util.Calendar
import java.util.TimeZone

@Composable
fun TaskScreen(
    uiState: TaskUiState,
    settings: AppSettingsEntity = AppSettingsEntity(),
    onTaskClick: (TaskDisplayItem) -> Unit,
    onCompleteTask: (Long) -> Unit,
    onRestoreCompletedTask: (Long) -> Unit,
    onRestoreDeletedTask: (Long) -> Unit,
    onEditTask: (TaskEntity) -> Unit,
    onDeleteTask: (Long) -> Unit
) {
    val context = LocalContext.current
    val backgroundBitmap = remember(settings.backgroundType, settings.backgroundValue) {
        if (settings.backgroundType == "IMAGE" && settings.backgroundValue.isNotBlank()) {
            try {
                context.contentResolver.openInputStream(Uri.parse(settings.backgroundValue))?.use {
                    BitmapFactory.decodeStream(it)?.asImageBitmap()
                }
            } catch (_: Exception) {
                null
            }
        }
        else null
    }
    val backgroundColor = parseColorSafe(settings.backgroundValue, Color(0xFFF7F9FC))
    val taskCardColor = parseColorSafe(settings.taskCardColorHex, Color(0xFFEAF2FF))
        .copy(alpha = settings.taskCardAlpha.coerceIn(0f, 1f))

    Box(modifier = Modifier.fillMaxSize().background(backgroundColor)) {
        if (backgroundBitmap != null) {
            Image(
                bitmap = backgroundBitmap,
                contentDescription = "自定义任务背景",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (uiState.items.isEmpty()) {
            val emptyHint = when (uiState.listMode) {
                TaskListMode.ACTIVE -> "暂无待办任务，点击右上角 + 添加任务"
                TaskListMode.COMPLETED -> "暂无已完成任务"
                TaskListMode.DELETED -> "回收站为空"
            }
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = emptyHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(items = uiState.items, key = { it.task.id }) { item ->
                    TaskCardItem(
                        item = item,
                        listMode = uiState.listMode,
                        cardBackgroundColor = taskCardColor,
                        onClick = { onTaskClick(item) },
                        onComplete = { onCompleteTask(item.task.id) },
                        onRestoreCompleted = { onRestoreCompletedTask(item.task.id) },
                        onRestoreDeleted = { onRestoreDeletedTask(item.task.id) },
                        onEdit = { onEditTask(item.task) },
                        onDelete = { onDeleteTask(item.task.id) }
                    )
                }
            }
        }
    }
}

/**
 * 规范 7.2 & 7.3：统一尺寸圆角矩形任务卡片 + 左上角红色三角形「逾」字角标
 */
@Composable
private fun TaskCardItem(
    item: TaskDisplayItem,
    listMode: TaskListMode,
    cardBackgroundColor: Color,
    onClick: () -> Unit,
    onComplete: () -> Unit,
    onRestoreCompleted: () -> Unit,
    onRestoreDeleted: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(106.dp) // 统一卡片高度
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = cardBackgroundColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // 规范 7.3：逾期未完成任务，左上角显示红色三角形角标 + 白色「逾」字（不整卡变红）
            if (item.isOverdue) {
                OverdueCornerBadge(
                    modifier = Modifier.align(Alignment.TopStart)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.task.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = if (item.isOverdue) 18.dp else 0.dp)
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccessTime,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = if (item.isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatDeadlineFull(item.task.deadlineMillis),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (item.isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!item.courseName.isNullOrBlank()) {
                            val chipColor = parseColorSafe(item.courseColorHex ?: "#3B82F6", Color(0xFF3B82F6))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = chipColor.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = item.courseName,
                                    color = chipColor,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = "自定义任务",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                // 右侧操作按钮区
                when (listMode) {
                    TaskListMode.ACTIVE -> {
                        IconButton(onClick = onComplete) {
                            Icon(
                                imageVector = Icons.Default.CheckCircleOutline,
                                contentDescription = "标记完成",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Box {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "更多操作")
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("编辑") },
                                    onClick = {
                                        menuExpanded = false
                                        onEdit()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("删除", color = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        menuExpanded = false
                                        onDelete()
                                    }
                                )
                            }
                        }
                    }
                    TaskListMode.COMPLETED -> {
                        TextButton(onClick = onRestoreCompleted) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("恢复")
                        }
                    }
                    TaskListMode.DELETED -> {
                        TextButton(onClick = onRestoreDeleted) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("恢复")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverdueCornerBadge(modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(34.dp)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val path = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, 0f)
                lineTo(0f, size.height)
                close()
            }
            drawPath(path = path, color = Color(0xFFEF4444))
        }
        Text(
            text = "逾",
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 4.dp, top = 2.dp)
        )
    }
}

/**
 * 规范 7.1：添加/编辑任务弹窗（支持自定义任务 & 课程任务）
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditorDialog(
    isCourseTask: Boolean,
    initialTask: TaskEntity?,
    timetables: List<TimetableEntity>,
    courses: List<CourseEntity>,
    onDismiss: () -> Unit,
    onSave: (TaskEntity) -> Unit
) {
    val defaultTimetableId = initialTask?.timetableId
        ?: timetables.firstOrNull { it.isCurrent }?.id
        ?: timetables.firstOrNull()?.id

    var selectedTimetableId by remember { mutableStateOf(if (isCourseTask) defaultTimetableId else null) }
    val filteredCourses = remember(courses, selectedTimetableId) {
        if (selectedTimetableId == null) emptyList() else courses.filter { it.timetableId == selectedTimetableId }
    }
    var selectedCourseId by remember(selectedTimetableId) {
        mutableStateOf(
            if (isCourseTask) {
                initialTask?.courseId?.takeIf { id -> filteredCourses.any { it.id == id } }
                    ?: filteredCourses.firstOrNull()?.id
            } else {
                null
            }
        )
    }

    var title by remember { mutableStateOf(initialTask?.title ?: "") }
    var description by remember { mutableStateOf(initialTask?.description ?: "") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val initialCal = remember(initialTask) {
        Calendar.getInstance().apply {
            if (initialTask != null) {
                timeInMillis = initialTask.deadlineMillis
            } else {
                add(Calendar.HOUR_OF_DAY, 2)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
        }
    }
    var year by remember { mutableIntStateOf(initialCal.get(Calendar.YEAR)) }
    var month by remember { mutableIntStateOf(initialCal.get(Calendar.MONTH)) }
    var day by remember { mutableIntStateOf(initialCal.get(Calendar.DAY_OF_MONTH)) }
    var hour by remember { mutableIntStateOf(initialCal.get(Calendar.HOUR_OF_DAY)) }
    var minute by remember { mutableIntStateOf(initialCal.get(Calendar.MINUTE)) }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val currentDeadlineMillis = remember(year, month, day, hour, minute) {
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = when {
                    initialTask != null -> "编辑任务"
                    isCourseTask -> "添加课程任务"
                    else -> "添加自定义任务"
                }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (errorText != null) {
                    Text(text = errorText!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                // 课程任务：仅在有多个课表时展示课表选择，单个课表自动跳过（规范 7.1）
                if (isCourseTask) {
                    if (timetables.size > 1) {
                        Text("选择课表", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            timetables.forEach { tt ->
                                FilterChip(
                                    selected = selectedTimetableId == tt.id,
                                    onClick = { selectedTimetableId = tt.id },
                                    label = { Text(tt.name) }
                                )
                            }
                        }
                    }

                    Text("选择课程 *", style = MaterialTheme.typography.labelLarge)
                    if (filteredCourses.isEmpty()) {
                        Text(
                            text = "当前课表暂无课程，请先添加课程或改建自定义任务",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            filteredCourses.forEach { course ->
                                FilterChip(
                                    selected = selectedCourseId == course.id,
                                    onClick = {
                                        selectedCourseId = course.id
                                        errorText = null
                                    },
                                    label = { Text(course.name) }
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        errorText = null
                    },
                    label = { Text(if (isCourseTask) "任务名称 *" else "标题 *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(if (isCourseTask) "任务详情" else "正文") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("截止时间", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(formatDateOnly(currentDeadlineMillis))
                    }
                    OutlinedButton(
                        onClick = { showTimePicker = true },
                        modifier = Modifier.weight(0.8f)
                    ) {
                        Text(formatTimeOnly(currentDeadlineMillis))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedTitle = title.trim()
                    if (trimmedTitle.isEmpty()) {
                        errorText = "请填写任务标题"
                        return@Button
                    }
                    if (isCourseTask && selectedCourseId == null) {
                        errorText = "请选择关联课程"
                        return@Button
                    }
                    val entity = (initialTask ?: TaskEntity(
                        title = trimmedTitle,
                        deadlineMillis = currentDeadlineMillis
                    )).copy(
                        timetableId = if (isCourseTask) selectedTimetableId else null,
                        courseId = if (isCourseTask) selectedCourseId else null,
                        title = trimmedTitle,
                        description = description.trim(),
                        deadlineMillis = currentDeadlineMillis
                    )
                    onSave(entity)
                }
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )

    if (showDatePicker) {
        val utcInitMillis = remember(year, month, day) {
            Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month)
                set(Calendar.DAY_OF_MONTH, day)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = utcInitMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = millis
                            }
                            year = utcCal.get(Calendar.YEAR)
                            month = utcCal.get(Calendar.MONTH)
                            day = utcCal.get(Calendar.DAY_OF_MONTH)
                        }
                        showDatePicker = false
                    }
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("取消") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = hour,
            initialMinute = minute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("选择截止时间") },
            text = { TimePicker(state = timePickerState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        hour = timePickerState.hour
                        minute = timePickerState.minute
                        showTimePicker = false
                    }
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("取消") }
            }
        )
    }
}

/**
 * 任务详情半屏弹窗（点击任务列表卡片或课表联动任务卡片时弹出）
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskDetailBottomSheet(
    item: TaskDisplayItem,
    onDismiss: () -> Unit,
    onComplete: () -> Unit,
    onRestoreCompleted: () -> Unit,
    onRestoreDeleted: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = item.task.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (item.isOverdue) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xFFEF4444)
                    ) {
                        Text(
                            text = "已逾期",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Text(
                text = "截止时间：${formatDeadlineFull(item.task.deadlineMillis)}",
                style = MaterialTheme.typography.bodyMedium,
                color = if (item.isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )

            if (!item.courseName.isNullOrBlank()) {
                Text(
                    text = "关联课程：${item.courseName}",
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            if (item.task.description.isNotBlank()) {
                HorizontalDivider()
                Text(
                    text = item.task.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                when {
                    item.task.isDeleted -> {
                        Button(onClick = onRestoreDeleted) { Text("从回收站恢复") }
                    }
                    item.task.isCompleted -> {
                        Button(onClick = onRestoreCompleted) { Text("恢复为未完成") }
                    }
                    else -> {
                        TextButton(onClick = onDelete) {
                            Text("删除", color = MaterialTheme.colorScheme.error)
                        }
                        OutlinedButton(
                            onClick = onEdit,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        ) {
                            Text("编辑")
                        }
                        Button(
                            onClick = onComplete,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Text("标记完成")
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
