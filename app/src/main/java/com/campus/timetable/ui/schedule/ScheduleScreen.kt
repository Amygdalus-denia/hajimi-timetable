package com.campus.timetable.ui.schedule

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.campus.timetable.data.local.entity.AttendanceRecordEntity
import com.campus.timetable.data.local.entity.AppSettingsEntity
import com.campus.timetable.data.local.entity.TaskEntity
import com.campus.timetable.domain.AttendanceRuleConfig
import com.campus.timetable.domain.CourseLeaveOverride
import com.campus.timetable.domain.RetakeWarningCalculator
import com.campus.timetable.domain.RetakeWarningLevel
import java.util.Calendar

private val TASK_CARD_BG = Color(0xFFFFF1F2)
private val TASK_CARD_BORDER = Color(0xFFE11D48)
private val TASK_CARD_TEXT = Color(0xFF9F1239)
private val TASK_CARD_HEIGHT_DP = 36.dp

@Composable
fun ScheduleScreen(
    uiState: ScheduleUiState,
    attendanceRecords: List<AttendanceRecordEntity> = emptyList(),
    attendanceRule: AttendanceRuleConfig = RetakeWarningCalculator.activeRule,
    courseLeaveOverrides: Map<Long, CourseLeaveOverride> = RetakeWarningCalculator.courseLeaveOverrides,
    onWeekChanged: (Int) -> Unit,
    onJumpToCurrentWeek: () -> Unit,
    onCourseClick: (DisplayCourseCard) -> Unit,
    onTaskClick: (TaskEntity) -> Unit,
    onInsertSampleCourses: () -> Unit,
    acrylicBarsEnabled: Boolean = true,
    cardShadowsEnabled: Boolean = true,
    drawBackground: Boolean = true
) {
    val timetable = uiState.timetable
    val totalWeeks = (timetable?.totalWeeks ?: 20).coerceAtLeast(1)
    val viewingWeek = uiState.viewingWeek.coerceIn(1, totalWeeks)
    val settings = uiState.settings

    val latestViewingWeek by rememberUpdatedState(viewingWeek)
    val latestTotalWeeks by rememberUpdatedState(totalWeeks)
    val latestOnWeekChanged by rememberUpdatedState(onWeekChanged)

    val warningLevelByCourseId = remember(
        uiState.coursesWithSchedules,
        attendanceRecords,
        attendanceRule,
        courseLeaveOverrides
    ) {
        val recordsByCourse = attendanceRecords.groupBy { it.courseId }
        uiState.coursesWithSchedules.associate { item ->
            val effectiveRule = RetakeWarningCalculator.resolveRuleForCourse(item.course.id, attendanceRule)
            val summary = RetakeWarningCalculator.summarize(
                schedules = item.schedules,
                records = recordsByCourse[item.course.id].orEmpty(),
                rule = effectiveRule
            )
            item.course.id to summary.warningLevel
        }
    }

    val context = LocalContext.current
    val backgroundBitmap = remember(settings.backgroundType, settings.backgroundValue, drawBackground) {
        if (drawBackground && settings.backgroundType == "IMAGE" && settings.backgroundValue.isNotBlank()) {
            try {
                context.contentResolver.openInputStream(Uri.parse(settings.backgroundValue))?.use {
                    BitmapFactory.decodeStream(it)?.asImageBitmap()
                }
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
    }

    val bgColor = parseColorSafe(settings.backgroundValue, Color(0xFFF7F9FC))
    val swipeThresholdPx = with(LocalDensity.current) { 52.dp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (drawBackground) bgColor else Color.Transparent)
            .pointerInput(swipeThresholdPx) {
                var totalDragX = 0f
                detectHorizontalDragGestures(
                    onDragStart = { totalDragX = 0f },
                    onDragCancel = { totalDragX = 0f },
                    onHorizontalDrag = { _, dragAmount ->
                        totalDragX += dragAmount
                    },
                    onDragEnd = {
                        when {
                            totalDragX <= -swipeThresholdPx && latestViewingWeek < latestTotalWeeks -> {
                                latestOnWeekChanged(latestViewingWeek + 1)
                            }
                            totalDragX >= swipeThresholdPx && latestViewingWeek > 1 -> {
                                latestOnWeekChanged(latestViewingWeek - 1)
                            }
                        }
                        totalDragX = 0f
                    }
                )
            }
    ) {
        if (drawBackground && backgroundBitmap != null) {
            Image(
                bitmap = backgroundBitmap,
                contentDescription = "自定义课表背景",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        AnimatedContent(
            targetState = viewingWeek,
            transitionSpec = {
                if (targetState > initialState) {
                    (slideInHorizontally(animationSpec = tween(220)) { w -> w / 3 } + fadeIn(tween(220)))
                        .togetherWith(
                            slideOutHorizontally(animationSpec = tween(220)) { w -> -w / 3 } + fadeOut(tween(180))
                        )
                } else {
                    (slideInHorizontally(animationSpec = tween(220)) { w -> -w / 3 } + fadeIn(tween(220)))
                        .togetherWith(
                            slideOutHorizontally(animationSpec = tween(220)) { w -> w / 3 } + fadeOut(tween(180))
                        )
                }
            },
            label = "WeekSwitchAnimation"
        ) { animatedWeek ->
            WeekSchedulePage(
                pageWeek = animatedWeek,
                totalWeeks = totalWeeks,
                semesterStartDate = timetable?.semesterStartDate ?: "",
                uiState = uiState,
                warningLevelByCourseId = warningLevelByCourseId,
                acrylicBarsEnabled = acrylicBarsEnabled,
                cardShadowsEnabled = cardShadowsEnabled,
                onCourseClick = onCourseClick,
                onTaskClick = onTaskClick
            )
        }

        if (uiState.coursesWithSchedules.isEmpty() && timetable != null) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp),
                shape = RoundedCornerShape(16.dp),
                tonalElevation = 4.dp,
                shadowElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(text = "当前课表暂无课程", style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = onInsertSampleCourses) { Text("填充3门示例课") }
                }
            }
        }
    }
}

@Composable
fun ScheduleBackdrop(settings: AppSettingsEntity, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val image = remember(settings.backgroundType, settings.backgroundValue) {
        if (settings.backgroundType == "IMAGE" && settings.backgroundValue.isNotBlank()) {
            runCatching {
                context.contentResolver.openInputStream(Uri.parse(settings.backgroundValue))?.use {
                    BitmapFactory.decodeStream(it)?.asImageBitmap()
                }
            }.getOrNull()
        } else null
    }
    val bgColor = parseColorSafe(settings.backgroundValue, Color(0xFFF7F9FC))
    Box(modifier.fillMaxSize().background(bgColor)) {
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = "自定义课表背景",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

private data class WeekTaskPlacement(
    val inPeriodTasks: Map<Int, Map<Int, List<MappedTaskItem>>>,
    val gapTasks: Map<Int, Map<Int, List<MappedTaskItem>>>,
    val gapHeights: List<Dp>,
    val periodTops: List<Dp>,
    val gapTops: List<Dp>,
    val totalHeight: Dp
)

@Composable
private fun WeekSchedulePage(
    pageWeek: Int,
    totalWeeks: Int,
    semesterStartDate: String,
    uiState: ScheduleUiState,
    warningLevelByCourseId: Map<Long, RetakeWarningLevel>,
    acrylicBarsEnabled: Boolean,
    cardShadowsEnabled: Boolean,
    onCourseClick: (DisplayCourseCard) -> Unit,
    onTaskClick: (TaskEntity) -> Unit
) {
    val settings = uiState.settings
    val scheduleTextColor = if (settings.scheduleTextColorMode == "WHITE") Color.White else Color.Black
    val dayIndices = remember(settings.showSaturday, settings.showSunday) {
        buildList {
            addAll(1..5)
            if (settings.showSaturday) add(6)
            if (settings.showSunday) add(7)
        }
    }
    val dayLabels = remember { listOf("一", "二", "三", "四", "五", "六", "日") }
    val (month, weekDates) = remember(semesterStartDate, pageWeek) {
        calculateWeekHeaderDates(semesterStartDate, pageWeek)
    }

    val cardsByDay = remember(uiState.coursesWithSchedules, pageWeek, settings.showNonCurrentWeekCourses) {
        val map = mutableMapOf<Int, MutableList<DisplayCourseCard>>()
        uiState.coursesWithSchedules.forEach { item ->
            item.schedules.forEach { schedule ->
                val weeks = parseWeeks(schedule.weeksJson)
                val isActive = weeks.isEmpty() || weeks.contains(pageWeek)
                if (isActive || settings.showNonCurrentWeekCourses) {
                    map.getOrPut(schedule.dayOfWeek) { mutableListOf() }.add(
                        DisplayCourseCard(
                            course = item.course,
                            schedule = schedule,
                            isCurrentWeekActive = isActive
                        )
                    )
                }
            }
        }
        map
    }

    val cellHeight = settings.cellHeightDp.coerceIn(40, 100).dp
    val periodCount = uiState.periodTimes.size

    val taskPlacement = remember(
        uiState.activeTasks,
        cardsByDay,
        uiState.periodTimes,
        semesterStartDate,
        pageWeek,
        cellHeight,
        dayIndices
    ) {
        computeWeekTaskPlacement(
            activeTasks = uiState.activeTasks,
            cardsByDay = cardsByDay,
            periodTimes = uiState.periodTimes,
            semesterStartDate = semesterStartDate,
            pageWeek = pageWeek,
            totalWeeks = totalWeeks,
            visibleDays = dayIndices,
            cellHeight = cellHeight
        )
    }

    val gridLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f * settings.globalUiAlpha)

    Column(modifier = Modifier.fillMaxSize()) {
        // 1. 星期表头（左上角干净显示当前月份）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    if (acrylicBarsEnabled) Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.78f * settings.weekHeaderAlpha),
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f * settings.weekHeaderAlpha)
                        )
                    ) else Brush.verticalGradient(
                        listOf(MaterialTheme.colorScheme.surface.copy(alpha = settings.weekHeaderAlpha))
                    )
                )
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.width(38.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${month}月",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheduleTextColor.copy(alpha = 0.78f)
                )
            }

            dayIndices.forEach { day ->
                val today = Calendar.getInstance().get(Calendar.DAY_OF_WEEK).let {
                    when (it) {
                        Calendar.MONDAY -> 1
                        Calendar.TUESDAY -> 2
                        Calendar.WEDNESDAY -> 3
                        Calendar.THURSDAY -> 4
                        Calendar.FRIDAY -> 5
                        Calendar.SATURDAY -> 6
                        else -> 7
                    }
                }
                val isToday = pageWeek == (uiState.timetable?.currentWeek ?: -1) && day == today
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .then(
                            if (isToday && cardShadowsEnabled) Modifier.shadow(
                                elevation = 1.5.dp,
                                shape = RoundedCornerShape(10.dp),
                                ambientColor = Color.Black.copy(alpha = 0.12f),
                                spotColor = Color.Black.copy(alpha = 0.12f)
                            ) else Modifier
                        )
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isToday) MaterialTheme.colorScheme.primary.copy(alpha = 0.32f) else Color.Transparent)
                        .padding(vertical = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = dayLabels[day - 1],
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = scheduleTextColor
                    )
                    Text(
                        text = weekDates.getOrElse(day - 1) { "" },
                        style = MaterialTheme.typography.labelSmall,
                        color = scheduleTextColor.copy(alpha = 0.78f)
                    )
                }
            }
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.12f * settings.weekHeaderAlpha))

        // 2. 可滚动主体：左侧时间轴 + 右侧星期列
        Row(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 88.dp)
        ) {
            Column(
                modifier = Modifier
                    .width(38.dp)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.78f * settings.globalUiAlpha))
            ) {
                if (taskPlacement.gapHeights[0] > 0.dp) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(taskPlacement.gapHeights[0]),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("任务", fontSize = 9.sp, color = TASK_CARD_BORDER, fontWeight = FontWeight.Bold)
                    }
                }
                uiState.periodTimes.forEachIndexed { idx, pt ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(cellHeight),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = pt.period.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = scheduleTextColor
                            )
                            Text(
                                text = pt.startTime,
                                fontSize = 9.sp,
                                lineHeight = 11.sp,
                                color = scheduleTextColor.copy(alpha = 0.78f)
                            )
                            Text(
                                text = pt.endTime,
                                fontSize = 9.sp,
                                lineHeight = 11.sp,
                                color = scheduleTextColor.copy(alpha = 0.78f)
                            )
                        }
                    }
                    val gapAfter = taskPlacement.gapHeights[idx + 1]
                    if (gapAfter > 0.dp) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(gapAfter),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("任务", fontSize = 9.sp, color = TASK_CARD_BORDER, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(taskPlacement.totalHeight)
                    .drawBehind {
                        val strokePx = 1.dp.toPx()
                        for (i in 0 until periodCount) {
                            val bottomY = (taskPlacement.periodTops[i] + cellHeight).toPx()
                            drawLine(
                                color = gridLineColor,
                                start = Offset(0f, bottomY),
                                end = Offset(size.width, bottomY),
                                strokeWidth = strokePx
                            )
                        }
                    }
            ) {
                dayIndices.forEach { day ->
                    val dayCards = cardsByDay[day].orEmpty()
                    val dayPeriodTasks = taskPlacement.inPeriodTasks[day].orEmpty()
                    val dayGapTasks = taskPlacement.gapTasks[day].orEmpty()

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(taskPlacement.totalHeight)
                    ) {
                        dayCards.forEach { card ->
                            val startIdx = (card.schedule.startPeriod - 1).coerceIn(0, periodCount - 1)
                            val endIdx = (card.schedule.endPeriod - 1).coerceIn(startIdx, periodCount - 1)
                            val topOffset = taskPlacement.periodTops[startIdx]
                            val bottomOffset = taskPlacement.periodTops[endIdx] + cellHeight
                            val cardHeight = bottomOffset - topOffset
                            val warningLevel = warningLevelByCourseId[card.course.id] ?: RetakeWarningLevel.NONE

                            CourseCardItem(
                                card = card,
                                warningLevel = warningLevel,
                                cornerRadiusDp = settings.cardCornerRadiusDp,
                                cardAlpha = settings.cardAlpha,
                                showRetakeWarning = settings.showRetakeWarning,
                                retakeWarningMinLevel = settings.retakeWarningMinLevel,
                                retakeWarningAlpha = settings.retakeWarningAlpha,
                                showRiskWarning = settings.showRiskWarning,
                                riskWarningMinLevel = settings.riskWarningMinLevel,
                                riskWarningAlpha = settings.riskWarningAlpha,
                                showShadow = cardShadowsEnabled,
                                textColorHex = settings.textColorHex,
                                textSizeSp = settings.textSizeSp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .offset(y = topOffset)
                                    .height(cardHeight)
                                    .padding(2.dp),
                                onClick = { onCourseClick(card) }
                            )
                        }

                        dayPeriodTasks.forEach { (period, tasks) ->
                            val pIdx = (period - 1).coerceIn(0, periodCount - 1)
                            val baseTop = taskPlacement.periodTops[pIdx]
                            val eachHeight = (cellHeight / tasks.size.coerceAtLeast(1)).coerceAtMost(TASK_CARD_HEIGHT_DP)
                            tasks.forEachIndexed { idx, mapped ->
                                ScheduleTaskCardItem(
                                    mapped = mapped,
                                    backgroundAlpha = settings.scheduleTaskCardAlpha,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .offset(y = baseTop + eachHeight * idx)
                                        .height(eachHeight)
                                        .padding(horizontal = 2.dp, vertical = 1.dp),
                                    onClick = { onTaskClick(mapped.task) }
                                )
                            }
                        }

                        dayGapTasks.forEach { (gapIdx, tasks) ->
                            val baseTop = taskPlacement.gapTops[gapIdx] + 2.dp
                            tasks.forEachIndexed { idx, mapped ->
                                ScheduleTaskCardItem(
                                    mapped = mapped,
                                    backgroundAlpha = settings.scheduleTaskCardAlpha,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .offset(y = baseTop + (TASK_CARD_HEIGHT_DP + 2.dp) * idx)
                                        .height(TASK_CARD_HEIGHT_DP)
                                        .padding(horizontal = 2.dp),
                                    onClick = { onTaskClick(mapped.task) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun computeWeekTaskPlacement(
    activeTasks: List<TaskEntity>,
    cardsByDay: Map<Int, List<DisplayCourseCard>>,
    periodTimes: List<PeriodTime>,
    semesterStartDate: String,
    pageWeek: Int,
    totalWeeks: Int,
    visibleDays: List<Int>,
    cellHeight: Dp
): WeekTaskPlacement {
    val periodCount = periodTimes.size
    val inPeriod = mutableMapOf<Int, MutableMap<Int, MutableList<MappedTaskItem>>>()
    val inGap = mutableMapOf<Int, MutableMap<Int, MutableList<MappedTaskItem>>>()

    val parsedBounds = periodTimes.map { pt ->
        (parseTimeToMinutes(pt.startTime) ?: (8 * 60)) to (parseTimeToMinutes(pt.endTime) ?: (8 * 60 + 45))
    }

    val weekTasks = activeTasks.mapNotNull { task ->
        mapTaskToSchedulePosition(task, semesterStartDate, totalWeeks)?.takeIf { it.weekNumber == pageWeek }
    }.sortedBy { it.minutesOfDay }

    weekTasks.forEach { mapped ->
        val day = mapped.dayOfWeek
        if (day !in visibleDays) return@forEach

        val mins = mapped.minutesOfDay
        val dayCourses = cardsByDay[day].orEmpty()

        if (parsedBounds.isNotEmpty() && mins < parsedBounds.first().first) {
            inGap.getOrPut(day) { mutableMapOf() }.getOrPut(0) { mutableListOf() }.add(mapped)
            return@forEach
        }
        if (parsedBounds.isNotEmpty() && mins > parsedBounds.last().second) {
            inGap.getOrPut(day) { mutableMapOf() }.getOrPut(periodCount) { mutableListOf() }.add(mapped)
            return@forEach
        }

        var placed = false
        for (i in 0 until periodCount) {
            val (startMin, endMin) = parsedBounds[i]
            val periodNum = i + 1
            if (mins in startMin..endMin) {
                val overlappingCourse = dayCourses.find {
                    periodNum in it.schedule.startPeriod..it.schedule.endPeriod
                }
                if (overlappingCourse == null) {
                    inPeriod.getOrPut(day) { mutableMapOf() }.getOrPut(periodNum) { mutableListOf() }.add(mapped)
                } else {
                    val safeGap = overlappingCourse.schedule.endPeriod.coerceIn(0, periodCount)
                    inGap.getOrPut(day) { mutableMapOf() }.getOrPut(safeGap) { mutableListOf() }.add(mapped)
                }
                placed = true
                break
            }
            if (i + 1 < periodCount) {
                val nextStart = parsedBounds[i + 1].first
                if (mins in (endMin + 1) until nextStart) {
                    inGap.getOrPut(day) { mutableMapOf() }.getOrPut(periodNum) { mutableListOf() }.add(mapped)
                    placed = true
                    break
                }
            }
        }
        if (!placed) {
            inGap.getOrPut(day) { mutableMapOf() }.getOrPut(periodCount) { mutableListOf() }.add(mapped)
        }
    }

    val gapHeights = (0..periodCount).map { g ->
        val maxCount = visibleDays.maxOfOrNull { d -> inGap[d]?.get(g)?.size ?: 0 } ?: 0
        if (maxCount > 0) (TASK_CARD_HEIGHT_DP + 2.dp) * maxCount + 4.dp else 0.dp
    }

    val periodTops = MutableList(periodCount) { 0.dp }
    val gapTops = MutableList(periodCount + 1) { 0.dp }

    var y = 0.dp
    gapTops[0] = y
    y += gapHeights[0]
    for (i in 0 until periodCount) {
        periodTops[i] = y
        y += cellHeight
        gapTops[i + 1] = y
        y += gapHeights[i + 1]
    }

    return WeekTaskPlacement(
        inPeriodTasks = inPeriod,
        gapTasks = inGap,
        gapHeights = gapHeights,
        periodTops = periodTops,
        gapTops = gapTops,
        totalHeight = y
    )
}

@Composable
private fun ScheduleTaskCardItem(
    mapped: MappedTaskItem,
    backgroundAlpha: Float,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(TASK_CARD_BG.copy(alpha = backgroundAlpha.coerceIn(0f, 1f)))
            .border(1.dp, TASK_CARD_BORDER.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
            .clickable { onClick() }
            .padding(horizontal = 3.dp, vertical = 2.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Column {
            Text(
                text = mapped.task.title,
                color = TASK_CARD_TEXT,
                fontSize = 9.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "截 ${mapped.timeText}",
                color = TASK_CARD_BORDER,
                fontSize = 8.sp,
                lineHeight = 10.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CourseCardItem(
    card: DisplayCourseCard,
    warningLevel: RetakeWarningLevel,
    cornerRadiusDp: Int,
    cardAlpha: Float,
    showRetakeWarning: Boolean,
    retakeWarningMinLevel: String,
    retakeWarningAlpha: Float,
    showRiskWarning: Boolean,
    riskWarningMinLevel: String,
    riskWarningAlpha: Float,
    showShadow: Boolean,
    textColorHex: String,
    textSizeSp: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val baseColor = if (card.isCurrentWeekActive) {
        parseColorSafe(card.course.colorHex, Color(0xFF3B82F6)).copy(alpha = cardAlpha.coerceIn(0f, 1f))
    } else {
        Color(0xFFB0BEC5).copy(alpha = 0.45f)
    }
    val textColor = if (card.isCurrentWeekActive) {
        parseColorSafe(textColorHex, Color.White)
    } else {
        Color(0xFF455A64)
    }

    val location = card.schedule.location.ifBlank { card.course.defaultLocation }
    val warningBgColor = parseColorSafe(warningLevel.colorHex, Color(0xFF10B981))
    val (riskBgColor, riskTextColor) = resolveRiskCapsuleColors(card.course.skipRiskLevel)
    val showRetake = showRetakeWarning && if (retakeWarningMinLevel == "ALWAYS") {
        true
    } else {
        warningLevel != RetakeWarningLevel.NONE &&
            warningLevel.ordinal >= (runCatching { RetakeWarningLevel.valueOf(retakeWarningMinLevel) }.getOrDefault(RetakeWarningLevel.LOW)).ordinal
    }
    val riskLevel = riskSeverity(card.course.skipRiskLevel)
    val minimumRisk = riskSeverity(riskWarningMinLevel)
    val showRisk = showRiskWarning && if (riskWarningMinLevel == "ALWAYS") true else riskLevel >= 0 && riskLevel >= minimumRisk

    Box(
        modifier = modifier
            .then(
                if (showShadow) Modifier.shadow(
                    elevation = 2.dp,
                    shape = RoundedCornerShape(cornerRadiusDp.dp),
                    ambientColor = Color.Black.copy(alpha = 0.12f),
                    spotColor = Color.Black.copy(alpha = 0.12f)
                ) else Modifier
            )
            .clip(RoundedCornerShape(cornerRadiusDp.dp))
            .background(baseColor)
            .clickable { onClick() }
            .padding(horizontal = 3.dp, vertical = 4.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            BoxWithConstraints(
                modifier = Modifier.weight(1f, fill = false),
            ) {
                val titleSize = minOf(textSizeSp.toFloat(), ((maxWidth.value - 6f) / 3.05f).coerceAtLeast(9f))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (!card.isCurrentWeekActive) {
                    Text(
                        text = "[非本周]",
                        color = textColor,
                        fontSize = (textSizeSp - 2).coerceAtLeast(8).sp,
                        lineHeight = textSizeSp.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
                Text(
                    text = card.course.name,
                    color = textColor,
                    fontSize = titleSize.sp,
                    lineHeight = (titleSize + 1).sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (location.isNotBlank()) {
                    Text(
                        text = location,
                        color = textColor.copy(alpha = 0.92f),
                        fontSize = (titleSize - 2).coerceAtLeast(8f).sp,
                        lineHeight = (titleSize - 0.5f).coerceAtLeast(9f).sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                }
            }

            if (showRetake || showRisk) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (showRetake) StatusCapsule(
                        text = "重修",
                        bgColor = warningBgColor, textColor = Color.White,
                        opacity = retakeWarningAlpha, modifier = Modifier.fillMaxWidth()
                    )
                    if (showRisk) StatusCapsule(
                        text = "风险", bgColor = riskBgColor, textColor = riskTextColor,
                        showSubtleBorder = riskBgColor == Color.White,
                        opacity = riskWarningAlpha, modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusCapsule(
    text: String,
    bgColor: Color,
    textColor: Color,
    showSubtleBorder: Boolean = false,
    opacity: Float = 1f,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(bgColor.copy(alpha = bgColor.alpha * opacity.coerceIn(0f, 1f)))
            .then(
                if (showSubtleBorder) {
                    Modifier.border(0.5.dp, Color(0x33000000), shape)
                } else {
                    Modifier
                }
            )
            .padding(vertical = 1.5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 9.sp,
            lineHeight = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center
        )
    }
}

private fun riskSeverity(level: String): Int = when (level.uppercase()) {
    "SAFE", "LOW", "安全", "低" -> 0
    "NORMAL", "MEDIUM", "一般", "中" -> 1
    "DANGER", "危" -> 2
    "HIGH_DANGER", "HIGH", "高危", "高" -> 3
    else -> -1
}

private fun resolveRiskCapsuleColors(skipRiskLevel: String): Pair<Color, Color> {
    return when (skipRiskLevel.uppercase()) {
        "SAFE", "LOW", "安全", "低" -> Color(0xFF10B981) to Color.White
        "NORMAL", "MEDIUM", "一般", "中" -> Color(0xFFF59E0B) to Color.White
        "DANGER", "危" -> Color(0xFFF97316) to Color.White
        "HIGH_DANGER", "HIGH", "高危", "高" -> Color(0xFFEF4444) to Color.White
        else -> Color.White to Color(0xFF334155)
    }
}
