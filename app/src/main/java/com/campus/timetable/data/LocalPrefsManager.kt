package com.campus.timetable.data.local

import android.content.Context
import com.campus.timetable.data.local.entity.AppSettingsEntity
import com.campus.timetable.data.local.entity.TimetableEntity
import com.campus.timetable.domain.AttendanceRuleConfig
import com.campus.timetable.domain.CourseLeaveOverride
import com.campus.timetable.domain.LeaveCalcMode
import com.campus.timetable.domain.RetakeWarningCalculator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class AppearancePreset(
    val id: String,
    val name: String,
    val showSaturday: Boolean,
    val showSunday: Boolean,
    val showNonCurrentWeekCourses: Boolean,
    val cellHeightDp: Int,
    val cardCornerRadiusDp: Int,
    val cardAlpha: Float,
    val globalUiAlpha: Float,
    val textSizeSp: Int,
    val textColorHex: String,
    val backgroundType: String,
    val backgroundValue: String,
    val showRetakeWarning: Boolean,
    val retakeWarningMinLevel: String,
    val retakeWarningAlpha: Float,
    val showRiskWarning: Boolean,
    val riskWarningMinLevel: String,
    val riskWarningAlpha: Float,
    val backgroundImageScale: Float,
    val backgroundImageCropPosition: String,
    val bottomBarAlpha: Float,
    val weekHeaderAlpha: Float,
    val popupMenuAlpha: Float,
    val taskCardAlpha: Float,
    val taskCardColorHex: String,
    val scheduleTaskCardAlpha: Float,
    val scheduleTextColorMode: String
)

data class TimeSchedulePreset(
    val id: String,
    val name: String,
    val semesterStartDate: String,
    val totalWeeks: Int,
    val periodsPerDay: Int,
    val periodTimesJson: String
)

class LocalPrefsManager(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        "campus_timetable_local_prefs",
        Context.MODE_PRIVATE
    )

    private val _attendanceRule = MutableStateFlow(loadAttendanceRule())
    val attendanceRule: StateFlow<AttendanceRuleConfig> = _attendanceRule.asStateFlow()

    private val _courseLeaveOverrides = MutableStateFlow(loadCourseLeaveOverrides())
    val courseLeaveOverrides: StateFlow<Map<Long, CourseLeaveOverride>> = _courseLeaveOverrides.asStateFlow()

    private val _appearancePresets = MutableStateFlow(loadAppearancePresets())
    val appearancePresets: StateFlow<List<AppearancePreset>> = _appearancePresets.asStateFlow()

    private val _timePresets = MutableStateFlow(loadTimePresets())
    val timePresets: StateFlow<List<TimeSchedulePreset>> = _timePresets.asStateFlow()

    init {
        RetakeWarningCalculator.activeRule = _attendanceRule.value
        RetakeWarningCalculator.courseLeaveOverrides = _courseLeaveOverrides.value
    }

    fun shouldShowUpdateNotes(versionName: String): Boolean =
        prefs.getString(KEY_LAST_UPDATE_NOTES_VERSION, null) != versionName

    fun markUpdateNotesShown(versionName: String) {
        prefs.edit().putString(KEY_LAST_UPDATE_NOTES_VERSION, versionName).apply()
    }

    fun shouldShowFeatureGuide(): Boolean = !prefs.getBoolean(KEY_FEATURE_GUIDE_SHOWN, false)

    fun markFeatureGuideShown() {
        prefs.edit().putBoolean(KEY_FEATURE_GUIDE_SHOWN, true).apply()
    }

    fun isAcrylicBarsEnabled(): Boolean = prefs.getBoolean(KEY_ACRYLIC_BARS, true)

    fun setAcrylicBarsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ACRYLIC_BARS, enabled).apply()
        _acrylicBarsEnabled.value = enabled
    }

    private val _acrylicBarsEnabled = MutableStateFlow(isAcrylicBarsEnabled())
    val acrylicBarsEnabled: StateFlow<Boolean> = _acrylicBarsEnabled.asStateFlow()

    private val _scheduleCardShadowsEnabled = MutableStateFlow(prefs.getBoolean(KEY_SCHEDULE_CARD_SHADOWS, true))
    val scheduleCardShadowsEnabled: StateFlow<Boolean> = _scheduleCardShadowsEnabled.asStateFlow()

    fun setScheduleCardShadowsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SCHEDULE_CARD_SHADOWS, enabled).apply()
        _scheduleCardShadowsEnabled.value = enabled
    }

    fun updateAttendanceRule(config: AttendanceRuleConfig) {
        val safe = config.copy(
            retakeLimitDenominator = config.retakeLimitDenominator.coerceIn(2, 12),
            leaveRatioCount = config.leaveRatioCount.coerceIn(2, 10)
        )
        prefs.edit()
            .putInt(KEY_RETAKE_DENOMINATOR, safe.retakeLimitDenominator)
            .putString(KEY_LEAVE_MODE, safe.leaveCalcMode.name)
            .putInt(KEY_LEAVE_RATIO, safe.leaveRatioCount)
            .apply()
        RetakeWarningCalculator.activeRule = safe
        _attendanceRule.value = safe
    }

    fun setCourseLeaveOverride(courseId: Long, override: CourseLeaveOverride?) {
        val mutable = _courseLeaveOverrides.value.toMutableMap()
        if (override == null) {
            mutable.remove(courseId)
        } else {
            mutable[courseId] = override.copy(
                leaveRatioCount = override.leaveRatioCount.coerceIn(2, 10)
            )
        }
        persistCourseLeaveOverrides(mutable)
        RetakeWarningCalculator.courseLeaveOverrides = mutable
        _courseLeaveOverrides.value = mutable
    }

    fun saveAppearancePreset(name: String, settings: AppSettingsEntity) {
        val cleanName = name.trim().ifBlank { "外观方案 ${_appearancePresets.value.size + 1}" }
        val newPreset = AppearancePreset(
            id = "preset_${System.currentTimeMillis()}",
            name = cleanName,
            showSaturday = settings.showSaturday,
            showSunday = settings.showSunday,
            showNonCurrentWeekCourses = settings.showNonCurrentWeekCourses,
            cellHeightDp = settings.cellHeightDp,
            cardCornerRadiusDp = settings.cardCornerRadiusDp,
            cardAlpha = settings.cardAlpha,
            globalUiAlpha = settings.globalUiAlpha,
            textSizeSp = settings.textSizeSp,
            textColorHex = settings.textColorHex,
            backgroundType = settings.backgroundType,
            backgroundValue = settings.backgroundValue,
            showRetakeWarning = settings.showRetakeWarning,
            retakeWarningMinLevel = settings.retakeWarningMinLevel,
            retakeWarningAlpha = settings.retakeWarningAlpha,
            showRiskWarning = settings.showRiskWarning,
            riskWarningMinLevel = settings.riskWarningMinLevel,
            riskWarningAlpha = settings.riskWarningAlpha,
            backgroundImageScale = settings.backgroundImageScale,
            backgroundImageCropPosition = settings.backgroundImageCropPosition,
            bottomBarAlpha = settings.bottomBarAlpha,
            weekHeaderAlpha = settings.weekHeaderAlpha,
            popupMenuAlpha = settings.popupMenuAlpha,
            taskCardAlpha = settings.taskCardAlpha,
            taskCardColorHex = settings.taskCardColorHex,
            scheduleTaskCardAlpha = settings.scheduleTaskCardAlpha,
            scheduleTextColorMode = settings.scheduleTextColorMode
        )
        val updated = (_appearancePresets.value + newPreset).takeLast(10)
        persistAppearancePresets(updated)
        _appearancePresets.value = updated
    }

    fun deleteAppearancePreset(presetId: String) {
        val updated = _appearancePresets.value.filterNot { it.id == presetId }
        persistAppearancePresets(updated)
        _appearancePresets.value = updated
    }

    fun saveTimePreset(name: String, timetable: TimetableEntity) {
        val cleanName = name.trim().ifBlank { "作息方案 ${_timePresets.value.size + 1}" }
        val newPreset = TimeSchedulePreset(
            id = "time_${System.currentTimeMillis()}",
            name = cleanName,
            semesterStartDate = timetable.semesterStartDate,
            totalWeeks = timetable.totalWeeks,
            periodsPerDay = timetable.periodsPerDay,
            periodTimesJson = timetable.periodTimesJson
        )
        val updated = (_timePresets.value + newPreset).takeLast(10)
        persistTimePresets(updated)
        _timePresets.value = updated
    }

    fun deleteTimePreset(presetId: String) {
        val updated = _timePresets.value.filterNot { it.id == presetId }
        persistTimePresets(updated)
        _timePresets.value = updated
    }

    private fun loadAttendanceRule(): AttendanceRuleConfig {
        val denom = prefs.getInt(KEY_RETAKE_DENOMINATOR, 4).coerceIn(2, 12)
        val modeName = prefs.getString(KEY_LEAVE_MODE, LeaveCalcMode.EQUAL.name) ?: LeaveCalcMode.EQUAL.name
        val mode = try {
            LeaveCalcMode.valueOf(modeName)
        } catch (_: Exception) {
            LeaveCalcMode.EQUAL
        }
        val ratio = prefs.getInt(KEY_LEAVE_RATIO, 3).coerceIn(2, 10)
        return AttendanceRuleConfig(
            retakeLimitDenominator = denom,
            leaveCalcMode = mode,
            leaveRatioCount = ratio
        )
    }

    private fun loadCourseLeaveOverrides(): Map<Long, CourseLeaveOverride> {
        val raw = prefs.getString(KEY_COURSE_LEAVE_OVERRIDES, null) ?: return emptyMap()
        return try {
            val obj = JSONObject(raw)
            val result = mutableMapOf<Long, CourseLeaveOverride>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val courseId = key.toLongOrNull() ?: continue
                val item = obj.optJSONObject(key) ?: continue
                val modeName = item.optString("mode", LeaveCalcMode.EQUAL.name)
                val mode = try {
                    LeaveCalcMode.valueOf(modeName)
                } catch (_: Exception) {
                    LeaveCalcMode.EQUAL
                }
                val ratio = item.optInt("ratio", 3).coerceIn(2, 10)
                result[courseId] = CourseLeaveOverride(mode, ratio)
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun persistCourseLeaveOverrides(map: Map<Long, CourseLeaveOverride>) {
        val obj = JSONObject()
        map.forEach { (courseId, rule) ->
            obj.put(
                courseId.toString(),
                JSONObject().apply {
                    put("mode", rule.leaveCalcMode.name)
                    put("ratio", rule.leaveRatioCount)
                }
            )
        }
        prefs.edit().putString(KEY_COURSE_LEAVE_OVERRIDES, obj.toString()).apply()
    }

    private fun loadAppearancePresets(): List<AppearancePreset> {
        val raw = prefs.getString(KEY_APPEARANCE_PRESETS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                AppearancePreset(
                    id = o.optString("id", "preset_$i"),
                    name = o.optString("name", "方案 ${i + 1}"),
                    showSaturday = o.optBoolean("showSaturday", true),
                    showSunday = o.optBoolean("showSunday", true),
                    showNonCurrentWeekCourses = o.optBoolean("showNonCurrentWeekCourses", false),
                    cellHeightDp = o.optInt("cellHeightDp", 60),
                    cardCornerRadiusDp = o.optInt("cardCornerRadiusDp", 8),
                    cardAlpha = o.optDouble("cardAlpha", 0.72).toFloat(),
                    globalUiAlpha = o.optDouble("globalUiAlpha", 0.78).toFloat(),
                    textSizeSp = o.optInt("textSizeSp", 12),
                    textColorHex = o.optString("textColorHex", "#FFFFFF"),
                    backgroundType = o.optString("backgroundType", "COLOR"),
                    backgroundValue = o.optString("backgroundValue", "#F7F9FC"),
                    showRetakeWarning = o.optBoolean("showRetakeWarning", true),
                    retakeWarningMinLevel = o.optString("retakeWarningMinLevel", "LOW"),
                    retakeWarningAlpha = o.optDouble("retakeWarningAlpha", 0.78).toFloat(),
                    showRiskWarning = o.optBoolean("showRiskWarning", true),
                    riskWarningMinLevel = o.optString("riskWarningMinLevel", "SAFE"),
                    riskWarningAlpha = o.optDouble("riskWarningAlpha", 0.78).toFloat(),
                    backgroundImageScale = o.optDouble("backgroundImageScale", 1.0).toFloat(),
                    backgroundImageCropPosition = o.optString("backgroundImageCropPosition", "CENTER"),
                    bottomBarAlpha = o.optDouble("bottomBarAlpha", 0.56).toFloat(),
                    weekHeaderAlpha = o.optDouble("weekHeaderAlpha", 0.48).toFloat(),
                    popupMenuAlpha = o.optDouble("popupMenuAlpha", 0.92).toFloat(),
                    taskCardAlpha = o.optDouble("taskCardAlpha", 0.9).toFloat(),
                    taskCardColorHex = o.optString("taskCardColorHex", "#EAF2FF"),
                    scheduleTaskCardAlpha = o.optDouble("scheduleTaskCardAlpha", 0.82).toFloat(),
                    scheduleTextColorMode = o.optString("scheduleTextColorMode", "BLACK")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun persistAppearancePresets(list: List<AppearancePreset>) {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("showSaturday", p.showSaturday)
                    put("showSunday", p.showSunday)
                    put("showNonCurrentWeekCourses", p.showNonCurrentWeekCourses)
                    put("cellHeightDp", p.cellHeightDp)
                    put("cardCornerRadiusDp", p.cardCornerRadiusDp)
                    put("cardAlpha", p.cardAlpha.toDouble())
                    put("globalUiAlpha", p.globalUiAlpha.toDouble())
                    put("textSizeSp", p.textSizeSp)
                    put("textColorHex", p.textColorHex)
                    put("backgroundType", p.backgroundType)
                    put("backgroundValue", p.backgroundValue)
                    put("showRetakeWarning", p.showRetakeWarning)
                    put("retakeWarningMinLevel", p.retakeWarningMinLevel)
                    put("retakeWarningAlpha", p.retakeWarningAlpha.toDouble())
                    put("showRiskWarning", p.showRiskWarning)
                    put("riskWarningMinLevel", p.riskWarningMinLevel)
                    put("riskWarningAlpha", p.riskWarningAlpha.toDouble())
                    put("backgroundImageScale", p.backgroundImageScale.toDouble())
                    put("backgroundImageCropPosition", p.backgroundImageCropPosition)
                    put("bottomBarAlpha", p.bottomBarAlpha.toDouble())
                    put("weekHeaderAlpha", p.weekHeaderAlpha.toDouble())
                    put("popupMenuAlpha", p.popupMenuAlpha.toDouble())
                    put("taskCardAlpha", p.taskCardAlpha.toDouble())
                    put("taskCardColorHex", p.taskCardColorHex)
                    put("scheduleTaskCardAlpha", p.scheduleTaskCardAlpha.toDouble())
                    put("scheduleTextColorMode", p.scheduleTextColorMode)
                }
            )
        }
        prefs.edit().putString(KEY_APPEARANCE_PRESETS, arr.toString()).apply()
    }

    private fun loadTimePresets(): List<TimeSchedulePreset> {
        val raw = prefs.getString(KEY_TIME_PRESETS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                TimeSchedulePreset(
                    id = o.optString("id", "time_$i"),
                    name = o.optString("name", "作息方案 ${i + 1}"),
                    semesterStartDate = o.optString("semesterStartDate", ""),
                    totalWeeks = o.optInt("totalWeeks", 20),
                    periodsPerDay = o.optInt("periodsPerDay", 12),
                    periodTimesJson = o.optString("periodTimesJson", "[]")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun persistTimePresets(list: List<TimeSchedulePreset>) {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("semesterStartDate", p.semesterStartDate)
                    put("totalWeeks", p.totalWeeks)
                    put("periodsPerDay", p.periodsPerDay)
                    put("periodTimesJson", p.periodTimesJson)
                }
            )
        }
        prefs.edit().putString(KEY_TIME_PRESETS, arr.toString()).apply()
    }

    companion object {
        private const val KEY_RETAKE_DENOMINATOR = "retake_limit_denominator"
        private const val KEY_LEAVE_MODE = "leave_calc_mode"
        private const val KEY_LEAVE_RATIO = "leave_ratio_count"
        private const val KEY_COURSE_LEAVE_OVERRIDES = "course_leave_overrides_json"
        private const val KEY_APPEARANCE_PRESETS = "appearance_presets_json"
        private const val KEY_TIME_PRESETS = "time_schedule_presets_json"
        private const val KEY_LAST_UPDATE_NOTES_VERSION = "last_update_notes_version"
        private const val KEY_FEATURE_GUIDE_SHOWN = "feature_guide_shown"
        private const val KEY_ACRYLIC_BARS = "acrylic_bars_enabled"
        private const val KEY_SCHEDULE_CARD_SHADOWS = "schedule_card_shadows_enabled"
    }
}
