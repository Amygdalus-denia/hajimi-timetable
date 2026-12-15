package com.campus.timetable.data.importer

import org.json.JSONArray
import org.json.JSONObject

data class ParsedCourseDraft(
    val tempId: Int,
    val name: String,
    val teacher: String = "",
    val location: String = "",
    val dayOfWeek: Int = 1,
    val startPeriod: Int = 1,
    val endPeriod: Int = 2,
    val weeks: List<Int> = (1..16).toList(),
    val weekType: String = "ALL",
    val colorHex: String = "#3B82F6"
)

data class ParsedImportResult(
    val adapterName: String,
    val courses: List<ParsedCourseDraft>,
    val errorMessage: String? = null
)

interface ScheduleParserAdapter {
    val adapterName: String
    fun parse(domPayload: JSONObject): List<ParsedCourseDraft>
}

object EduSystemParser {

    internal const val COURSE_SEPARATOR = "<<<COURSE_SEP>>>"

    private val IMPORT_COLORS = listOf(
        "#6386B8", "#5B9A86", "#C39A4A", "#8875B2",
        "#B87591", "#5795A0", "#687FB4", "#4E9A8B", "#C47F59"
    )

    private val adapters: List<ScheduleParserAdapter> = listOf(
        GridTableParserAdapter(),
        ListTableParserAdapter()
    )

    /**
     * 精准 DOM 提取：
     * - 块级标签 (DIV/P/BR/LI/HR) 换行
     * - 内联标签 (SPAN/FONT/A/B) 补空格而不换行，既防粘连又不拆散同行信息
     * - 仅按正方标准课程容器 .timetable_con 显式切分多门课
     */
    val DOM_EXTRACT_JS: String = """
        (function() {
            function isBlockTag(tag) {
                return tag === 'DIV' || tag === 'P' || tag === 'LI' || tag === 'TR' ||
                    tag === 'H1' || tag === 'H2' || tag === 'H3' || tag === 'H4' ||
                    tag === 'H5' || tag === 'H6' || tag === 'HR';
            }
            function extractCleanText(node) {
                if (!node) return '';
                if (node.nodeType === 3) {
                    return (node.nodeValue || '').replace(/\s+/g, ' ');
                }
                if (node.nodeType !== 1) return '';
                var tag = (node.tagName || '').toUpperCase();
                if (tag === 'BR') return '\n';
                if (tag === 'SCRIPT' || tag === 'STYLE') return '';
                var out = '';
                for (var i = 0; i < node.childNodes.length; i++) {
                    var child = node.childNodes[i];
                    var childText = extractCleanText(child);
                    if (!childText) continue;
                    var childTag = child.nodeType === 1 ? (child.tagName || '').toUpperCase() : '';
                    var childIsBlock = isBlockTag(childTag) || childTag === 'BR';
                    if (out && !out.endsWith('\n') && !childText.startsWith('\n')) {
                        if (childIsBlock) {
                            out += '\n';
                        } else if (!out.endsWith(' ') && !childText.startsWith(' ')) {
                            out += ' ';
                        }
                    }
                    out += childText;
                    if (childIsBlock && !out.endsWith('\n')) {
                        out += '\n';
                    }
                }
                if (isBlockTag(tag) && out && !out.endsWith('\n')) {
                    out += '\n';
                }
                return out;
            }
            function cleanLineText(node) {
                if (!node) return '';
                var clone = node.cloneNode(true);
                var hidden = clone.querySelectorAll('script, style, svg, i, .fa, [aria-hidden="true"]');
                for (var i = 0; i < hidden.length; i++) hidden[i].remove();
                return (clone.innerText || clone.textContent || '').replace(/\s+/g, ' ').trim();
            }
            function describeCourseBlock(block) {
                var titleNode = block.querySelector('u.title') || block.querySelector('.title');
                var rows = block.querySelectorAll('p');
                var infoRows = [];
                var fields = {};
                var extraFields = [];
                for (var i = 0; i < rows.length; i++) {
                    var labels = [];
                    var marked = rows[i].querySelectorAll('[title]');
                    for (var j = 0; j < marked.length; j++) {
                        var label = marked[j].getAttribute('title') || '';
                        labels.push({tag: marked[j].tagName.toLowerCase(), title: label, text: cleanLineText(marked[j])});
                        // In this timetable the icon/label is inside span; value follows it in a sibling font.
                        var valueParts = [];
                        for (var n = marked[j].nextSibling; n; n = n.nextSibling) {
                            if (n.nodeType === 3 && (n.nodeValue || '').trim()) valueParts.push((n.nodeValue || '').trim());
                            else if (n.nodeType === 1) valueParts.push(cleanLineText(n));
                        }
                        var fieldValue = valueParts.join(' ').replace(/\s+/g, ' ').trim();
                        if (fieldValue) {
                            var key = label === '节/周' ? 'scheduleText' : label === '上课地点' ? 'location' : label.trim() === '教师' ? 'teacher' : label === '教学班名称' ? 'className' : label === '教学班组成' ? 'classComposition' : label === '考核方式' ? 'assessmentMethod' : '';
                            if (key) { if (!fields[key]) fields[key] = []; fields[key].push(fieldValue); }
                            else extraFields.push({title: label, text: fieldValue});
                        }
                    }
                    infoRows.push({html: rows[i].outerHTML || '', text: cleanLineText(rows[i]), titledElements: labels});
                }
                Object.keys(fields).forEach(function(key) { fields[key] = fields[key].join(' / '); });
                return {className: block.className || '', id: block.id || '', titleElement: titleNode ? titleNode.outerHTML : '', courseName: titleNode ? cleanLineText(titleNode) : '', fields: fields, extraFields: extraFields, infoRows: infoRows, rawText: cleanLineText(block)};
            }
            var courseDebug = [];
            function extractCellText(td) {
                var blocks = td.querySelectorAll('.timetable_con');
                if (blocks && blocks.length > 0) {
                    var segs = [];
                    for (var i = 0; i < blocks.length; i++) {
                        var t = extractCleanText(blocks[i]).trim();
                        if (t) { segs.push(t); courseDebug.push(describeCourseBlock(blocks[i])); }
                    }
                    if (segs.length > 0) return segs.join('\n<<<COURSE_SEP>>>\n');
                }
                return (extractCleanText(td) || td.innerText || td.textContent || '').trim();
            }
            function extractTablesFromDoc(doc) {
                var results = [];
                if (!doc) return results;
                var tables = doc.querySelectorAll('table');
                for (var t = 0; t < tables.length; t++) {
                    var rows = [];
                    var trs = tables[t].querySelectorAll('tr');
                    for (var r = 0; r < trs.length; r++) {
                        var cells = [];
                        var tds = trs[r].querySelectorAll('th, td');
                        for (var c = 0; c < tds.length; c++) {
                            var el = tds[c];
                            var cellText = extractCellText(el);
                            var structured = [];
                            var courseNodes = el.querySelectorAll('.timetable_con');
                            for (var k = 0; k < courseNodes.length; k++) structured.push(describeCourseBlock(courseNodes[k]));
                            cells.push({text: cellText, rowSpan: el.rowSpan || 1, colSpan: el.colSpan || 1, courses: structured});
                        }
                        if (cells.length > 0) rows.push(cells);
                    }
                    if (rows.length >= 2) results.push(rows);
                }
                var iframes = doc.querySelectorAll('iframe, frame');
                for (var f = 0; f < iframes.length; f++) {
                    try {
                        var childDoc = iframes[f].contentDocument || iframes[f].contentWindow.document;
                        if (childDoc) {
                            results = results.concat(extractTablesFromDoc(childDoc));
                        }
                    } catch (e) {}
                }
                return results;
            }
            return JSON.stringify({
                url: window.location.href,
                title: document.title || '',
                tables: extractTablesFromDoc(document),
                courseDebug: courseDebug
            });
        })();
    """.trimIndent()

    fun parseFromWebViewResult(rawJsResult: String?): ParsedImportResult {
        if (rawJsResult.isNullOrBlank() || rawJsResult == "null") {
            return ParsedImportResult("无", emptyList(), "未能从当前页面读取到内容，请确认页面已完全加载。")
        }

        val unwrappedJson = try {
            JSONObject("{\"v\":$rawJsResult}").optString("v", "")
        } catch (_: Exception) {
            rawJsResult
        }

        val payload = try {
            JSONObject(unwrappedJson)
        } catch (_: Exception) {
            return ParsedImportResult("无", emptyList(), "页面数据格式异常，未能识别出有效表格。")
        }

        val tables = payload.optJSONArray("tables")
        android.util.Log.d("EduSystemParser", "DOM_DEBUG=" + payload.optJSONArray("courseDebug")?.toString())
        if (tables == null || tables.length() == 0) {
            return ParsedImportResult(
                "无",
                emptyList(),
                "当前页面未检测到课表表格。请确认已登录教务系统并进入「个人课表」页面后再点击解析。"
            )
        }

        for (adapter in adapters) {
            val parsed = adapter.parse(payload)
            if (parsed.isNotEmpty()) {
                val normalizedCourses = mergeSameSlotDrafts(mergeAdjustedCourseNames(parsed))
                val colorMap = mutableMapOf<String, String>()
                val colored = normalizedCourses.mapIndexed { idx, item ->
                    val color = colorMap.getOrPut(item.name) {
                        IMPORT_COLORS[colorMap.size % IMPORT_COLORS.size]
                    }
                    item.copy(tempId = idx + 1, colorHex = color)
                }
                return ParsedImportResult(adapter.adapterName, colored)
            }
        }

        return ParsedImportResult(
            "无匹配适配器",
            emptyList(),
            "检测到 ${tables.length()} 个表格，但未能识别出标准课程结构。可切换至列表课表页重试，或使用「+」手动录入。"
        )
    }

    /**
     * 合并同一门课在相同星期、节次、地点的碎片周次（避免重复卡片）
     */
    private fun mergeSameSlotDrafts(list: List<ParsedCourseDraft>): List<ParsedCourseDraft> {
        val grouped = linkedMapOf<String, MutableList<ParsedCourseDraft>>()
        list.forEach { item ->
            val locKey = item.location.lowercase().replace(Regex("""\s+"""), "")
            val key = "${item.name}|${item.dayOfWeek}|${item.startPeriod}|${item.endPeriod}|$locKey"
            grouped.getOrPut(key) { mutableListOf() }.add(item)
        }
        return grouped.values.map { group ->
            val first = group.first()
            val mergedWeeks = group.flatMap { it.weeks }.distinct().sorted()
            val mergedTeacher = group.firstOrNull { it.teacher.isNotBlank() }?.teacher ?: first.teacher
            val mergedLocation = group.firstOrNull { it.location.isNotBlank() }?.location ?: first.location
            val mergedWeekType = when {
                mergedWeeks.isEmpty() -> "ALL"
                mergedWeeks.all { it % 2 == 1 } && mergedWeeks.size > 1 -> "ODD"
                mergedWeeks.all { it % 2 == 0 } && mergedWeeks.size > 1 -> "EVEN"
                mergedWeeks.size == (mergedWeeks.last() - mergedWeeks.first() + 1) -> "ALL"
                else -> "CUSTOM"
            }
            first.copy(
                teacher = mergedTeacher,
                location = mergedLocation,
                weeks = mergedWeeks,
                weekType = mergedWeekType
            )
        }.sortedWith(compareBy({ it.dayOfWeek }, { it.startPeriod }, { it.name }))
    }

    internal fun splitCellIntoCourseBlocks(cellText: String): List<String> {
        val normalized = cellText.replace("\r\n", "\n").replace("\r", "\n").trim()
        if (normalized.length < 2) return emptyList()

        // 若 JS 已按 .timetable_con 精准切分，直接信任该切分结果，不再二次拆散
        if (normalized.contains(COURSE_SEPARATOR)) {
            return normalized.split(COURSE_SEPARATOR)
                .map { it.trim() }
                .filter { it.length >= 2 }
        }

        val primarySegments = normalized.split(Regex("""---+|===+"""))
            .map { it.trim() }
            .filter { it.length >= 2 }

        val result = mutableListOf<String>()
        primarySegments.forEach { seg ->
            val lines = seg.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.isEmpty()) return@forEach

            // 连续相邻的时间/周次行归属同一门课，不重复作为新课锚点
            val rawScheduleIndices = lines.indices.filter { idx -> isScheduleMetaLine(lines[idx]) }
            val scheduleLineIndices = mutableListOf<Int>()
            rawScheduleIndices.forEach { idx ->
                if (scheduleLineIndices.isEmpty() || idx > scheduleLineIndices.last() + 1) {
                    scheduleLineIndices.add(idx)
                }
            }

            if (scheduleLineIndices.size <= 1) {
                result.add(lines.joinToString("\n"))
            } else {
                val startIndices = mutableListOf(0)
                for (i in 1 until scheduleLineIndices.size) {
                    var candidateStart = (scheduleLineIndices[i] - 1).coerceAtLeast(startIndices.last() + 1)
                    if (candidateStart > startIndices.last() + 1 && isPureAdjustmentTag(lines[candidateStart - 1])) {
                        candidateStart -= 1
                    }
                    if (candidateStart < lines.size) {
                        startIndices.add(candidateStart)
                    }
                }
                for (i in startIndices.indices) {
                    val from = startIndices[i]
                    val to = if (i + 1 < startIndices.size) startIndices[i + 1] else lines.size
                    if (from < to) {
                        result.add(lines.subList(from, to).joinToString("\n"))
                    }
                }
            }
        }
        return result
    }

    private fun isPureAdjustmentTag(line: String): Boolean {
        return Regex("""^[\[【(（]?\s*(?:已?调课?|调停)\s*[]】)）]?$""").matches(line.trim())
    }

    private fun isScheduleMetaLine(line: String): Boolean {
        val hasWeek = Regex("""\d{1,2}\s*[-~至]?\s*\d{0,2}\s*[(（]?[单双]?周""").containsMatchIn(line)
        val hasPeriod = Regex("""第?0?\d{1,2}\s*[-,~至]\s*0?\d{1,2}\s*节""").containsMatchIn(line)
        return hasWeek || hasPeriod
    }

    private fun mergeAdjustedCourseNames(rawList: List<ParsedCourseDraft>): List<ParsedCourseDraft> {
        val tagCleaned = rawList.map { item ->
            item.copy(name = stripExplicitAdjustmentTag(item.name))
        }
        val knownNames = tagCleaned.map { it.name }.toSet()

        return tagCleaned.map { item ->
            val n = item.name
            val mergedName = when {
                n.startsWith("调") && n.length >= 3 && knownNames.contains(n.removePrefix("调").trim()) ->
                    n.removePrefix("调").trim()
                n.endsWith("调") && n.length >= 3 && knownNames.contains(n.removeSuffix("调").trim()) ->
                    n.removeSuffix("调").trim()
                else -> n
            }
            item.copy(name = mergedName)
        }
    }

    private fun stripExplicitAdjustmentTag(name: String): String {
        var result = name.trim()
            .replace(Regex("""[\[【(（]\s*(?:已?调课?|调停)\s*[]】)）]"""), "")
            .replace(Regex("""^[\[【(（]?\s*(?:已?调课?|调停)\s*[]】)）]\s*"""), "")
            .replace(Regex("""\s*[\[【(（]\s*(?:已?调课?|调停)\s*[]】)）]?$"""), "")
            .replace(Regex("""^(?:已?调课?)\s*[:：\-—·\s]+"""), "")
            .replace(Regex("""[:：\-—·\s]+(?:已?调课?)$"""), "")
            .trim()

        val protectedLeadingChars = setOf('制', '研', '查', '度', '控', '节', '整', '味', '理', '试', '和', '色', '音', '酒', '香', '解', '频', '幅', '相', '速', '压', '温', '光')
        if (result.startsWith("调") && result.length >= 3 && result[1] !in protectedLeadingChars) {
            result = result.removePrefix("调").trim()
        }

        val protectedTrailingChars = setOf('空', '协', '音', '格', '基', '色', '声', '曲', '情', '强', '微', '联', '统', '解', '单', '高', '低', '主', '副')
        if (result.endsWith("调") && result.length >= 3 && result[result.length - 2] !in protectedTrailingChars) {
            result = result.removeSuffix("调").trim()
        }

        return result.ifBlank { name.trim() }
    }

    internal fun parseWeeksFromText(text: String, defaultMaxWeek: Int = 16): Pair<List<Int>, String> {
        val isOdd = text.contains("单周") || text.contains("(单)") || text.contains("（单）") || text.contains("单)")
        val isEven = text.contains("双周") || text.contains("(双)") || text.contains("（双）") || text.contains("双)")

        val weekSet = mutableSetOf<Int>()
        val rangeRegex = Regex("""(\d{1,2})\s*[-~至]\s*(\d{1,2})""")
        val weekBlockRegex = Regex("""[\[（(]?[\d,\-~\s至]+(?:[(（]?[单双]?周[)）]?|周[(（]?[单双][)）]?)[]）)]?""")
        val weekBlocks = weekBlockRegex.findAll(text).map { it.value }.toList()

        if (weekBlocks.isNotEmpty()) {
            weekBlocks.forEach { block ->
                val blockOdd = block.contains("单") || isOdd
                val blockEven = block.contains("双") || isEven
                val ranges = rangeRegex.findAll(block).toList()
                if (ranges.isNotEmpty()) {
                    ranges.forEach { m ->
                        val s = m.groupValues.getOrNull(1)?.toIntOrNull() ?: 1
                        val e = m.groupValues.getOrNull(2)?.toIntOrNull() ?: defaultMaxWeek
                        if (s in 1..30 && e in s..30) {
                            for (w in s..e) {
                                if (blockOdd && w % 2 == 0) continue
                                if (blockEven && w % 2 == 1) continue
                                weekSet.add(w)
                            }
                        }
                    }
                } else {
                    Regex("""\d{1,2}""").findAll(block).forEach { m ->
                        val w = m.value.toIntOrNull()
                        if (w != null && w in 1..30) weekSet.add(w)
                    }
                }
            }
            if (weekSet.isNotEmpty()) {
                val sorted = weekSet.sorted()
                val type = when {
                    isOdd -> "ODD"
                    isEven -> "EVEN"
                    sorted.size == (sorted.last() - sorted.first() + 1) -> "ALL"
                    else -> "CUSTOM"
                }
                return sorted to type
            }
        }

        return (1..defaultMaxWeek).toList() to "ALL"
    }

    internal fun parsePeriodsFromText(text: String): Pair<Int, Int>? {
        val m = Regex("""[\[（(]?第?0?(\d{1,2})\s*[-,~至]\s*0?(\d{1,2})\s*节[]）)]?""").find(text)
        if (m != null) {
            val s = m.groupValues.getOrNull(1)?.toIntOrNull() ?: return null
            val e = m.groupValues.getOrNull(2)?.toIntOrNull() ?: return null
            if (s in 1..16 && e in s..16) return s to e
        }
        val single = Regex("""[\[（(]?第?0?(\d{1,2})\s*节[]）)]?""").find(text)
        if (single != null) {
            val p = single.groupValues.getOrNull(1)?.toIntOrNull()
            if (p != null && p in 1..16) return p to p
        }
        return null
    }

    internal fun parseDayOfWeek(text: String): Int? = when {
        text.contains("星期一") || text.contains("周一") -> 1
        text.contains("星期二") || text.contains("周二") -> 2
        text.contains("星期三") || text.contains("周三") -> 3
        text.contains("星期四") || text.contains("周四") -> 4
        text.contains("星期五") || text.contains("周五") -> 5
        text.contains("星期六") || text.contains("周六") -> 6
        text.contains("星期日") || text.contains("星期天") || text.contains("周日") -> 7
        else -> null
    }

    internal fun parseStructuredCourse(
        item: JSONObject,
        dayOfWeek: Int,
        fallbackStartPeriod: Int,
        fallbackEndPeriod: Int
    ): ParsedCourseDraft? {
        val name = item.optString("courseName", "").trim().ifBlank { return null }
        val fields = item.optJSONObject("fields") ?: JSONObject()
        val schedule = fields.optString("scheduleText", "")
        val periods = parsePeriodsFromText(schedule)
        val (weeks, weekType) = if (schedule.isNotBlank()) parseWeeksFromText(schedule) else Pair((1..16).toList(), "ALL")
        return ParsedCourseDraft(
            tempId = 0,
            name = stripExplicitAdjustmentTag(name).take(30),
            teacher = fields.optString("teacher", "").trim().take(24),
            location = fields.optString("location", "").trim().take(40),
            dayOfWeek = dayOfWeek,
            startPeriod = periods?.first ?: fallbackStartPeriod,
            endPeriod = periods?.second ?: fallbackEndPeriod.coerceAtLeast(fallbackStartPeriod),
            weeks = weeks,
            weekType = weekType
        )
    }

    internal fun extractCourseFields(
        rawBlock: String,
        dayOfWeek: Int,
        fallbackStartPeriod: Int,
        fallbackEndPeriod: Int
    ): ParsedCourseDraft? {
        val normalized = rawBlock.replace("\r\n", "\n").replace("\r", "\n").trim()
        if (normalized.length < 2) return null

        val (weeks, weekType) = parseWeeksFromText(normalized)
        val parsedPeriods = parsePeriodsFromText(normalized)
        val startP = parsedPeriods?.first ?: fallbackStartPeriod
        val endP = parsedPeriods?.second ?: fallbackEndPeriod.coerceAtLeast(startP)

        var explicitTeacher = ""
        var explicitLocation = ""
        var working = normalized

        val teacherLabelRegex = Regex("""(?:任课)?(?:教师|老师)\s*[:：]\s*([^\n]+)""")
        teacherLabelRegex.find(working)?.let { m ->
            explicitTeacher = m.groupValues.getOrNull(1)?.trim().orEmpty()
            working = working.replace(m.value, "\n")
        }

        val locationLabelRegex = Regex("""(?:上课)?(?:地点|教室|场地)\s*[:：]\s*([^\n]+)""")
        locationLabelRegex.find(working)?.let { m ->
            explicitLocation = m.groupValues.getOrNull(1)?.trim().orEmpty()
            working = working.replace(m.value, "\n")
        }

        working = working
            .replace(Regex("""[\[【(（]\s*(?:已?调课?|调停)\s*[]】)）]"""), "\n")
            .replace(Regex("""[\[（(]?[\d,\-~\s至]+(?:[(（]?[单双]?周[)）]?|周[(（]?[单双][)）]?)[]）)]?"""), "\n")
            .replace(Regex("""[\[（(]?第?0?\d{1,2}\s*[-,~至]\s*0?\d{1,2}\s*节[]）)]?"""), "\n")
            .replace(Regex("""[\[（(]?第?0?\d{1,2}\s*节[]）)]?"""), "\n")
            .replace(Regex("""星期[一二三四五六日天]|周[一二三四五六日天]"""), "\n")
            .replace(Regex("""[\[（(]?[单双]周[]）)]?"""), "\n")
            .replace(Regex("""\d+(?:\.\d+)?\s*学分"""), "\n")
            .replace(Regex("""(?:讲课|实验|实践|总)?学时\s*[:：]?\s*\d+(?:\.\d+)?"""), "\n")
            .replace(Regex("""(?:课程)?(?:代码|编号|班号|教学班)\s*[:：]?\s*[A-Za-z0-9\-_]+"""), "\n")
            .replace(Regex("""[\[（(]\s*[]）)]"""), " ")

        val stopTokens = setOf(
            "空", "无", "调", "调课", "已调", "调停", "停", "停课", "补", "补课",
            "考试", "考查", "未安排", "已安排", "必修", "选修", "限选", "任选", "通识"
        )

        val cleanedLines = mutableListOf<String>()
        working.lines().forEach { rawLine ->
            val trimmed = rawLine.trim()
                .trimStart('[', '(', '（', '【', '★', '☆', '●', '◆', '-', '·')
                .trimEnd(']', ')', '）', '】', '-', '·')
                .trim()
            if (trimmed.isBlank() || trimmed in stopTokens || isMetadataNoiseLine(trimmed)) return@forEach

            splitGluedLocationAndTail(trimmed).forEach { part ->
                val p = part.trim()
                if (p.isNotBlank() && p !in stopTokens && !isMetadataNoiseLine(p)) {
                    cleanedLines.add(p)
                }
            }
        }

        if (cleanedLines.isEmpty()) return null

        var courseName = ""
        var location = explicitLocation
        var teacher = explicitTeacher

        val remaining = mutableListOf<String>()
        cleanedLines.forEachIndexed { idx, line ->
            val clean = line
                .removePrefix("@")
                .removePrefix("地点:").removePrefix("地点：")
                .removePrefix("教室:").removePrefix("教室：")
                .removePrefix("教师:").removePrefix("教师：")
                .trim()
            if (clean.isBlank() || clean in stopTokens || isMetadataNoiseLine(clean)) return@forEachIndexed

            if (courseName.isNotBlank() && Regex("""^.+-\d{3,6}$""").matches(clean)) return@forEachIndexed

            val looksLikeLocation = isLocationToken(clean)
            val looksLikeTeacher = isTeacherLine(clean)

            when {
                idx == 0 && !looksLikeLocation -> courseName = clean
                looksLikeLocation -> if (location.isBlank()) location = clean
                looksLikeTeacher && (courseName.isNotBlank() || idx > 0) -> {
                    if (teacher.isBlank()) {
                        teacher = normalizeTeacherNames(clean)
                    }
                }
                else -> remaining.add(clean)
            }
        }

        if (courseName.isBlank()) {
            courseName = remaining.firstOrNull() ?: cleanedLines.first()
        }

        courseName = stripExplicitAdjustmentTag(courseName)

        if (location.isNotBlank()) {
            val (cleanedLoc, extractedTeacher) = cleanGluedLocation(location, courseName)
            location = cleanedLoc
            if (teacher.isBlank() && extractedTeacher.isNotBlank()) {
                teacher = extractedTeacher
            }
        }

        if (teacher.isBlank()) {
            val candidate = remaining.firstOrNull { it != courseName && isTeacherLine(it) }
            if (candidate != null) teacher = normalizeTeacherNames(candidate)
        }

        val finalName = courseName.take(30).trim()
        if (finalName.isBlank() || isMetadataNoiseLine(finalName)) return null

        return ParsedCourseDraft(
            tempId = 0,
            name = finalName,
            teacher = teacher.take(24),
            location = location.take(40),
            dayOfWeek = dayOfWeek,
            startPeriod = startP,
            endPeriod = endP,
            weeks = weeks,
            weekType = weekType
        )
    }

    private fun isMetadataNoiseLine(line: String): Boolean {
        if (Regex("""^\d+(?:\.\d+)?$""").matches(line)) return true
        if (Regex("""^[单双周节]+$""").matches(line)) return true
        if (line.contains("学时") || line.contains("学分")) return true
        if (line.contains("班") && (line.contains(";") || line.contains("；") || Regex("""\d.*班""").containsMatchIn(line))) {
            return true
        }
        if (Regex("""^.+-\d{3,6}$""").matches(line)) return true
        return false
    }

    private fun splitGluedLocationAndTail(token: String): List<String> {
        val suffixRegex = Regex(
            """^(.+?(?:实验室|实训室|实验中心|教室|报告厅|体育馆|机房|礼堂|操场|球场|阶梯)\s*\d*[A-Za-z]?)([\u4e00-\u9fa5]{2,}.*)$"""
        )
        suffixRegex.find(token)?.let { m ->
            val locPart = m.groupValues.getOrNull(1)?.trim().orEmpty()
            val tailPart = m.groupValues.getOrNull(2)?.trim().orEmpty()
            if (locPart.isNotBlank() && tailPart.isNotBlank()) return listOf(locPart, tailPart)
        }

        val roomGlueRegex = Regex("""^(.+?[A-Za-z]-?\d{2,4})\s*([\u4e00-\u9fa5]{2,4}(?:[,，、][\u4e00-\u9fa5]{2,4})*)$""")
        roomGlueRegex.find(token)?.let { m ->
            val locPart = m.groupValues.getOrNull(1)?.trim().orEmpty()
            val tailPart = m.groupValues.getOrNull(2)?.trim().orEmpty()
            if (locPart.isNotBlank() && isTeacherLine(tailPart)) return listOf(locPart, tailPart)
        }

        return listOf(token)
    }

    private fun cleanGluedLocation(rawLocation: String, courseName: String): Pair<String, String> {
        var loc = rawLocation
        var foundTeacher = ""

        val parts = splitGluedLocationAndTail(loc)
        if (parts.size == 2) {
            loc = parts[0]
            var tail = parts[1]
            if (courseName.length >= 2) {
                val idx = tail.indexOf(courseName.take(3))
                if (idx > 0) tail = tail.substring(0, idx).trim()
            }
            if (isTeacherLine(tail)) {
                foundTeacher = normalizeTeacherNames(tail)
            }
        } else if (courseName.length >= 3) {
            val idx = loc.indexOf(courseName.take(3))
            if (idx > 2) loc = loc.substring(0, idx).trim()
        }

        return loc to foundTeacher
    }

    private fun isLocationToken(token: String): Boolean {
        val locationKeywords = listOf(
            "教", "楼", "室", "馆", "园", "院", "谷", "栋", "座", "操场", "田径", "球场",
            "机房", "中心", "校区", "东区", "西区", "南区", "北区", "阶梯", "报告厅",
            "礼堂", "实验室", "实训", "场地", "教室"
        )
        if (locationKeywords.any { token.contains(it) }) return true
        if (Regex("""[A-Za-z]\s*[-_#]?\s*\d{2,4}""").containsMatchIn(token)) return true
        if (Regex("""^\d{1,2}[-_]\d{2,4}$""").matches(token)) return true
        if (Regex("""^\d{3,4}[A-Za-z]?$""").matches(token)) return true
        return false
    }

    private fun isTeacherLine(line: String): Boolean {
        val parts = line.split(Regex("""[,，、/;；\s]+""")).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty() || parts.size > 6) return false
        return parts.all { isSingleTeacherToken(it) }
    }

    private fun normalizeTeacherNames(line: String): String {
        return line.split(Regex("""[,，、/;；\s]+"""))
            .map {
                it.trim()
                    .removeSuffix("教授")
                    .removeSuffix("副教授")
                    .removeSuffix("讲师")
                    .removeSuffix("老师")
                    .ifBlank { it.trim() }
            }
            .filter { it.isNotEmpty() }
            .joinToString(",")
    }

    private fun isSingleTeacherToken(token: String): Boolean {
        if (token.endsWith("老师") || token.endsWith("教授") || token.endsWith("讲师") || token.endsWith("博士")) {
            return token.length in 2..8
        }
        return isChineseNameCandidate(token)
    }

    private fun isChineseNameCandidate(token: String): Boolean {
        if (!Regex("""^[\u4e00-\u9fa5]{2,4}$""").matches(token)) return false
        val courseStopWords = listOf(
            "必修", "选修", "限选", "任选", "通识", "实验", "实践", "体育", "英语", "数学",
            "物理", "化学", "政治", "历史", "地理", "生物", "算法", "原理", "设计", "基础",
            "导论", "概论", "编程", "系统", "网络", "课程", "考试", "考查", "学分", "理论",
            "安排", "未安", "讲课"
        )
        return courseStopWords.none { token.contains(it) }
    }
}

private class GridTableParserAdapter : ScheduleParserAdapter {
    override val adapterName: String = "通用网格课表适配器"

    override fun parse(domPayload: JSONObject): List<ParsedCourseDraft> {
        val tables = domPayload.optJSONArray("tables") ?: return emptyList()
        val bestCourses = mutableListOf<ParsedCourseDraft>()
        for (t in 0 until tables.length()) {
            val table = tables.optJSONArray(t) ?: continue
            val parsed = parseSingleGridTable(table)
            if (parsed.size > bestCourses.size) {
                bestCourses.clear()
                bestCourses.addAll(parsed)
            }
        }
        return bestCourses
    }

    private fun parseSingleGridTable(table: JSONArray): List<ParsedCourseDraft> {
        var headerRowIndex = -1
        val colToDay = mutableMapOf<Int, Int>()

        for (r in 0 until minOf(3, table.length())) {
            val row = table.optJSONArray(r) ?: continue
            val tempMap = mutableMapOf<Int, Int>()
            var colCursor = 0
            for (c in 0 until row.length()) {
                val cell = row.optJSONObject(c) ?: continue
                val colSpan = cell.optInt("colSpan", 1).coerceAtLeast(1)
                val day = EduSystemParser.parseDayOfWeek(cell.optString("text", ""))
                if (day != null) tempMap[colCursor] = day
                colCursor += colSpan
            }
            if (tempMap.size >= 5) {
                headerRowIndex = r
                colToDay.putAll(tempMap)
                break
            }
        }
        if (headerRowIndex == -1) return emptyList()

        val results = mutableListOf<ParsedCourseDraft>()
        val occupied = mutableSetOf<Pair<Int, Int>>()
        var periodCounter = 1

        for (r in (headerRowIndex + 1) until table.length()) {
            val row = table.optJSONArray(r) ?: continue
            var colCursor = 0
            var rowPeriodStart = periodCounter
            var rowHasCourseCol = false

            for (c in 0 until row.length()) {
                while (occupied.contains(r to colCursor)) colCursor++
                val cell = row.optJSONObject(c) ?: continue
                val text = cell.optString("text", "").trim()
                val rowSpan = cell.optInt("rowSpan", 1).coerceAtLeast(1)
                val colSpan = cell.optInt("colSpan", 1).coerceAtLeast(1)

                for (rr in r until (r + rowSpan)) {
                    for (cc in colCursor until (colCursor + colSpan)) {
                        occupied.add(rr to cc)
                    }
                }

                val day = colToDay[colCursor]
                if (day == null) {
                    val pNum = Regex("""(\d{1,2})""").find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()
                    if (pNum != null && pNum in 1..14 && text.length <= 12) rowPeriodStart = pNum
                } else {
                    rowHasCourseCol = true
                    val structuredCourses = cell.optJSONArray("courses")
                    if (structuredCourses != null && structuredCourses.length() > 0) {
                        for (i in 0 until structuredCourses.length()) {
                            val structured = structuredCourses.optJSONObject(i) ?: continue
                            EduSystemParser.parseStructuredCourse(
                                structured, day, rowPeriodStart,
                                (rowPeriodStart + rowSpan - 1).coerceAtMost(14)
                            )?.let { results.add(it) }
                        }
                    } else if (text.length >= 2) {
                        val blocks = EduSystemParser.splitCellIntoCourseBlocks(text)
                        blocks.forEach { block ->
                            EduSystemParser.extractCourseFields(
                                rawBlock = block,
                                dayOfWeek = day,
                                fallbackStartPeriod = rowPeriodStart,
                                fallbackEndPeriod = (rowPeriodStart + rowSpan - 1).coerceAtMost(14)
                            )?.let { results.add(it) }
                        }
                    }
                }
                colCursor += colSpan
            }
            if (rowHasCourseCol) periodCounter++
        }

        return results.distinctBy { "${it.name}_${it.dayOfWeek}_${it.startPeriod}_${it.endPeriod}_${it.weeks}" }
    }
}

private class ListTableParserAdapter : ScheduleParserAdapter {
    override val adapterName: String = "列表式课表适配器"

    override fun parse(domPayload: JSONObject): List<ParsedCourseDraft> {
        val tables = domPayload.optJSONArray("tables") ?: return emptyList()
        val results = mutableListOf<ParsedCourseDraft>()

        for (t in 0 until tables.length()) {
            val table = tables.optJSONArray(t) ?: continue
            val header = table.optJSONArray(0) ?: continue
            var nameCol = -1
            var teacherCol = -1
            var timeCol = -1
            var locationCol = -1

            for (c in 0 until header.length()) {
                val h = header.optJSONObject(c)?.optString("text", "") ?: ""
                when {
                    h.contains("课程名") || h == "课程" -> nameCol = c
                    h.contains("教师") || h.contains("任课") -> teacherCol = c
                    h.contains("时间") || h.contains("周次") -> timeCol = c
                    h.contains("地点") || h.contains("教室") -> locationCol = c
                }
            }

            if (nameCol != -1 && timeCol != -1) {
                for (r in 1 until table.length()) {
                    val row = table.optJSONArray(r) ?: continue
                    val rawName = row.optJSONObject(nameCol)?.optString("text", "")?.trim().orEmpty()
                    val timeText = row.optJSONObject(timeCol)?.optString("text", "")?.trim().orEmpty()
                    if (rawName.isBlank() || timeText.isBlank()) continue

                    val day = EduSystemParser.parseDayOfWeek(timeText) ?: continue
                    val periods = EduSystemParser.parsePeriodsFromText(timeText) ?: (1 to 2)
                    val (weeks, weekType) = EduSystemParser.parseWeeksFromText(timeText)
                    val teacher = if (teacherCol != -1) row.optJSONObject(teacherCol)?.optString("text", "")?.trim().orEmpty() else ""
                    val location = if (locationCol != -1) row.optJSONObject(locationCol)?.optString("text", "")?.trim().orEmpty() else ""

                    val cleaned = EduSystemParser.extractCourseFields(
                        rawBlock = rawName,
                        dayOfWeek = day,
                        fallbackStartPeriod = periods.first,
                        fallbackEndPeriod = periods.second
                    )

                    results.add(
                        ParsedCourseDraft(
                            tempId = 0,
                            name = (cleaned?.name ?: rawName).take(30),
                            teacher = teacher.ifBlank { cleaned?.teacher.orEmpty() }.take(24),
                            location = location.ifBlank { cleaned?.location.orEmpty() }.take(40),
                            dayOfWeek = day,
                            startPeriod = periods.first,
                            endPeriod = periods.second,
                            weeks = weeks,
                            weekType = weekType
                        )
                    )
                }
            }
        }
        return results
    }
}


