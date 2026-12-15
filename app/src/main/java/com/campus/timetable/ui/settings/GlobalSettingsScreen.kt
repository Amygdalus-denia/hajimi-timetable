package com.campus.timetable.ui.settings

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.campus.timetable.data.backup.BackupPreviewInfo
import com.campus.timetable.data.backup.DataBackupSerializer
import com.campus.timetable.data.backup.FullBackupData
import com.campus.timetable.data.backup.JsonValidationResult
import com.campus.timetable.data.local.AppearancePreset
import com.campus.timetable.data.local.entity.AppSettingsEntity
import com.campus.timetable.data.local.entity.BackupSnapshotEntity
import com.campus.timetable.data.local.entity.CourseEntity
import com.campus.timetable.data.local.entity.OperationHistoryEntity
import com.campus.timetable.domain.AttendanceRuleConfig
import com.campus.timetable.domain.CourseLeaveOverride
import com.campus.timetable.domain.LeaveCalcMode
import com.campus.timetable.ui.schedule.parseColorSafe
import com.campus.timetable.ui.task.formatDeadlineFull
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val BG_COLOR_PRESETS = listOf(
    "#F7F9FC", "#FFFFFF", "#FFFBEB", "#F0FDF4", "#EFF6FF", "#FDF2F8", "#F1F5F9"
)

private val TEXT_COLOR_PRESETS = listOf(
    "#FFFFFF" to "纯白",
    "#1E293B" to "深灰",
    "#000000" to "纯黑",
    "#FEF9C3" to "暖黄"
)

private val RETAKE_DENOM_OPTIONS = listOf(
    3 to "1/3",
    4 to "1/4 (默认)",
    5 to "1/5",
    6 to "1/6",
    8 to "1/8"
)

private val LEAVE_RATIO_OPTIONS = listOf(2, 3, 4, 5)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GlobalSettingsScreen(
    settings: AppSettingsEntity,
    courses: List<CourseEntity>,
    attendanceRule: AttendanceRuleConfig,
    courseLeaveOverrides: Map<Long, CourseLeaveOverride>,
    appearancePresets: List<AppearancePreset>,
    operationHistory: List<OperationHistoryEntity>,
    latestBackup: BackupSnapshotEntity?,
    onBack: () -> Unit,
    onOpenDisplaySettings: () -> Unit,
    onOpenAbout: () -> Unit,
    onUpdateSettings: (AppSettingsEntity) -> Unit,
    onUpdateAttendanceRule: (AttendanceRuleConfig) -> Unit,
    onSetCourseLeaveOverride: (Long, CourseLeaveOverride?) -> Unit,
    onSaveAppearancePreset: (String, AppSettingsEntity) -> Unit,
    onDeleteAppearancePreset: (String) -> Unit,
    onUndoLastOperation: (onResult: (Boolean, String) -> Unit) -> Unit,
    onRestoreLatestBackup: (onResult: (Boolean, String) -> Unit) -> Unit,
    onRequestExportJson: (onReady: (String) -> Unit) -> Unit,
    onConfirmImportJson: (FullBackupData, onResult: (Boolean, String) -> Unit) -> Unit
) {
    val context = LocalContext.current
    var showBackgroundInfoDialog by remember { mutableStateOf(false) }
    var showRestoreBackupDialog by remember { mutableStateOf(false) }
    var showResetAppearanceDialog by remember { mutableStateOf(false) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var showPerCourseRuleDialog by remember { mutableStateOf(false) }
    var editingRuleCourse by remember { mutableStateOf<CourseEntity?>(null) }
    var pendingImportPreview by remember { mutableStateOf<BackupPreviewInfo?>(null) }
    var importErrorMessage by remember { mutableStateOf<String?>(null) }
    var pendingExportJsonText by remember { mutableStateOf<String?>(null) }
    var showThemeColorDialog by remember { mutableStateOf(false) }
    var themeColorDraft by remember { mutableStateOf("#6750A4") }
    var pendingBackgroundUri by remember { mutableStateOf<Uri?>(null) }
    var cropScale by remember(pendingBackgroundUri) { mutableStateOf(1.5f) }
    var cropPanX by remember(pendingBackgroundUri) { mutableStateOf(0f) }
    var cropPanY by remember(pendingBackgroundUri) { mutableStateOf(0f) }
    var cropRotation by remember(pendingBackgroundUri) { mutableStateOf(0) }
    var cropFrameSize by remember(pendingBackgroundUri) { mutableStateOf(IntSize.Zero) }
    var cropSaving by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val screenConfig = LocalConfiguration.current
    val backgroundAspectRatio = (screenConfig.screenWidthDp.toFloat() / screenConfig.screenHeightDp.coerceAtLeast(1)).coerceIn(0.45f, 1.35f)
    val cropPreviewBitmap by produceState<Bitmap?>(initialValue = null, pendingBackgroundUri) {
        val uri = pendingBackgroundUri
        value = if (uri == null) null else withContext(Dispatchers.IO) { decodeBackgroundBitmap(context, uri, 1800) }
    }
    val rotatedCropPreview = remember(cropPreviewBitmap, cropRotation) {
        cropPreviewBitmap?.let { rotateBackgroundBitmap(it, cropRotation) }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        pendingBackgroundUri = uri
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        val content = pendingExportJsonText
        pendingExportJsonText = null
        if (uri != null && content != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(context, "JSON 备份导出成功", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "导出失败：${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val jsonText = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                    it.readText()
                } ?: ""
                when (val result = DataBackupSerializer.parseAndValidate(jsonText)) {
                    is JsonValidationResult.Valid -> pendingImportPreview = result.preview
                    is JsonValidationResult.Invalid -> importErrorMessage = result.reason
                }
            } catch (e: Exception) {
                importErrorMessage = "读取文件失败：${e.message}"
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("全局设置") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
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
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // ==================== 一、外观设置 ====================
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.18f)
            ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingsCategoryHeader(
                title = "外观设置",
                trailingAction = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { showSavePresetDialog = true }) {
                            Text("保存外观", fontSize = 13.sp)
                        }
                        TextButton(onClick = { showResetAppearanceDialog = true }) {
                            Text("恢复默认", fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("主题颜色", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val savedThemeColor = context.getSharedPreferences("appearance", Context.MODE_PRIVATE).getString("theme_color", "#6750A4")
                    listOf("#6750A4", "#3F51B5", "#008577", "#C62828", "#EF6C00", "#AD1457", "#37474F").forEach { hex ->
                        val chosen = savedThemeColor == hex
                        Box(Modifier.size(30.dp).clip(CircleShape).background(parseColorSafe(hex, Color.Gray))
                            .border(if (chosen) 3.dp else 1.dp, if (chosen) MaterialTheme.colorScheme.primary else Color.LightGray, CircleShape)
                            .clickable {
                                context.getSharedPreferences("appearance", Context.MODE_PRIVATE).edit().putString("theme_color", hex).apply()
                                (context as? android.app.Activity)?.recreate()
                            })
                    }
                    OutlinedButton(onClick = {
                        themeColorDraft = context.getSharedPreferences("appearance", Context.MODE_PRIVATE).getString("theme_color", "#6750A4") ?: "#6750A4"
                        showThemeColorDialog = true
                    }) { Text("自定义") }
                }
            }

            if (appearancePresets.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "已保存的外观方案（点击一键应用）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        appearancePresets.forEach { preset ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                modifier = Modifier.clickable {
                                    onUpdateSettings(
                                        settings.copy(
                                            showSaturday = preset.showSaturday,
                                            showSunday = preset.showSunday,
                                            showNonCurrentWeekCourses = preset.showNonCurrentWeekCourses,
                                            cellHeightDp = preset.cellHeightDp,
                                            cardCornerRadiusDp = preset.cardCornerRadiusDp,
                                            cardAlpha = preset.cardAlpha,
                                            globalUiAlpha = preset.globalUiAlpha,
                                            textSizeSp = preset.textSizeSp,
                                            textColorHex = preset.textColorHex,
                                            backgroundType = preset.backgroundType,
                                            backgroundValue = preset.backgroundValue,
                                            showRetakeWarning = preset.showRetakeWarning,
                                            retakeWarningMinLevel = preset.retakeWarningMinLevel,
                                            retakeWarningAlpha = preset.retakeWarningAlpha,
                                            showRiskWarning = preset.showRiskWarning,
                                            riskWarningMinLevel = preset.riskWarningMinLevel,
                                            riskWarningAlpha = preset.riskWarningAlpha,
                                            backgroundImageScale = preset.backgroundImageScale,
                                            backgroundImageCropPosition = preset.backgroundImageCropPosition,
                                            bottomBarAlpha = preset.bottomBarAlpha,
                                            weekHeaderAlpha = preset.weekHeaderAlpha,
                                            popupMenuAlpha = preset.popupMenuAlpha,
                                            taskCardAlpha = preset.taskCardAlpha,
                                            taskCardColorHex = preset.taskCardColorHex,
                                            scheduleTaskCardAlpha = preset.scheduleTaskCardAlpha,
                                            scheduleTextColorMode = preset.scheduleTextColorMode
                                        )
                                    )
                                    Toast.makeText(context, "已应用方案「${preset.name}」", Toast.LENGTH_SHORT).show()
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
                                        contentDescription = "删除方案",
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .clickable { onDeleteAppearancePreset(preset.id) }
                                            .padding(1.dp),
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            SwitchSettingRow(
                title = "显示周六",
                checked = settings.showSaturday,
                onCheckedChange = { onUpdateSettings(settings.copy(showSaturday = it)) }
            )
            SwitchSettingRow(
                title = "显示周日",
                checked = settings.showSunday,
                onCheckedChange = { onUpdateSettings(settings.copy(showSunday = it)) }
            )
            SwitchSettingRow(
                title = "显示非本周课程",
                subtitle = "开启后以浅灰色展示本周不上的课程",
                checked = settings.showNonCurrentWeekCourses,
                onCheckedChange = { onUpdateSettings(settings.copy(showNonCurrentWeekCourses = it)) }
            )

            BarSliderSettingRow(
                title = "课程格子高度",
                valueLabel = "${settings.cellHeightDp} dp",
                value = settings.cellHeightDp.toFloat(),
                valueRange = 44f..90f,
                onValueChange = { onUpdateSettings(settings.copy(cellHeightDp = it.roundToInt())) }
            )
            BarSliderSettingRow(
                title = "课程卡片圆角半径",
                valueLabel = "${settings.cardCornerRadiusDp} dp",
                value = settings.cardCornerRadiusDp.toFloat(),
                valueRange = 0f..20f,
                onValueChange = { onUpdateSettings(settings.copy(cardCornerRadiusDp = it.roundToInt())) }
            )
            ActionSettingRow(
                title = "界面显示与透明度",
                subtitle = "设置课表透明度、警告显示规则和背景图裁切缩放",
                buttonText = "设置",
                onClick = onOpenDisplaySettings
            )
            BarSliderSettingRow(
                title = "课程文字大小",
                valueLabel = "${settings.textSizeSp} sp",
                value = settings.textSizeSp.toFloat(),
                valueRange = 10f..16f,
                onValueChange = { onUpdateSettings(settings.copy(textSizeSp = it.roundToInt())) }
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("课程文字颜色", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TEXT_COLOR_PRESETS.forEach { (hex, label) ->
                        val selected = settings.textColorHex.equals(hex, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.clickable { onUpdateSettings(settings.copy(textColorHex = hex)) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(15.dp)
                                        .clip(CircleShape)
                                        .background(parseColorSafe(hex, Color.White))
                                        .border(1.dp, Color.Gray, CircleShape)
                                )
                                Text(label, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("课表背景设置", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BG_COLOR_PRESETS.forEach { hex ->
                        val isSelected = settings.backgroundType == "COLOR" &&
                                settings.backgroundValue.equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(parseColorSafe(hex, Color(0xFFF7F9FC)))
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color.LightGray,
                                    shape = CircleShape
                                )
                                .clickable {
                                    onUpdateSettings(settings.copy(backgroundType = "COLOR", backgroundValue = hex))
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = "已选纯色",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    ) { Text("从相册选择背景图") }
                    if (settings.backgroundType == "IMAGE") {
                        OutlinedButton(
                            onClick = {
                                onUpdateSettings(settings.copy(backgroundType = "COLOR", backgroundValue = "#F7F9FC"))
                            }
                        ) { Text("清除背景图") }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            HorizontalDivider()
            }
            }

            // ==================== 二、考勤设置 ====================
            Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.22f)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingsCategoryHeader(title = "考勤设置")

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "重修缺勤上限比例（当前：总课时的 1/${attendanceRule.retakeLimitDenominator}，向上取整）",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    RETAKE_DENOM_OPTIONS.forEach { (denom, label) ->
                        FilterChip(
                            selected = attendanceRule.retakeLimitDenominator == denom,
                            onClick = {
                                onUpdateAttendanceRule(attendanceRule.copy(retakeLimitDenominator = denom))
                            },
                            label = { Text(label, fontSize = 12.sp) }
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("全局默认请假折算方式", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    LeaveCalcMode.entries.forEach { mode ->
                        FilterChip(
                            selected = attendanceRule.leaveCalcMode == mode,
                            onClick = {
                                onUpdateAttendanceRule(attendanceRule.copy(leaveCalcMode = mode))
                            },
                            label = { Text(mode.label, fontSize = 12.sp) }
                        )
                    }
                }
                Text(
                    text = attendanceRule.leaveCalcMode.desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (attendanceRule.leaveCalcMode == LeaveCalcMode.RATIO) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Text("默认折算：", style = MaterialTheme.typography.bodySmall)
                        LEAVE_RATIO_OPTIONS.forEach { count ->
                            FilterChip(
                                selected = attendanceRule.leaveRatioCount == count,
                                onClick = {
                                    onUpdateAttendanceRule(attendanceRule.copy(leaveRatioCount = count))
                                },
                                label = { Text("${count}请=1旷", fontSize = 12.sp) }
                            )
                        }
                    }
                }
            }

            // 单门课程独立请假规则入口
            val activeOverrideCount = courses.count { courseLeaveOverrides.containsKey(it.id) }
            ActionSettingRow(
                title = "按课程单独设置请假折算方式",
                subtitle = if (courses.isEmpty()) {
                    "当前课表暂无课程"
                } else {
                    "已单独配置 $activeOverrideCount / ${courses.size} 门课程，其余默认跟随全局"
                },
                buttonText = "单课设置",
                enabled = courses.isNotEmpty(),
                onClick = { showPerCourseRuleDialog = true }
            )

            Spacer(modifier = Modifier.height(4.dp))
            HorizontalDivider()
            }
            }

            // ==================== 三、数据安全与备份 ====================
            Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.20f)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingsCategoryHeader(title = "数据安全与备份")

            val latestOp = operationHistory.firstOrNull()
            ActionSettingRow(
                title = "操作撤销（可连续撤销 ${operationHistory.size}/20 步）",
                subtitle = if (latestOp != null) "最近一步：${latestOp.description}" else "暂无可撤销的数据操作",
                buttonText = "撤销上一步",
                enabled = latestOp != null,
                onClick = {
                    onUndoLastOperation { _, msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
                }
            )

            ActionSettingRow(
                title = "恢复完整版本备份",
                subtitle = if (latestBackup != null) {
                    "最近备份：${formatDeadlineFull(latestBackup.createdAt)}（${latestBackup.reason}前）"
                } else {
                    "每次重要修改前自动保存完整版本快照"
                },
                buttonText = "恢复版本",
                enabled = latestBackup != null,
                onClick = { showRestoreBackupDialog = true }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        onRequestExportJson { json ->
                            pendingExportJsonText = json
                            val ts = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
                            exportJsonLauncher.launch("campus_timetable_backup_$ts.json")
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("导出 JSON") }
                OutlinedButton(
                    onClick = { importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    modifier = Modifier.weight(1f)
                ) { Text("导入 JSON") }
            }

            Spacer(modifier = Modifier.height(4.dp))
            HorizontalDivider()
            }
            }

            // ==================== 四、其他设置 ====================
            Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingsCategoryHeader(title = "其他设置")

            ActionSettingRow(
                title = "关于哈基米课程表",
                subtitle = "查看版本信息和作者联系方式",
                buttonText = "查看",
                onClick = onOpenAbout
            )

            SwitchSettingRow(
                title = "振动反馈",
                subtitle = "关键操作提供轻微触感反馈",
                checked = settings.vibrationEnabled,
                onCheckedChange = { onUpdateSettings(settings.copy(vibrationEnabled = it)) }
            )

            ActionSettingRow(
                title = "后台运行说明",
                subtitle = "了解本应用的离线与省电设计原则",
                buttonText = "查看",
                onClick = { showBackgroundInfoDialog = true }
            )

            ActionSettingRow(
                title = "系统电池优化设置",
                subtitle = "跳转到系统应用电池管理页（按需手动调整）",
                buttonText = "前往",
                onClick = { openBatterySettings(context) }
            )

            ActionSettingRow(
                title = "清除内置浏览器缓存",
                subtitle = "清除教务系统导入时产生的 Cookie 与网页缓存",
                buttonText = "清除",
                onClick = {
                    clearWebViewCache()
                    Toast.makeText(context, "内置浏览器缓存已清除", Toast.LENGTH_SHORT).show()
                }
            )

            Spacer(modifier = Modifier.height(24.dp))
            }
            }
        }
    }

    // 单门课程请假规则列表弹窗
    if (showPerCourseRuleDialog) {
        AlertDialog(
            onDismissRequest = { showPerCourseRuleDialog = false },
            title = { Text("单门课程请假折算设置") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    courses.forEach { course ->
                        val override = courseLeaveOverrides[course.id]
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { editingRuleCourse = course }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(parseColorSafe(course.colorHex, Color(0xFF3B82F6)))
                                    )
                                    Text(
                                        text = course.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = override?.shortLabel() ?: "跟随全局",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (override != null) FontWeight.Bold else FontWeight.Normal,
                                    color = if (override != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPerCourseRuleDialog = false }) { Text("完成") }
            }
        )
    }

    // 编辑单门课程请假折算方式的子弹窗
    val targetCourse = editingRuleCourse
    if (targetCourse != null) {
        val current = courseLeaveOverrides[targetCourse.id]
        var followGlobal by remember(targetCourse.id) { mutableStateOf(current == null) }
        var selectedMode by remember(targetCourse.id) {
            mutableStateOf(current?.leaveCalcMode ?: attendanceRule.leaveCalcMode)
        }
        var selectedRatio by remember(targetCourse.id) {
            mutableStateOf(current?.leaveRatioCount ?: attendanceRule.leaveRatioCount)
        }

        AlertDialog(
            onDismissRequest = { editingRuleCourse = null },
            title = { Text("「${targetCourse.name}」请假折算") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = followGlobal,
                            onClick = { followGlobal = true },
                            label = { Text("跟随全局默认", fontSize = 12.sp) }
                        )
                        LeaveCalcMode.entries.forEach { mode ->
                            FilterChip(
                                selected = !followGlobal && selectedMode == mode,
                                onClick = {
                                    followGlobal = false
                                    selectedMode = mode
                                },
                                label = { Text(mode.label, fontSize = 12.sp) }
                            )
                        }
                    }

                    if (!followGlobal && selectedMode == LeaveCalcMode.RATIO) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("比例：", style = MaterialTheme.typography.bodySmall)
                            LEAVE_RATIO_OPTIONS.forEach { count ->
                                FilterChip(
                                    selected = selectedRatio == count,
                                    onClick = { selectedRatio = count },
                                    label = { Text("${count}请=1旷", fontSize = 12.sp) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (followGlobal) {
                            onSetCourseLeaveOverride(targetCourse.id, null)
                        } else {
                            onSetCourseLeaveOverride(
                                targetCourse.id,
                                CourseLeaveOverride(selectedMode, selectedRatio)
                            )
                        }
                        editingRuleCourse = null
                    }
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { editingRuleCourse = null }) { Text("取消") }
            }
        )
    }

    if (showResetAppearanceDialog) {
        AlertDialog(
            onDismissRequest = { showResetAppearanceDialog = false },
            title = { Text("确认恢复默认外观？") },
            text = { Text("此操作将重置周六/周日显示、格子高度、圆角、透明度、文字样式及背景设置。如需保留当前配置，可先点击「保存外观」。") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        val defaults = AppSettingsEntity()
                        onUpdateSettings(
                            settings.copy(
                                showSaturday = defaults.showSaturday,
                                showSunday = defaults.showSunday,
                                showNonCurrentWeekCourses = defaults.showNonCurrentWeekCourses,
                                cellHeightDp = defaults.cellHeightDp,
                                cardCornerRadiusDp = defaults.cardCornerRadiusDp,
                                cardAlpha = defaults.cardAlpha,
                                globalUiAlpha = defaults.globalUiAlpha,
                                textSizeSp = defaults.textSizeSp,
                                textColorHex = defaults.textColorHex,
                                backgroundType = defaults.backgroundType,
                                backgroundValue = defaults.backgroundValue,
                                showRetakeWarning = defaults.showRetakeWarning,
                                retakeWarningMinLevel = defaults.retakeWarningMinLevel,
                                retakeWarningAlpha = defaults.retakeWarningAlpha,
                                showRiskWarning = defaults.showRiskWarning,
                                riskWarningMinLevel = defaults.riskWarningMinLevel,
                                riskWarningAlpha = defaults.riskWarningAlpha,
                                backgroundImageScale = defaults.backgroundImageScale,
                                backgroundImageCropPosition = defaults.backgroundImageCropPosition,
                                bottomBarAlpha = defaults.bottomBarAlpha,
                                weekHeaderAlpha = defaults.weekHeaderAlpha,
                                popupMenuAlpha = defaults.popupMenuAlpha,
                                taskCardAlpha = defaults.taskCardAlpha,
                                taskCardColorHex = defaults.taskCardColorHex,
                                scheduleTaskCardAlpha = defaults.scheduleTaskCardAlpha,
                                scheduleTextColorMode = defaults.scheduleTextColorMode
                            )
                        )
                        showResetAppearanceDialog = false
                        Toast.makeText(context, "外观已恢复默认设置", Toast.LENGTH_SHORT).show()
                    }
                ) { Text("确认恢复") }
            },
            dismissButton = {
                TextButton(onClick = { showResetAppearanceDialog = false }) { Text("取消") }
            }
        )
    }

    if (showSavePresetDialog) {
        var presetName by remember { mutableStateOf("外观方案 ${appearancePresets.size + 1}") }
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            title = { Text("保存当前外观设计") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("保存后可随时在外观设置顶部一键切换回来。")
                    OutlinedTextField(
                        value = presetName,
                        onValueChange = { presetName = it },
                        label = { Text("方案名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveAppearancePreset(presetName, settings)
                        showSavePresetDialog = false
                        Toast.makeText(context, "外观方案已保存", Toast.LENGTH_SHORT).show()
                    }
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }) { Text("取消") }
            }
        )
    }

    if (showRestoreBackupDialog && latestBackup != null) {
        AlertDialog(
            onDismissRequest = { showRestoreBackupDialog = false },
            title = { Text("确认恢复完整版本？") },
            text = {
                Text(
                    "将恢复至 ${formatDeadlineFull(latestBackup.createdAt)}（${latestBackup.reason}前）的完整快照。\n\n" +
                            "包含：课表、全部课程、时间段、考勤与销假记录、全部任务及关联关系。"
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showRestoreBackupDialog = false
                        onRestoreLatestBackup { _, msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
                    }
                ) { Text("确认恢复") }
            },
            dismissButton = { TextButton(onClick = { showRestoreBackupDialog = false }) { Text("取消") } }
        )
    }

    val preview = pendingImportPreview
    if (preview != null) {
        AlertDialog(
            onDismissRequest = { pendingImportPreview = null },
            title = { Text("JSON 导入预览与确认") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("文件校验通过！即将导入以下数据（导入前会自动备份当前数据）：")
                    Text("• 备份版本：v${preview.schemaVersion}")
                    Text("• 导出时间：${formatDeadlineFull(preview.exportedAt)}")
                    Text("• 课表数量：${preview.timetableCount} 个")
                    Text("• 课程数量：${preview.courseCount} 门（${preview.scheduleCount} 个时间段）")
                    Text("• 考勤记录：${preview.attendanceCount} 条")
                    Text("• 任务数量：${preview.taskCount} 条")
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val data = preview.data
                        pendingImportPreview = null
                        onConfirmImportJson(data) { _, msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }
                    }
                ) { Text("确认覆盖导入") }
            },
            dismissButton = { TextButton(onClick = { pendingImportPreview = null }) { Text("取消") } }
        )
    }

    val errMsg = importErrorMessage
    if (errMsg != null) {
        AlertDialog(
            onDismissRequest = { importErrorMessage = null },
            title = { Text("无法导入该 JSON 文件") },
            text = { Text("$errMsg\n\n您原有的本地数据未受任何影响。") },
            confirmButton = { TextButton(onClick = { importErrorMessage = null }) { Text("知道了") } }
        )
    }

    if (showBackgroundInfoDialog) {
        AlertDialog(
            onDismissRequest = { showBackgroundInfoDialog = false },
            title = { Text("后台运行说明") },
            text = {
                Text(
                    "本应用为完全本地离线工具，不常驻后台、不进行后台联网、不伪造自启动能力。\n\n" +
                            "所有课程、考勤与任务数据均实时保存在手机本机数据库中，随时打开即可直接使用。"
                )
            },
            confirmButton = { TextButton(onClick = { showBackgroundInfoDialog = false }) { Text("知道了") } }
        )
    }

    if (showThemeColorDialog) {
        AlertDialog(
            onDismissRequest = { showThemeColorDialog = false },
            title = { Text("自定义主题颜色") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("输入颜色代码（例如 #6750A4）")
                    OutlinedTextField(value = themeColorDraft, onValueChange = { themeColorDraft = it }, singleLine = true)
                    runCatching { parseColorSafe(themeColorDraft, Color.Transparent) }.getOrNull()?.let { color ->
                        Box(Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(8.dp)).background(color))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val valid = runCatching { android.graphics.Color.parseColor(themeColorDraft) }.isSuccess
                    if (valid) {
                        context.getSharedPreferences("appearance", Context.MODE_PRIVATE).edit().putString("theme_color", themeColorDraft).apply()
                        showThemeColorDialog = false
                        (context as? android.app.Activity)?.recreate()
                    }
                }) { Text("应用") }
            },
            dismissButton = { TextButton(onClick = { showThemeColorDialog = false }) { Text("取消") } }
        )
    }

    val selectedBackgroundUri = pendingBackgroundUri
    if (selectedBackgroundUri != null) {
        AlertDialog(
            onDismissRequest = { if (!cropSaving) pendingBackgroundUri = null },
            title = { Text("裁切背景图") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("调整预览后再导入，新的图片会替换当前背景。", style = MaterialTheme.typography.bodySmall)
                    if (cropPreviewBitmap != null) {
                        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            val frameWidth = (260.dp * backgroundAspectRatio).coerceAtMost(maxWidth)
                            Box(
                                Modifier.width(frameWidth)
                                    .height(frameWidth / backgroundAspectRatio)
                                    .clip(RoundedCornerShape(12.dp))
                                    .onSizeChanged { cropFrameSize = it }
                                    .pointerInput(Unit) {
                                        detectTransformGestures { _, pan, zoom, _ ->
                                            val nextScale = (cropScale * zoom).coerceIn(1f, 3f)
                                            val maxX = cropFrameSize.width * (nextScale - 1f) / 2f
                                            val maxY = cropFrameSize.height * (nextScale - 1f) / 2f
                                            val currentX = cropPanX * cropFrameSize.width * (cropScale - 1f) / 2f
                                            val currentY = cropPanY * cropFrameSize.height * (cropScale - 1f) / 2f
                                            cropPanX = if (maxX <= 0f) 0f else ((currentX + pan.x) / maxX).coerceIn(-1f, 1f)
                                            cropPanY = if (maxY <= 0f) 0f else ((currentY + pan.y) / maxY).coerceIn(-1f, 1f)
                                            cropScale = nextScale
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    bitmap = (rotatedCropPreview ?: cropPreviewBitmap!!).asImageBitmap(),
                                    contentDescription = "背景图裁切预览",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize().graphicsLayer {
                                        scaleX = cropScale
                                        scaleY = cropScale
                                        translationX = cropPanX * size.width * (cropScale - 1f) / 2f
                                        translationY = cropPanY * size.height * (cropScale - 1f) / 2f
                                    }
                                )
                            }
                        }
                        Text("单指拖动调整位置，双指捏合缩放", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        BarSliderSettingRow(
                            title = "缩放",
                            valueLabel = "${"%.1f".format(cropScale)}×",
                            value = cropScale,
                            valueRange = 1f..3f,
                            onValueChange = {
                                cropScale = it
                                if (it <= 1f) { cropPanX = 0f; cropPanY = 0f }
                            }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { cropRotation = (cropRotation + 90) % 360 }) { Text("旋转 90°") }
                            OutlinedButton(onClick = { cropScale = 1f; cropPanX = 0f; cropPanY = 0f; cropRotation = 0 }) { Text("重置") }
                        }
                    } else {
                        Text("正在读取图片…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = cropPreviewBitmap != null && !cropSaving,
                    onClick = {
                        cropSaving = true
                        coroutineScope.launch {
                            val newUri = withContext(Dispatchers.IO) {
                                cropAndSaveBackground(context, selectedBackgroundUri, cropScale, cropPanX, cropPanY, cropRotation, backgroundAspectRatio)
                            }
                            cropSaving = false
                            if (newUri != null) {
                                val oldUri = settings.backgroundValue
                                onUpdateSettings(
                                    settings.copy(
                                        backgroundType = "IMAGE",
                                        backgroundValue = newUri,
                                        backgroundImageScale = 1f,
                                        backgroundImageCropPosition = "CENTER"
                                    )
                                )
                                deleteOldCustomBackground(context, oldUri, newUri)
                                pendingBackgroundUri = null
                                Toast.makeText(context, "背景图已裁切并导入", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "图片处理失败，原背景未更改", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                ) { Text(if (cropSaving) "处理中…" else "裁切并导入") }
            },
            dismissButton = {
                TextButton(enabled = !cropSaving, onClick = { pendingBackgroundUri = null }) { Text("取消") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CropPositionOptions(selected: String, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        listOf("CENTER" to "居中", "TOP" to "顶部", "BOTTOM" to "底部", "LEFT" to "左侧", "RIGHT" to "右侧").forEach { (value, label) ->
            FilterChip(selected = selected == value, onClick = { onSelect(value) }, label = { Text(label) })
        }
    }
}

@Composable
private fun SettingsCategoryHeader(
    title: String,
    trailingAction: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(20.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.primary)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        trailingAction?.invoke()
    }
}

@Composable
private fun SwitchSettingRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.scale(0.78f)
        )
    }
}

/**
 * 纯进度条跟手滑块：无小圆点，点击或拖动任意位置，进度条与手指位置 1:1 精准同步
 */
@Composable
internal fun BarSliderSettingRow(
    title: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val fraction = ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start))
        .coerceIn(0f, 1f)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }

        val density = LocalDensity.current
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)

            fun updateFromX(x: Float) {
                val f = (x / widthPx).coerceIn(0f, 1f)
                val mapped = valueRange.start + f * (valueRange.endInclusive - valueRange.start)
                currentOnValueChange(mapped)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .pointerInput(valueRange, widthPx) {
                        detectTapGestures { offset -> updateFromX(offset.x) }
                    }
                    .pointerInput(valueRange, widthPx) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            updateFromX(change.position.x)
                        }
                    },
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(12.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionSettingRow(
    title: String,
    subtitle: String,
    buttonText: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        OutlinedButton(onClick = onClick, enabled = enabled) { Text(buttonText) }
    }
}

private fun decodeBackgroundBitmap(context: Context, uri: Uri, maxDimension: Int): Bitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > maxDimension || bounds.outHeight / sample > maxDimension) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    } catch (_: Exception) {
        null
    }
}

private fun cropAndSaveBackground(
    context: Context,
    sourceUri: Uri,
    zoom: Float,
    panX: Float,
    panY: Float,
    rotation: Int,
    targetAspectRatio: Float
): String? {
    return try {
        val decoded = decodeBackgroundBitmap(context, sourceUri, 3600) ?: return null
        val source = rotateBackgroundBitmap(decoded, rotation)
        val aspect = targetAspectRatio.coerceIn(0.4f, 2f)
        val baseWidth: Float
        val baseHeight: Float
        if (source.width.toFloat() / source.height > aspect) {
            baseHeight = source.height.toFloat()
            baseWidth = baseHeight * aspect
        } else {
            baseWidth = source.width.toFloat()
            baseHeight = baseWidth / aspect
        }
        val safeZoom = zoom.coerceIn(1f, 3f)
        val cropWidth = (baseWidth / safeZoom).roundToInt().coerceIn(1, source.width)
        val cropHeight = (baseHeight / safeZoom).roundToInt().coerceIn(1, source.height)
        val maxX = (source.width - cropWidth) / 2f
        val maxY = (source.height - cropHeight) / 2f
        val left = (maxX - panX.coerceIn(-1f, 1f) * maxX).roundToInt().coerceIn(0, source.width - cropWidth)
        val top = (maxY - panY.coerceIn(-1f, 1f) * maxY).roundToInt().coerceIn(0, source.height - cropHeight)
        val cropped = Bitmap.createBitmap(source, left, top, cropWidth, cropHeight)
        val file = File(context.filesDir, "custom_bg_${System.currentTimeMillis()}.jpg")
        val saved = FileOutputStream(file).use { cropped.compress(Bitmap.CompressFormat.JPEG, 94, it) }
        if (!saved) {
            file.delete()
            null
        } else Uri.fromFile(file).toString()
    } catch (_: Exception) {
        null
    }
}

private fun rotateBackgroundBitmap(bitmap: Bitmap, degrees: Int): Bitmap {
    val normalized = ((degrees % 360) + 360) % 360
    if (normalized == 0) return bitmap
    val matrix = Matrix().apply { postRotate(normalized.toFloat()) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}

private fun deleteOldCustomBackground(context: Context, oldUri: String, newUri: String) {
    runCatching {
        val oldFile = File(Uri.parse(oldUri).path ?: return)
        val newFile = File(Uri.parse(newUri).path ?: return)
        if (oldFile.parentFile?.canonicalPath == context.filesDir.canonicalPath &&
            oldFile.name.startsWith("custom_bg_") && oldFile.canonicalPath != newFile.canonicalPath
        ) oldFile.delete()
    }
}

private fun openBatterySettings(context: Context) {
    try {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        try {
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
            context.startActivity(fallback)
        } catch (_: Exception) {
            Toast.makeText(context, "无法打开系统电池设置页", Toast.LENGTH_SHORT).show()
        }
    }
}

private fun clearWebViewCache() {
    try {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
    } catch (_: Exception) {
    }
}
