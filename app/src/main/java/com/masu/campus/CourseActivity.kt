package com.masu.campus

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.masu.campus.ui.components.EamsImportOverlay
import com.masu.campus.ui.components.LiquidSegmentedTabBar
import com.masu.campus.ui.components.MasuCard
import com.masu.campus.ui.components.MasuTopBar
import com.masu.campus.ui.components.centerFocusScale
import com.masu.campus.ui.components.longHoldDraggable
import com.masu.campus.ui.components.magneticPress
import com.masu.campus.ui.theme.AppPalette
import com.masu.campus.ui.theme.AppTheme
import com.masu.campus.ui.theme.AppUiStyle
import com.masu.campus.ui.theme.ThemePrefs
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.Charset
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

// ======================= 数据模型与持久化常量 =======================

private const val COURSE_PREF_NAME = "masu_course_prefs"
private const val KEY_TODOS = "todo_list_json"
private const val KEY_SCHEDULES = "schedule_list_json"
private const val KEY_INITIALIZED = "is_data_initialized"
private const val KEY_CURRENT_WEEK = "current_semester_week"
private const val KEY_SHOW_WEEKEND = "timetable_show_weekend"
private const val KEY_SHOW_NON_CURRENT_WEEK = "timetable_show_non_current_week"
private const val KEY_TOTAL_WEEKS = "timetable_total_weeks"
private const val KEY_SLOT_TIMES_JSON = "timetable_slot_times_json"

data class ScheduleItem(
    val id: String = UUID.randomUUID().toString(),
    val time: String,
    val title: String,
    val location: String,
    val type: String,
    val remark: String = "",
    val dayOfWeek: Int = 0, // 0=每日通用, 1=周一 .. 7=周日
    val sectionSlot: Int = -1, // 0..4 对应 1-2/3-4/5-6/7-8/9-10 节；-1 时按时间推断
    val startWeek: Int = 1,
    val endWeek: Int = 20,
    val weekType: Int = 0, // 0=全周, 1=单周, 2=双周
    val teacher: String = ""
)

data class TodoItem(
    val id: String = UUID.randomUUID().toString(),
    val content: String,
    val isCompleted: Boolean = false,
    val remark: String = ""
)

private data class TimetableSlotMeta(
    val slotIndex: Int,
    val sectionLabel: String,
    val defaultTime: String,
    val startTimeHint: String,
    val endTimeHint: String,
    val startHour: Int,
    val endHour: Int
)

// 马鞍山学院标准作息时间（第1-2 / 3-4 / 5-6 / 7-8 / 9-11节）
private val TIMETABLE_SLOTS = listOf(
    TimetableSlotMeta(0, "1-2", "08:20 - 09:55", "08:20", "09:55", 8, 10),
    TimetableSlotMeta(1, "3-4", "10:15 - 11:50", "10:15", "11:50", 10, 12),
    TimetableSlotMeta(2, "5-6", "13:50 - 15:25", "13:50", "15:25", 13, 16),
    TimetableSlotMeta(3, "7-8", "15:45 - 17:20", "15:45", "17:20", 15, 18),
    TimetableSlotMeta(4, "9-11", "18:20 - 20:45", "18:20", "20:45", 18, 21)
)

private data class CourseBlockStyle(
    val accent: Color,
    val lightBg: Color,
    val lightText: Color,
    val darkBg: Color,
    val darkText: Color
)

// Apple Calendar / 系统课表柔和色板（左侧饱和色条 + 柔和浅底 + 高对比度文字）
private val COURSE_BLOCK_STYLES = listOf(
    CourseBlockStyle(Color(0xFF3B82F6), Color(0xFFEFF6FF), Color(0xFF1E40AF), Color(0xFF1B2E4B), Color(0xFF93C5FD)),
    CourseBlockStyle(Color(0xFF10B981), Color(0xFFECFDF5), Color(0xFF065F46), Color(0xFF153428), Color(0xFF6EE7B7)),
    CourseBlockStyle(Color(0xFFF59E0B), Color(0xFFFFFBEB), Color(0xFF92400E), Color(0xFF382A14), Color(0xFFFCD34D)),
    CourseBlockStyle(Color(0xFF8B5CF6), Color(0xFFF5F3FF), Color(0xFF5B21B6), Color(0xFF2A1F44), Color(0xFFC4B5FD)),
    CourseBlockStyle(Color(0xFFF43F5E), Color(0xFFFFF1F2), Color(0xFF9F1239), Color(0xFF3B1D26), Color(0xFFFDA4AF)),
    CourseBlockStyle(Color(0xFF06B6D4), Color(0xFFECFEFF), Color(0xFF155E75), Color(0xFF15313A), Color(0xFF67E8F9))
)

private fun courseStyleFor(title: String): CourseBlockStyle {
    val idx = abs(title.hashCode()) % COURSE_BLOCK_STYLES.size
    return COURSE_BLOCK_STYLES[idx]
}

fun getTodayWeekdayNumber(): Int {
    return when (Calendar.getInstance().get(Calendar.DAY_OF_WEEK)) {
        Calendar.MONDAY -> 1
        Calendar.TUESDAY -> 2
        Calendar.WEDNESDAY -> 3
        Calendar.THURSDAY -> 4
        Calendar.FRIDAY -> 5
        Calendar.SATURDAY -> 6
        Calendar.SUNDAY -> 7
        else -> 1
    }
}

fun weekdayLabel(day: Int): String = when (day) {
    1 -> "周一"
    2 -> "周二"
    3 -> "周三"
    4 -> "周四"
    5 -> "周五"
    6 -> "周六"
    7 -> "周日"
    else -> "每日"
}

private fun weekTypeLabel(weekType: Int): String = when (weekType) {
    1 -> "单周"
    2 -> "双周"
    else -> "全周"
}

private fun isCourseActiveInWeek(item: ScheduleItem, week: Int): Boolean {
    if (week < item.startWeek || week > item.endWeek) return false
    return when (item.weekType) {
        1 -> week % 2 == 1
        2 -> week % 2 == 0
        else -> true
    }
}

private fun getDateLabelForWeekDay(weekOffset: Int, dayOfWeek: Int): Pair<String, Boolean> {
    val todayCal = Calendar.getInstance()
    val todayDay = getTodayWeekdayNumber()
    val targetCal = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, weekOffset * 7 + (dayOfWeek - todayDay))
    }
    val dayOfMonth = targetCal.get(Calendar.DAY_OF_MONTH)
    val month = targetCal.get(Calendar.MONTH) + 1
    val isToday = (
        targetCal.get(Calendar.YEAR) == todayCal.get(Calendar.YEAR) &&
            targetCal.get(Calendar.DAY_OF_YEAR) == todayCal.get(Calendar.DAY_OF_YEAR)
        )
    val label = if (dayOfMonth == 1) "${month}月" else "$dayOfMonth"
    return label to isToday
}

private fun getCurrentActiveSlotIndex(): Int {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return TIMETABLE_SLOTS.firstOrNull { hour in it.startHour until it.endHour }?.slotIndex ?: -1
}

private fun resolveSectionSlot(item: ScheduleItem): Int {
    if (item.sectionSlot in 0..4) return item.sectionSlot
    val trimmed = item.time.trim()
    val hour = trimmed.substringBefore(":").toIntOrNull()
    return when {
        hour == null -> 0
        hour < 10 -> 0
        hour < 12 -> 1
        hour < 16 -> 2
        hour < 18 -> 3
        else -> 4
    }
}

private fun parseWeekdayToken(token: String): Int {
    val t = token.trim()
    return when {
        t == "1" || t.contains("一") || t.equals("Mon", true) -> 1
        t == "2" || t.contains("二") || t.equals("Tue", true) -> 2
        t == "3" || t.contains("三") || t.equals("Wed", true) -> 3
        t == "4" || t.contains("四") || t.equals("Thu", true) -> 4
        t == "5" || t.contains("五") || t.equals("Fri", true) -> 5
        t == "6" || t.contains("六") || t.equals("Sat", true) -> 6
        t == "7" || t.contains("日") || t.contains("天") || t.equals("Sun", true) -> 7
        else -> 0
    }
}

private fun parseSectionToken(token: String): Int {
    val t = token.trim()
    return when {
        t.contains("9-10") || t.contains("9~10") -> 4
        t.contains("7-8") || t.contains("7~8") -> 3
        t.contains("5-6") || t.contains("5~6") -> 2
        t.contains("3-4") || t.contains("3~4") -> 1
        t.contains("1-2") || t.contains("1~2") -> 0
        else -> {
            val num = Regex("\\d+").find(t)?.value?.toIntOrNull()
            when {
                num == null || num <= 2 -> 0
                num <= 4 -> 1
                num <= 6 -> 2
                num <= 8 -> 3
                else -> 4
            }
        }
    }
}

private fun parseScheduleImportText(rawText: String): List<ScheduleItem> {
    val trimmed = rawText.trim().removePrefix("\uFEFF")
    if (trimmed.isBlank()) return emptyList()

    if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
        try {
            val array = if (trimmed.startsWith("[")) {
                JSONArray(trimmed)
            } else {
                val root = JSONObject(trimmed)
                root.optJSONArray("schedules") ?: root.optJSONArray("courses") ?: JSONArray()
            }
            val result = mutableListOf<ScheduleItem>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val title = obj.optString("title", obj.optString("name", "")).trim()
                if (title.isBlank()) continue
                val slot = obj.optInt("sectionSlot", -1).let {
                    if (it in 0..4) it else parseSectionToken(obj.optString("section", ""))
                }
                val defaultTime = TIMETABLE_SLOTS.getOrElse(slot) { TIMETABLE_SLOTS[0] }.defaultTime
                val day = obj.optInt("dayOfWeek", -1).let {
                    if (it in 0..7) it else parseWeekdayToken(obj.optString("day", ""))
                }
                result.add(
                    ScheduleItem(
                        title = title,
                        location = obj.optString("location", "校内").ifBlank { "校内" },
                        time = obj.optString("time", defaultTime).ifBlank { defaultTime },
                        type = obj.optString("type", "课程").ifBlank { "课程" },
                        remark = obj.optString("remark", ""),
                        dayOfWeek = day,
                        sectionSlot = slot,
                        startWeek = obj.optInt("startWeek", 1).coerceIn(1, 20),
                        endWeek = obj.optInt("endWeek", 20).coerceIn(1, 20),
                        weekType = obj.optInt("weekType", 0).coerceIn(0, 2),
                        teacher = obj.optString("teacher", "")
                    )
                )
            }
            if (result.isNotEmpty()) return result
        } catch (_: Exception) {
        }
    }

    val result = mutableListOf<ScheduleItem>()
    trimmed.lines().forEachIndexed { idx, line ->
        val cleanLine = line.trim()
        if (cleanLine.isBlank()) return@forEachIndexed
        val delimiter = if (cleanLine.contains('\t')) '\t' else if (cleanLine.contains('，')) '，' else ','
        val cols = cleanLine.split(delimiter).map { it.trim().trim('"') }
        if (idx == 0 && (cols.any { it.contains("星期") || it.contains("课程") || it.contains("名称") })) {
            return@forEachIndexed
        }
        if (cols.size >= 3) {
            val day = parseWeekdayToken(cols[0])
            val slot = parseSectionToken(cols[1])
            val title = cols[2]
            if (title.isBlank()) return@forEachIndexed
            val location = cols.getOrNull(3).orEmpty().ifBlank { "校内" }
            val defaultTime = TIMETABLE_SLOTS.getOrElse(slot) { TIMETABLE_SLOTS[0] }.defaultTime
            val time = cols.getOrNull(4).orEmpty().ifBlank { defaultTime }
            val remark = cols.getOrNull(5).orEmpty()
            val teacher = cols.getOrNull(6).orEmpty()
            result.add(
                ScheduleItem(
                    title = title,
                    location = location,
                    time = time,
                    type = "课程",
                    remark = remark,
                    dayOfWeek = if (day in 1..7) day else 1,
                    sectionSlot = slot,
                    teacher = teacher
                )
            )
        }
    }
    return result
}

private fun exportSchedulesToCsv(items: List<ScheduleItem>): String {
    val sb = StringBuilder()
    sb.append("星期,节次,课程名称,教室,时间段,备注,教师\n")
    items.forEach { item ->
        val slot = resolveSectionSlot(item)
        val slotLabel = TIMETABLE_SLOTS.getOrElse(slot) { TIMETABLE_SLOTS[0] }.sectionLabel
        sb.append(weekdayLabel(item.dayOfWeek)).append(',')
            .append(slotLabel).append(',')
            .append(item.title.replace(",", " ")).append(',')
            .append(item.location.replace(",", " ")).append(',')
            .append(item.time.replace(",", " ")).append(',')
            .append(item.remark.replace(",", " ")).append(',')
            .append(item.teacher.replace(",", " "))
            .append('\n')
    }
    return sb.toString()
}

private fun decodeTextSafely(bytes: ByteArray): String {
    val utf8 = String(bytes, Charsets.UTF_8)
    return if (utf8.contains('\uFFFD')) {
        try {
            String(bytes, Charset.forName("GBK"))
        } catch (_: Exception) {
            utf8
        }
    } else {
        utf8
    }
}

/**
 * 保留独立 Activity 入口，与底部「课表日程」Tab 共用同一套 Compose 页面与本地数据源。
 */
class CourseActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val isDarkTheme = ThemePrefs.resolveForActivity(this, isSystemInDarkTheme())
            val uiStyle = remember { ThemePrefs.loadUiStyle(this) }
            AppTheme(darkTheme = isDarkTheme) {
                ScheduleScreen(
                    isDarkTheme = isDarkTheme,
                    uiStyle = uiStyle,
                    showBackButton = true,
                    onBackClick = { finish() }
                )
            }
        }
    }
}

@Composable
fun ScheduleScreen(
    isDarkTheme: Boolean,
    uiStyle: AppUiStyle = AppUiStyle.MINIMAL,
    showBackButton: Boolean = false,
    onBackClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val palette = AppPalette.of(isDarkTheme)
    val sharedPrefs = remember { context.getSharedPreferences(COURSE_PREF_NAME, Context.MODE_PRIVATE) }

    val todayWeekday = remember { getTodayWeekdayNumber() }
    val activeSlotIndex = remember { getCurrentActiveSlotIndex() }
    val currentMonthStr = remember {
        SimpleDateFormat("yyyy年MM月", Locale.CHINA).format(Date())
    }
    val currentDateStr = remember {
        SimpleDateFormat("MM月dd日 EEEE", Locale.CHINA).format(Date())
    }

    val isInitialized = remember { sharedPrefs.getBoolean(KEY_INITIALIZED, false) }
    var totalSemesterWeeks by remember {
        mutableIntStateOf(sharedPrefs.getInt(KEY_TOTAL_WEEKS, 18).coerceIn(12, 25))
    }
    var currentSemesterWeek by remember {
        mutableIntStateOf(sharedPrefs.getInt(KEY_CURRENT_WEEK, 1).coerceIn(1, totalSemesterWeeks))
    }
    var viewingWeek by remember { mutableIntStateOf(currentSemesterWeek) }
    var showNonCurrentWeek by remember {
        mutableStateOf(sharedPrefs.getBoolean(KEY_SHOW_NON_CURRENT_WEEK, false))
    }
    val customSlotTimes = remember {
        val list = mutableStateListOf<Pair<String, String>>()
        val saved = sharedPrefs.getString(KEY_SLOT_TIMES_JSON, null)
        if (!saved.isNullOrBlank()) {
            try {
                val arr = JSONArray(saved)
                for (i in 0 until TIMETABLE_SLOTS.size) {
                    val obj = arr.optJSONObject(i)
                    val s = obj?.optString("start", "")?.ifBlank { null } ?: TIMETABLE_SLOTS[i].startTimeHint
                    val e = obj?.optString("end", "")?.ifBlank { null } ?: TIMETABLE_SLOTS[i].endTimeHint
                    list.add(s to e)
                }
            } catch (_: Exception) {
                list.clear()
            }
        }
        if (list.size != TIMETABLE_SLOTS.size) {
            list.clear()
            TIMETABLE_SLOTS.forEach { list.add(it.startTimeHint to it.endTimeHint) }
        }
        list
    }
    fun saveSlotTimes() {
        val arr = JSONArray()
        customSlotTimes.forEach { (s, e) ->
            arr.put(JSONObject().put("start", s).put("end", e))
        }
        sharedPrefs.edit().putString(KEY_SLOT_TIMES_JSON, arr.toString()).apply()
    }

    // 1. 初始化并持久化课表与日程数据
    val allSchedules = remember {
        val savedJson = sharedPrefs.getString(KEY_SCHEDULES, null)
        val list = mutableStateListOf<ScheduleItem>()
        if (savedJson != null) {
            try {
                val jsonArray = JSONArray(savedJson)
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    list.add(
                        ScheduleItem(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            time = obj.optString("time", ""),
                            title = obj.optString("title", ""),
                            location = obj.optString("location", "校内"),
                            type = obj.optString("type", "课程"),
                            remark = obj.optString("remark", ""),
                            dayOfWeek = obj.optInt("dayOfWeek", 0),
                            sectionSlot = obj.optInt("sectionSlot", -1),
                            startWeek = obj.optInt("startWeek", 1).coerceIn(1, 20),
                            endWeek = obj.optInt("endWeek", 20).coerceIn(1, 20),
                            weekType = obj.optInt("weekType", 0).coerceIn(0, 2),
                            teacher = obj.optString("teacher", "")
                        )
                    )
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            list
        } else if (!isInitialized) {
            mutableStateListOf(
                ScheduleItem(time = "08:30 - 10:10", title = "高等数学基础", location = "教一-302", type = "课程", remark = "带上课本和习题册", dayOfWeek = 1, sectionSlot = 0, startWeek = 1, endWeek = 16),
                ScheduleItem(time = "10:20 - 12:00", title = "Java程序设计", location = "实验楼B座", type = "课程", remark = "提前预习面向对象", dayOfWeek = 1, sectionSlot = 1, startWeek = 1, endWeek = 16),
                ScheduleItem(time = "14:00 - 15:40", title = "大学英语", location = "教二-104", type = "课程", remark = "完成听力作业", dayOfWeek = 2, sectionSlot = 2, startWeek = 1, endWeek = 16),
                ScheduleItem(time = "08:30 - 10:10", title = "数据结构", location = "教三-205", type = "课程", remark = "", dayOfWeek = 3, sectionSlot = 0, startWeek = 1, endWeek = 16),
                ScheduleItem(time = "16:00 - 17:40", title = "大学体育", location = "田径场", type = "课程", remark = "穿运动鞋", dayOfWeek = 4, sectionSlot = 3, startWeek = 1, endWeek = 16),
                ScheduleItem(time = "10:20 - 12:00", title = "马克思主义基本原理", location = "教一-101", type = "课程", remark = "", dayOfWeek = 5, sectionSlot = 1, startWeek = 1, endWeek = 16),
                ScheduleItem(time = "19:00 - 21:00", title = "晚自习 / 复习计划", location = "图书馆三楼", type = "自习", remark = "整理高数错题本", dayOfWeek = 0, sectionSlot = 4)
            )
        } else {
            mutableStateListOf()
        }
    }

    // 2. 初始化并持久化待办数据
    val todoList = remember {
        val savedJson = sharedPrefs.getString(KEY_TODOS, null)
        val list = mutableStateListOf<TodoItem>()
        if (savedJson != null) {
            try {
                val jsonArray = JSONArray(savedJson)
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    list.add(
                        TodoItem(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            content = obj.optString("content", ""),
                            isCompleted = obj.optBoolean("isCompleted", false),
                            remark = obj.optString("remark", "")
                        )
                    )
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            list
        } else if (!isInitialized) {
            mutableStateListOf(
                TodoItem(content = "去菜鸟驿站拿快递", remark = "取件码在微信里"),
                TodoItem(content = "完成 Java 实验报告第三题", remark = "注意数组边界检查"),
                TodoItem(content = "晚上去操场夜跑 3 公里", remark = "记得带耳机")
            )
        } else {
            mutableStateListOf()
        }
    }

    fun saveChanges() {
        val editor = sharedPrefs.edit()
        val todoArray = JSONArray()
        todoList.forEach {
            val obj = JSONObject()
            obj.put("id", it.id)
            obj.put("content", it.content)
            obj.put("isCompleted", it.isCompleted)
            obj.put("remark", it.remark)
            todoArray.put(obj)
        }
        editor.putString(KEY_TODOS, todoArray.toString())

        val scheduleArray = JSONArray()
        allSchedules.forEach {
            val obj = JSONObject()
            obj.put("id", it.id)
            obj.put("time", it.time)
            obj.put("title", it.title)
            obj.put("location", it.location)
            obj.put("type", it.type)
            obj.put("remark", it.remark)
            obj.put("dayOfWeek", it.dayOfWeek)
            obj.put("sectionSlot", it.sectionSlot)
            obj.put("startWeek", it.startWeek)
            obj.put("endWeek", it.endWeek)
            obj.put("weekType", it.weekType)
            obj.put("teacher", it.teacher)
            scheduleArray.put(obj)
        }
        editor.putString(KEY_SCHEDULES, scheduleArray.toString())
        editor.apply()
    }

    LaunchedEffect(Unit) {
        if (!isInitialized) {
            saveChanges()
            sharedPrefs.edit().putBoolean(KEY_INITIALIZED, true).apply()
        }
    }

    // 视图模式：0 = 课程表(二维网格)，1 = 日程与待办
    var viewMode by remember { mutableStateOf(0) }
    var showWeekend by remember {
        mutableStateOf(
            if (sharedPrefs.contains(KEY_SHOW_WEEKEND)) {
                sharedPrefs.getBoolean(KEY_SHOW_WEEKEND, false)
            } else {
                todayWeekday >= 6
            }
        )
    }
    val visibleDays = remember(showWeekend) {
        if (showWeekend) listOf(1, 2, 3, 4, 5, 6, 7) else listOf(1, 2, 3, 4, 5)
    }

    // 保留用户自定义的日程排列顺序，且按当前学期周过滤非本周课程
    val todayAgendaItems = remember(allSchedules.toList(), todayWeekday, currentSemesterWeek) {
        allSchedules.filter { item ->
            (item.dayOfWeek == 0 || item.dayOfWeek == todayWeekday) &&
                (item.dayOfWeek == 0 || isCourseActiveInWeek(item, currentSemesterWeek))
        }
    }

    // 预索引二维课表映射表，O(1) 查找每格课程
    val scheduleGridMap = remember(allSchedules.toList()) {
        allSchedules
            .filter { it.dayOfWeek in 1..7 }
            .groupBy { it.dayOfWeek to resolveSectionSlot(it) }
    }

    // 弹窗状态
    var showAddChoiceDialog by remember { mutableStateOf(false) }
    var showTodoDialog by remember { mutableStateOf(false) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var showImportExportDialog by remember { mutableStateOf(false) }
    var showEamsWebViewImport by remember { mutableStateOf(false) }
    var showWeekPickerDialog by remember { mutableStateOf(false) }
    var showTimetableSettingsDialog by remember { mutableStateOf(false) }
    var pasteImportText by remember { mutableStateOf("") }
    var pendingImportedCourses by remember { mutableStateOf<List<ScheduleItem>?>(null) }

    // 课程详情预览弹窗（参考 Apple/MIUI 系统课表：点击课程先看优雅详情卡，再决定编辑或删除）
    var previewCourseDetail by remember { mutableStateOf<ScheduleItem?>(null) }

    // 独立拖动排序状态：日程与待办清单互不干扰
    val density = LocalDensity.current
    val listSpacingPx = with(density) { 12.dp.toPx() }
    var draggingScheduleId by remember { mutableStateOf<String?>(null) }
    var scheduleDragOffsetY by remember { mutableFloatStateOf(0f) }
    var lastScheduleDragEndAt by remember { mutableLongStateOf(0L) }
    val scheduleHeights = remember { mutableStateMapOf<String, Int>() }

    var draggingTodoId by remember { mutableStateOf<String?>(null) }
    var todoDragOffsetY by remember { mutableFloatStateOf(0f) }
    var lastTodoDragEndAt by remember { mutableLongStateOf(0L) }
    val todoHeights = remember { mutableStateMapOf<String, Int>() }

    val latestTodayAgenda by rememberUpdatedState(todayAgendaItems)

    val fileImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes == null) {
                Toast.makeText(context, "无法读取所选文件", Toast.LENGTH_SHORT).show()
                return@rememberLauncherForActivityResult
            }
            val content = decodeTextSafely(bytes)
            val parsed = parseScheduleImportText(content)
            if (parsed.isEmpty()) {
                Toast.makeText(context, "未识别到有效课表数据，请核对 CSV/JSON 格式", Toast.LENGTH_LONG).show()
            } else {
                showImportExportDialog = false
                pendingImportedCourses = parsed
            }
        } catch (e: Exception) {
            Toast.makeText(context, "读取文件失败: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    var selectedScheduleForDetail by remember { mutableStateOf<ScheduleItem?>(null) }
    var editSchTitle by remember { mutableStateOf("") }
    var editSchTime by remember { mutableStateOf("") }
    var editSchLoc by remember { mutableStateOf("") }
    var editSchType by remember { mutableStateOf("") }
    var editSchRemark by remember { mutableStateOf("") }
    var editSchTeacher by remember { mutableStateOf("") }
    var editSchDay by remember { mutableStateOf(todayWeekday) }
    var editSchSlot by remember { mutableStateOf(0) }
    var editSchStartWeek by remember { mutableIntStateOf(1) }
    var editSchEndWeek by remember { mutableIntStateOf(20) }
    var editSchWeekType by remember { mutableIntStateOf(0) }

    var selectedTodoForDetail by remember { mutableStateOf<TodoItem?>(null) }
    var editTodoContent by remember { mutableStateOf("") }
    var editTodoRemark by remember { mutableStateOf("") }

    var scheduleToDelete by remember { mutableStateOf<ScheduleItem?>(null) }
    var todoToDelete by remember { mutableStateOf<TodoItem?>(null) }

    var newTodoText by remember { mutableStateOf("") }
    var newTodoRemark by remember { mutableStateOf("") }

    var newSchTitle by remember { mutableStateOf("") }
    var newSchTime by remember { mutableStateOf(TIMETABLE_SLOTS[0].defaultTime) }
    var newSchLoc by remember { mutableStateOf("") }
    var newSchType by remember { mutableStateOf("课程") }
    var newSchRemark by remember { mutableStateOf("") }
    var newSchTeacher by remember { mutableStateOf("") }
    var newSchDay by remember { mutableStateOf(todayWeekday) }
    var newSchSlot by remember { mutableStateOf(0) }
    var newSchStartWeek by remember { mutableIntStateOf(1) }
    var newSchEndWeek by remember { mutableIntStateOf(16) }
    var newSchWeekType by remember { mutableIntStateOf(0) }

    fun openAddCourseForCell(day: Int, slotIndex: Int) {
        val meta = TIMETABLE_SLOTS.getOrElse(slotIndex) { TIMETABLE_SLOTS[0] }
        newSchTitle = ""
        newSchLoc = ""
        newSchRemark = ""
        newSchTeacher = ""
        newSchType = "课程"
        newSchDay = day
        newSchSlot = slotIndex
        newSchTime = meta.defaultTime
        newSchStartWeek = 1
        newSchEndWeek = 16
        newSchWeekType = 0
        showScheduleDialog = true
    }

    fun openEditSchedule(item: ScheduleItem) {
        selectedScheduleForDetail = item
        editSchTitle = item.title
        editSchTime = item.time
        editSchLoc = item.location
        editSchType = item.type
        editSchRemark = item.remark
        editSchTeacher = item.teacher
        editSchDay = item.dayOfWeek
        editSchSlot = resolveSectionSlot(item)
        editSchStartWeek = item.startWeek
        editSchEndWeek = item.endWeek
        editSchWeekType = item.weekType
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
        containerColor = palette.containerBg,
        topBar = {
            if (showBackButton) {
                MasuTopBar(
                    title = "第 $viewingWeek 周 · 课表",
                    subtitle = currentDateStr,
                    isDarkTheme = isDarkTheme,
                    onBackClick = onBackClick,
                    actions = {
                        IconButton(onClick = { showImportExportDialog = true }) {
                            Icon(
                                imageVector = Icons.Default.FileUpload,
                                contentDescription = "导入或导出课表",
                                tint = palette.titleText
                            )
                        }
                        IconButton(onClick = { showTimetableSettingsDialog = true }) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "课表设置",
                                tint = palette.titleText
                            )
                        }
                    }
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.containerBg)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showWeekPickerDialog = true }
                            .padding(end = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "第 $viewingWeek 周",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.titleText
                            )
                            if (viewingWeek != currentSemesterWeek) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = palette.accentOrange.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "非本周",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.accentOrange,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = "$currentMonthStr · $currentDateStr",
                            fontSize = 12.sp,
                            color = palette.descText
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = palette.cardBg,
                            modifier = Modifier
                                .magneticPress(maxPullDp = 2.5f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showImportExportDialog = true }
                        ) {
                            Text(
                                text = "导入",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.secondaryText,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        if (viewMode == 0) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = palette.cardBg,
                                modifier = Modifier
                                    .magneticPress(maxPullDp = 2.5f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        showWeekend = !showWeekend
                                        sharedPrefs.edit().putBoolean(KEY_SHOW_WEEKEND, showWeekend).apply()
                                    }
                            ) {
                                Text(
                                    text = if (showWeekend) "7天" else "5天",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.accentBlue,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = palette.cardBg,
                                modifier = Modifier
                                    .magneticPress(maxPullDp = 2.5f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { showTimetableSettingsDialog = true }
                            ) {
                                Box(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                    Icon(
                                        imageVector = Icons.Default.Tune,
                                        contentDescription = "课表设置",
                                        tint = palette.secondaryText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddChoiceDialog = true },
                containerColor = palette.accentBlue,
                contentColor = Color.White,
                shape = CircleShape,
                modifier = Modifier.magneticPress(maxPullDp = 4f)
            ) {
                Icon(imageVector = Icons.Default.Add, contentDescription = "添加")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .pointerInput(viewMode) {
                    var totalDragX = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { totalDragX = 0f },
                        onHorizontalDrag = { _, dragAmount -> totalDragX += dragAmount },
                        onDragEnd = {
                            if (totalDragX < -90f && viewMode == 0) {
                                viewMode = 1
                            } else if (totalDragX > 90f && viewMode == 1) {
                                viewMode = 0
                            }
                        }
                    )
                }
        ) {
            LiquidSegmentedTabBar(
                tabs = listOf("课程表", "日程待办"),
                selectedIndex = viewMode,
                isDarkTheme = isDarkTheme,
                onSelect = { viewMode = it },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))

            if (viewMode == 0) {
                // ==================== Apple/系统风格二维课程表视图 ====================
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp)
                ) {
                    // 周次快捷切换条（< 第 X 周 > + 回到本周）
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { if (viewingWeek > 1) viewingWeek-- },
                                enabled = viewingWeek > 1,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ChevronLeft,
                                    contentDescription = "上一周",
                                    tint = if (viewingWeek > 1) palette.titleText else palette.divider,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = "第 $viewingWeek 周",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.titleText,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { showWeekPickerDialog = true }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                            IconButton(
                                onClick = { if (viewingWeek < totalSemesterWeeks) viewingWeek++ },
                                enabled = viewingWeek < totalSemesterWeeks,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = "下一周",
                                    tint = if (viewingWeek < totalSemesterWeeks) palette.titleText else palette.divider,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        if (viewingWeek != currentSemesterWeek) {
                            Text(
                                text = "回到第 $currentSemesterWeek 周",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.accentBlue,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { viewingWeek = currentSemesterWeek }
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        } else if (showBackButton) {
                            Text(
                                text = if (showWeekend) "切换5天" else "显示周末",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.accentBlue,
                                modifier = Modifier.clickable { showWeekend = !showWeekend }
                            )
                        } else {
                            Text(
                                text = "点空格排课 · 点周次设本周",
                                fontSize = 11.sp,
                                color = palette.descText
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Apple 日历风格星期 + 真实日期表头
                    val weekOffset = viewingWeek - currentSemesterWeek
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.width(42.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${Calendar.getInstance().get(Calendar.MONTH) + 1}月",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.descText
                            )
                        }

                        visibleDays.forEach { day ->
                            val (dateNum, isTodayDate) = getDateLabelForWeekDay(weekOffset, day)
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .centerFocusScale(isFocused = isTodayDate, focusedScale = 1.05f, unfocusedScale = 0.98f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = weekdayLabel(day).removePrefix("周"),
                                    fontSize = 11.sp,
                                    fontWeight = if (isTodayDate) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isTodayDate) palette.accentBlue else palette.descText
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(if (isTodayDate) palette.accentBlue else Color.Transparent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = dateNum,
                                        fontSize = 11.sp,
                                        fontWeight = if (isTodayDate) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isTodayDate) Color.White else palette.titleText
                                    )
                                }
                            }
                        }
                    }

                    // 5 大节次二维网格 + 午休/晚间柔和分区分隔
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TIMETABLE_SLOTS.forEach { slot ->
                            if (slot.slotIndex == 2) {
                                PeriodDividerRow(label = "午休", isDarkTheme = isDarkTheme)
                            } else if (slot.slotIndex == 4) {
                                PeriodDividerRow(label = "晚间", isDarkTheme = isDarkTheme)
                            }

                            val isCurrentSlot = viewingWeek == currentSemesterWeek && slot.slotIndex == activeSlotIndex

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(94.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // 左侧节次与完整起止时间（读取自定义或马院默认作息）
                                val (slotStartStr, slotEndStr) = customSlotTimes.getOrElse(slot.slotIndex) {
                                    slot.startTimeHint to slot.endTimeHint
                                }
                                Column(
                                    modifier = Modifier
                                        .width(42.dp)
                                        .fillMaxHeight(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = slot.sectionLabel,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isCurrentSlot) palette.accentBlue else palette.titleText
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = slotStartStr,
                                        fontSize = 9.sp,
                                        color = if (isCurrentSlot) palette.accentBlue else palette.descText
                                    )
                                    Text(
                                        text = slotEndStr,
                                        fontSize = 8.sp,
                                        color = palette.descText.copy(alpha = 0.72f)
                                    )
                                }

                                // 星期列课程格
                                visibleDays.forEach { day ->
                                    val cellCourses = scheduleGridMap[day to slot.slotIndex].orEmpty()
                                    val activeCourses = cellCourses.filter { isCourseActiveInWeek(it, viewingWeek) }
                                    val primaryCourse = activeCourses.firstOrNull()
                                    val inactiveFallback = if (primaryCourse == null && showNonCurrentWeek) cellCourses.firstOrNull() else null
                                    val (_, isTodayDate) = getDateLabelForWeekDay(weekOffset, day)

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .padding(horizontal = 2.5.dp)
                                    ) {
                                        when {
                                            primaryCourse != null -> {
                                                val style = courseStyleFor(primaryCourse.title)
                                                val bg = if (isDarkTheme) style.darkBg else style.lightBg
                                                val fg = if (isDarkTheme) style.darkText else style.lightText
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = bg,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .magneticPress(maxPullDp = 2.5f)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .clickable { previewCourseDetail = primaryCourse }
                                                ) {
                                                    Row(modifier = Modifier.fillMaxSize()) {
                                                        // Apple Calendar 风格左侧饱和色竖条
                                                        Box(
                                                            modifier = Modifier
                                                                .width(3.5.dp)
                                                                .fillMaxHeight()
                                                                .background(style.accent)
                                                        )
                                                        Column(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .fillMaxHeight()
                                                                .padding(horizontal = 5.dp, vertical = 6.dp),
                                                            verticalArrangement = Arrangement.SpaceBetween
                                                        ) {
                                                            Text(
                                                                text = primaryCourse.title,
                                                                fontSize = if (showWeekend) 10.sp else 11.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                lineHeight = 13.sp,
                                                                color = fg,
                                                                maxLines = 3,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            Column {
                                                                Text(
                                                                    text = "@${primaryCourse.location}",
                                                                    fontSize = if (showWeekend) 8.sp else 9.sp,
                                                                    fontWeight = FontWeight.Medium,
                                                                    color = fg.copy(alpha = 0.85f),
                                                                    maxLines = 2,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                                if (!showWeekend && primaryCourse.teacher.isNotBlank()) {
                                                                    Text(
                                                                        text = primaryCourse.teacher,
                                                                        fontSize = 8.sp,
                                                                        color = fg.copy(alpha = 0.72f),
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis
                                                                    )
                                                                }
                                                                if (activeCourses.size > 1) {
                                                                    Text(
                                                                        text = "+${activeCourses.size - 1}门",
                                                                        fontSize = 8.sp,
                                                                        color = style.accent
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                            inactiveFallback != null -> {
                                                // 非本周课程淡色占位提示，点击可查看详情
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = palette.cardBg.copy(alpha = 0.55f),
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .border(
                                                            width = 0.7.dp,
                                                            color = palette.divider.copy(alpha = 0.6f),
                                                            shape = RoundedCornerShape(10.dp)
                                                        )
                                                        .clickable { previewCourseDetail = inactiveFallback }
                                                ) {
                                                    Column(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .padding(5.dp),
                                                        verticalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text(
                                                            text = "[非本周] ${inactiveFallback.title}",
                                                            fontSize = 9.sp,
                                                            lineHeight = 11.sp,
                                                            color = palette.descText.copy(alpha = 0.7f),
                                                            maxLines = 3,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = "${inactiveFallback.startWeek}-${inactiveFallback.endWeek}周",
                                                            fontSize = 8.sp,
                                                            color = palette.descText.copy(alpha = 0.6f)
                                                        )
                                                    }
                                                }
                                            }
                                            else -> {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(
                                                            when {
                                                                isTodayDate && isCurrentSlot -> palette.accentBlue.copy(alpha = if (isDarkTheme) 0.14f else 0.11f)
                                                                isTodayDate -> palette.accentBlue.copy(alpha = if (isDarkTheme) 0.06f else 0.05f)
                                                                else -> palette.cardBg.copy(alpha = if (isDarkTheme) 0.42f else 0.52f)
                                                            }
                                                        )
                                                        .border(
                                                            width = 0.5.dp,
                                                            color = palette.divider.copy(alpha = 0.35f),
                                                            shape = RoundedCornerShape(10.dp)
                                                        )
                                                        .clickable { openAddCourseForCell(day, slot.slotIndex) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(84.dp))
                }
            } else {
                // ==================== 日程与待办视图（两者独立长按 1.5 秒直接上下拖动排序） ====================
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(
                            rememberScrollState(),
                            enabled = draggingScheduleId == null && draggingTodoId == null
                        )
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "📅 今日日程与课程 (${todayAgendaItems.size}项)",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.titleText
                        )
                        Text(
                            text = "长按拖动排序",
                            fontSize = 11.sp,
                            color = palette.descText
                        )
                    }

                    if (todayAgendaItems.isEmpty()) {
                        MasuCard(
                            isDarkTheme = isDarkTheme,
                            uiStyle = uiStyle,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "今日暂无日程安排，点击右下角 + 号添加",
                                fontSize = 13.sp,
                                color = palette.descText,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                    } else {
                        todayAgendaItems.forEach { schedule ->
                            key(schedule.id) {
                                val isDragging = draggingScheduleId == schedule.id
                                val dragScale by animateFloatAsState(
                                    targetValue = if (isDragging) 1.03f else 1f,
                                    animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
                                    label = "sch_drag_scale_${schedule.id}"
                                )
                                val typeColor = when (schedule.type) {
                                    "自习" -> palette.accentGreen
                                    "事务" -> palette.accentOrange
                                    else -> palette.accentBlue
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .zIndex(if (isDragging) 10f else 0f)
                                        .onGloballyPositioned { scheduleHeights[schedule.id] = it.size.height }
                                        .longHoldDraggable(
                                            key = schedule.id,
                                            holdDurationMs = 1500L,
                                            onDragStart = {
                                                draggingScheduleId = schedule.id
                                                scheduleDragOffsetY = 0f
                                            },
                                            onDrag = { _, dy ->
                                                scheduleDragOffsetY += dy
                                                val list = latestTodayAgenda
                                                val curIdx = list.indexOfFirst { it.id == schedule.id }
                                                if (curIdx != -1) {
                                                    if (scheduleDragOffsetY > 0f && curIdx < list.lastIndex) {
                                                        val nextItem = list[curIdx + 1]
                                                        val threshold = (scheduleHeights[nextItem.id] ?: 160) * 0.55f + listSpacingPx
                                                        if (scheduleDragOffsetY > threshold) {
                                                            val fromAll = allSchedules.indexOfFirst { it.id == schedule.id }
                                                            val toAll = allSchedules.indexOfFirst { it.id == nextItem.id }
                                                            if (fromAll != -1 && toAll != -1) {
                                                                val tmp = allSchedules[fromAll]
                                                                allSchedules[fromAll] = allSchedules[toAll]
                                                                allSchedules[toAll] = tmp
                                                                scheduleDragOffsetY -= ((scheduleHeights[nextItem.id] ?: 160) + listSpacingPx)
                                                            }
                                                        }
                                                    } else if (scheduleDragOffsetY < 0f && curIdx > 0) {
                                                        val prevItem = list[curIdx - 1]
                                                        val threshold = (scheduleHeights[prevItem.id] ?: 160) * 0.55f + listSpacingPx
                                                        if (scheduleDragOffsetY < -threshold) {
                                                            val fromAll = allSchedules.indexOfFirst { it.id == schedule.id }
                                                            val toAll = allSchedules.indexOfFirst { it.id == prevItem.id }
                                                            if (fromAll != -1 && toAll != -1) {
                                                                val tmp = allSchedules[fromAll]
                                                                allSchedules[fromAll] = allSchedules[toAll]
                                                                allSchedules[toAll] = tmp
                                                                scheduleDragOffsetY += ((scheduleHeights[prevItem.id] ?: 160) + listSpacingPx)
                                                            }
                                                        }
                                                    }
                                                }
                                            },
                                            onDragEnd = {
                                                draggingScheduleId = null
                                                scheduleDragOffsetY = 0f
                                                lastScheduleDragEndAt = SystemClock.uptimeMillis()
                                                saveChanges()
                                            }
                                        )
                                        .graphicsLayer {
                                            translationY = if (isDragging) scheduleDragOffsetY else 0f
                                            scaleX = dragScale
                                            scaleY = dragScale
                                        }
                                ) {
                                    MasuCard(
                                        isDarkTheme = isDarkTheme,
                                        uiStyle = uiStyle,
                                        enableMagnetic = !isDragging,
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = {
                                            if (SystemClock.uptimeMillis() - lastScheduleDragEndAt < 450L) return@MasuCard
                                            openEditSchedule(schedule)
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(4.dp)
                                                    .height(46.dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(typeColor)
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(
                                                        text = schedule.title,
                                                        fontSize = 15.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = palette.titleText,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Surface(
                                                        color = typeColor.copy(alpha = 0.14f),
                                                        shape = RoundedCornerShape(6.dp)
                                                    ) {
                                                        Text(
                                                            text = "${schedule.type} · ${weekdayLabel(schedule.dayOfWeek)}",
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            color = typeColor,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(5.dp))
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(
                                                        imageVector = Icons.Default.AccessTime,
                                                        contentDescription = null,
                                                        tint = palette.descText,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = schedule.time,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = palette.secondaryText
                                                    )
                                                    Spacer(modifier = Modifier.width(10.dp))
                                                    Icon(
                                                        imageVector = Icons.Default.Place,
                                                        contentDescription = null,
                                                        tint = palette.descText,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(3.dp))
                                                    Text(
                                                        text = schedule.location,
                                                        fontSize = 12.sp,
                                                        color = palette.descText,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                if (schedule.remark.isNotBlank()) {
                                                    Spacer(modifier = Modifier.height(3.dp))
                                                    Text(
                                                        text = "备注: ${schedule.remark}",
                                                        fontSize = 11.sp,
                                                        color = typeColor,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            IconButton(
                                                onClick = { scheduleToDelete = schedule },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Delete,
                                                    contentDescription = "删除日程",
                                                    tint = palette.descText,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 待办清单区块（与日程完全独立，长按 1.5 秒直接上下拖动排序）
                    val completedCount = todoList.count { it.isCompleted }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "✅ 随手记待办清单",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.titleText
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "$completedCount / ${todoList.size}",
                                    fontSize = 12.sp,
                                    color = palette.descText
                                )
                                if (completedCount > 0) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                todoList.removeAll { it.isCompleted }
                                                saveChanges()
                                            }
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CleaningServices,
                                            contentDescription = "清理已完成",
                                            tint = palette.accentBlue,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = "清理已完成",
                                            fontSize = 11.sp,
                                            color = palette.accentBlue,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                        if (todoList.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { completedCount.toFloat() / todoList.size.toFloat() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = palette.accentGreen,
                                trackColor = palette.divider.copy(alpha = 0.5f)
                            )
                        }
                    }

                    todoList.forEach { todo ->
                        key(todo.id) {
                            val isDragging = draggingTodoId == todo.id
                            val dragScale by animateFloatAsState(
                                targetValue = if (isDragging) 1.03f else 1f,
                                animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
                                label = "todo_drag_scale_${todo.id}"
                            )

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .zIndex(if (isDragging) 10f else 0f)
                                    .onGloballyPositioned { todoHeights[todo.id] = it.size.height }
                                    .longHoldDraggable(
                                        key = todo.id,
                                        holdDurationMs = 1500L,
                                        onDragStart = {
                                            draggingTodoId = todo.id
                                            todoDragOffsetY = 0f
                                        },
                                        onDrag = { _, dy ->
                                            todoDragOffsetY += dy
                                            val curIdx = todoList.indexOfFirst { it.id == todo.id }
                                            if (curIdx != -1) {
                                                if (todoDragOffsetY > 0f && curIdx < todoList.lastIndex) {
                                                    val nextItem = todoList[curIdx + 1]
                                                    val threshold = (todoHeights[nextItem.id] ?: 110) * 0.55f + listSpacingPx
                                                    if (todoDragOffsetY > threshold) {
                                                        val moved = todoList.removeAt(curIdx)
                                                        todoList.add(curIdx + 1, moved)
                                                        todoDragOffsetY -= ((todoHeights[nextItem.id] ?: 110) + listSpacingPx)
                                                    }
                                                } else if (todoDragOffsetY < 0f && curIdx > 0) {
                                                    val prevItem = todoList[curIdx - 1]
                                                    val threshold = (todoHeights[prevItem.id] ?: 110) * 0.55f + listSpacingPx
                                                    if (todoDragOffsetY < -threshold) {
                                                        val moved = todoList.removeAt(curIdx)
                                                        todoList.add(curIdx - 1, moved)
                                                        todoDragOffsetY += ((todoHeights[prevItem.id] ?: 110) + listSpacingPx)
                                                    }
                                                }
                                            }
                                        },
                                        onDragEnd = {
                                            draggingTodoId = null
                                            todoDragOffsetY = 0f
                                            lastTodoDragEndAt = SystemClock.uptimeMillis()
                                            saveChanges()
                                        }
                                    )
                                    .graphicsLayer {
                                        translationY = if (isDragging) todoDragOffsetY else 0f
                                        scaleX = dragScale
                                        scaleY = dragScale
                                    }
                            ) {
                                MasuCard(
                                    isDarkTheme = isDarkTheme,
                                    uiStyle = uiStyle,
                                    cornerRadius = 12.dp,
                                    enableMagnetic = !isDragging,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        if (SystemClock.uptimeMillis() - lastTodoDragEndAt < 450L) return@MasuCard
                                        selectedTodoForDetail = todo
                                        editTodoContent = todo.content
                                        editTodoRemark = todo.remark
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(24.dp)
                                                    .clip(CircleShape)
                                                    .background(if (todo.isCompleted) palette.accentBlue else Color.Transparent)
                                                    .border(2.dp, if (todo.isCompleted) palette.accentBlue else palette.descText, CircleShape)
                                                    .clickable {
                                                        val index = todoList.indexOf(todo)
                                                        if (index != -1) {
                                                            todoList[index] = todo.copy(isCompleted = !todo.isCompleted)
                                                            saveChanges()
                                                        }
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (todo.isCompleted) {
                                                    Icon(
                                                        imageVector = Icons.Default.Check,
                                                        contentDescription = "完成",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column {
                                                Text(
                                                    text = todo.content,
                                                    fontSize = 14.sp,
                                                    color = if (todo.isCompleted) palette.descText else palette.titleText,
                                                    textDecoration = if (todo.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                                                )
                                                if (todo.remark.isNotBlank()) {
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Text(
                                                        text = "备注: ${todo.remark}",
                                                        fontSize = 12.sp,
                                                        color = palette.descText,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }

                                        IconButton(
                                            onClick = { todoToDelete = todo },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = "删除待办",
                                                tint = palette.descText,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(76.dp))
                }
            }
        }
    }

    if (showEamsWebViewImport) {
        EamsImportOverlay(
            isDarkTheme = isDarkTheme,
            onDismiss = { showEamsWebViewImport = false },
            onExtracted = { result ->
                showEamsWebViewImport = false
                result.detectedWeek?.let { wk ->
                    currentSemesterWeek = wk
                    viewingWeek = wk
                    sharedPrefs.edit().putInt(KEY_CURRENT_WEEK, wk).apply()
                }
                pendingImportedCourses = result.courses
            }
        )
    }
    }

    // 课程详情预览弹窗（Apple/MIUI 风格）
    previewCourseDetail?.let { course ->
        val style = courseStyleFor(course.title)
        val slotLabel = TIMETABLE_SLOTS.getOrElse(resolveSectionSlot(course)) { TIMETABLE_SLOTS[0] }.sectionLabel
        AlertDialog(
            onDismissRequest = { previewCourseDetail = null },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .width(5.dp)
                            .height(22.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(style.accent)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = course.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DetailInfoLine("时间", "${weekdayLabel(course.dayOfWeek)} 第${slotLabel}节（${course.time}）", palette.descText, palette.titleText)
                    DetailInfoLine("教室", course.location, palette.descText, palette.titleText)
                    DetailInfoLine("周次", "第 ${course.startWeek}-${course.endWeek} 周 · ${weekTypeLabel(course.weekType)}", palette.descText, palette.titleText)
                    if (course.teacher.isNotBlank()) {
                        DetailInfoLine("教师", course.teacher, palette.descText, palette.titleText)
                    }
                    if (course.remark.isNotBlank()) {
                        DetailInfoLine("备注", course.remark, palette.descText, palette.titleText)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    previewCourseDetail = null
                    openEditSchedule(course)
                }) {
                    Text("编辑")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        previewCourseDetail = null
                        scheduleToDelete = course
                    }) {
                        Text("删除", color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = { previewCourseDetail = null }) {
                        Text("关闭")
                    }
                }
            }
        )
    }

    // 设置当前学期周次弹窗
    if (showWeekPickerDialog) {
        AlertDialog(
            onDismissRequest = { showWeekPickerDialog = false },
            title = { Text("设置当前学期周次", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "选择当前所在周次（第 1 ~ $totalSemesterWeeks 周），课表将自动对齐日期与单双周课程：",
                        fontSize = 12.sp,
                        color = palette.descText
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items((1..totalSemesterWeeks).toList()) { wk ->
                            val selected = wk == currentSemesterWeek
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) palette.accentBlue else palette.elevatedBg,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        currentSemesterWeek = wk
                                        viewingWeek = wk
                                        sharedPrefs.edit().putInt(KEY_CURRENT_WEEK, wk).apply()
                                        showWeekPickerDialog = false
                                    }
                            ) {
                                Text(
                                    text = "第${wk}周",
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.White else palette.titleText,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showWeekPickerDialog = false }) {
                    Text("关闭")
                }
            }
        )
    }

    // 课表文件导入 / 导出弹窗
    if (showImportExportDialog) {
        AlertDialog(
            onDismissRequest = { showImportExportDialog = false },
            title = { Text("课表导入与导出", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    Button(
                        onClick = {
                            showImportExportDialog = false
                            showEamsWebViewImport = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("⚡ 从马鞍山学院教务系统一键导入", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = {
                            fileImportLauncher.launch(
                                arrayOf(
                                    "text/*",
                                    "application/json",
                                    "text/csv",
                                    "text/comma-separated-values",
                                    "*/*"
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("从本地文件导入（.csv / .json）")
                    }

                    OutlinedTextField(
                        value = pasteImportText,
                        onValueChange = { pasteImportText = it },
                        label = { Text("或粘贴 CSV / JSON 课表文本") },
                        placeholder = { Text("例如：周一,1-2,高等数学,教一-302") },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val sample = "星期,节次,课程名称,教室,时间段,备注,教师\n周一,1-2,高等数学,教一-302,08:30 - 10:10,带习题册,张老师"
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("CourseCsvTemplate", sample))
                                Toast.makeText(context, "已复制 CSV 模板到剪贴板", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("复制模板", fontSize = 12.sp)
                        }

                        Button(
                            onClick = {
                                val parsed = parseScheduleImportText(pasteImportText)
                                if (parsed.isEmpty()) {
                                    Toast.makeText(context, "未解析出课程，请检查格式", Toast.LENGTH_SHORT).show()
                                } else {
                                    showImportExportDialog = false
                                    pendingImportedCourses = parsed
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("解析文本", fontSize = 12.sp)
                        }
                    }

                    HorizontalDivider(color = palette.divider.copy(alpha = 0.6f))

                    OutlinedButton(
                        onClick = {
                            val csv = exportSchedulesToCsv(allSchedules)
                            try {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, csv)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "导出分享课表 (CSV)"))
                            } catch (_: Exception) {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("ExportedCourses", csv))
                                Toast.makeText(context, "已复制课表 CSV 到剪贴板", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("导出分享当前课表（CSV）")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showImportExportDialog = false }) {
                    Text("关闭")
                }
            }
        )
    }

    // 导入确认弹窗（覆盖或追加）
    pendingImportedCourses?.let { imported ->
        AlertDialog(
            onDismissRequest = { pendingImportedCourses = null },
            title = { Text("确认导入 ${imported.size} 门课程", fontWeight = FontWeight.Bold) },
            text = { Text("请选择将解析出的课程追加到现有安排，还是替换原有“课程”条目？") },
            confirmButton = {
                Button(onClick = {
                    allSchedules.removeAll { it.type == "课程" }
                    allSchedules.addAll(0, imported)
                    saveChanges()
                    pasteImportText = ""
                    pendingImportedCourses = null
                    Toast.makeText(context, "已覆盖导入 ${imported.size} 门课程", Toast.LENGTH_SHORT).show()
                }) {
                    Text("覆盖课程")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        allSchedules.addAll(imported)
                        saveChanges()
                        pasteImportText = ""
                        pendingImportedCourses = null
                        Toast.makeText(context, "已追加导入 ${imported.size} 门课程", Toast.LENGTH_SHORT).show()
                    }) {
                        Text("追加导入")
                    }
                    TextButton(onClick = { pendingImportedCourses = null }) {
                        Text("取消")
                    }
                }
            }
        )
    }

    // 1. 添加选择弹窗
    if (showAddChoiceDialog) {
        AlertDialog(
            onDismissRequest = { showAddChoiceDialog = false },
            title = { Text("选择添加类型", fontWeight = FontWeight.Bold) },
            text = { Text("你想添加新的课程 / 日程，还是随手记待办？") },
            confirmButton = {
                TextButton(onClick = {
                    showAddChoiceDialog = false
                    openAddCourseForCell(todayWeekday, 0)
                }) {
                    Text("添加课程/日程")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAddChoiceDialog = false
                    showTodoDialog = true
                }) {
                    Text("添加待办")
                }
            }
        )
    }

    // 2. 添加待办弹窗
    if (showTodoDialog) {
        AlertDialog(
            onDismissRequest = { showTodoDialog = false },
            title = { Text(text = "添加新待办", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newTodoText,
                        onValueChange = { newTodoText = it },
                        label = { Text("输入要做的事情...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newTodoRemark,
                        onValueChange = { newTodoRemark = it },
                        label = { Text("添加备注（可选）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (newTodoText.isNotBlank()) {
                        todoList.add(TodoItem(content = newTodoText.trim(), remark = newTodoRemark.trim()))
                        newTodoText = ""
                        newTodoRemark = ""
                        showTodoDialog = false
                        saveChanges()
                    }
                }) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTodoDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    // 3. 添加课程/日程弹窗
    if (showScheduleDialog) {
        AlertDialog(
            onDismissRequest = { showScheduleDialog = false },
            title = { Text(text = "添加课程 / 日程", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    OutlinedTextField(
                        value = newSchTitle,
                        onValueChange = { newSchTitle = it },
                        label = { Text("名称（如：线性代数）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newSchLoc,
                        onValueChange = { newSchLoc = it },
                        label = { Text("教室 / 地点（如：教三-201）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    SectionSlotChipRow(
                        selectedSlot = newSchSlot,
                        onSelect = { slotIdx ->
                            newSchSlot = slotIdx
                            newSchTime = TIMETABLE_SLOTS[slotIdx].defaultTime
                        },
                        isDarkTheme = isDarkTheme
                    )
                    OutlinedTextField(
                        value = newSchTime,
                        onValueChange = { newSchTime = it },
                        label = { Text("时间段") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    ScheduleTypeSelector(
                        selectedType = newSchType,
                        onSelect = { newSchType = it },
                        isDarkTheme = isDarkTheme
                    )
                    WeekdayChipRow(
                        selectedDay = newSchDay,
                        onSelect = { newSchDay = it },
                        isDarkTheme = isDarkTheme
                    )
                    WeekTypeSelector(
                        selectedWeekType = newSchWeekType,
                        onSelect = { newSchWeekType = it },
                        isDarkTheme = isDarkTheme
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newSchStartWeek.toString(),
                            onValueChange = { v -> v.toIntOrNull()?.let { newSchStartWeek = it.coerceIn(1, 20) } },
                            label = { Text("起始周") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = newSchEndWeek.toString(),
                            onValueChange = { v -> v.toIntOrNull()?.let { newSchEndWeek = it.coerceIn(1, 20) } },
                            label = { Text("结束周") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = newSchTeacher,
                        onValueChange = { newSchTeacher = it },
                        label = { Text("任课教师（可选）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newSchRemark,
                        onValueChange = { newSchRemark = it },
                        label = { Text("备注详情（可选）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (newSchTitle.isNotBlank() && newSchTime.isNotBlank()) {
                        val sW = minOf(newSchStartWeek, newSchEndWeek)
                        val eW = maxOf(newSchStartWeek, newSchEndWeek)
                        allSchedules.add(
                            ScheduleItem(
                                title = newSchTitle.trim(),
                                time = newSchTime.trim(),
                                location = if (newSchLoc.isBlank()) "校内" else newSchLoc.trim(),
                                type = newSchType.ifBlank { "课程" },
                                remark = newSchRemark.trim(),
                                dayOfWeek = newSchDay,
                                sectionSlot = newSchSlot,
                                startWeek = sW,
                                endWeek = eW,
                                weekType = newSchWeekType,
                                teacher = newSchTeacher.trim()
                            )
                        )
                        newSchTitle = ""
                        newSchLoc = ""
                        newSchRemark = ""
                        newSchTeacher = ""
                        showScheduleDialog = false
                        saveChanges()
                    }
                }) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showScheduleDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    // 4. 编辑课程/日程弹窗
    selectedScheduleForDetail?.let { schedule ->
        AlertDialog(
            onDismissRequest = { selectedScheduleForDetail = null },
            title = { Text(text = "编辑课程 / 日程", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    OutlinedTextField(
                        value = editSchTitle,
                        onValueChange = { editSchTitle = it },
                        label = { Text("名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editSchLoc,
                        onValueChange = { editSchLoc = it },
                        label = { Text("教室 / 地点") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    SectionSlotChipRow(
                        selectedSlot = editSchSlot,
                        onSelect = { slotIdx ->
                            editSchSlot = slotIdx
                            editSchTime = TIMETABLE_SLOTS[slotIdx].defaultTime
                        },
                        isDarkTheme = isDarkTheme
                    )
                    OutlinedTextField(
                        value = editSchTime,
                        onValueChange = { editSchTime = it },
                        label = { Text("时间段") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    ScheduleTypeSelector(
                        selectedType = editSchType,
                        onSelect = { editSchType = it },
                        isDarkTheme = isDarkTheme
                    )
                    WeekdayChipRow(
                        selectedDay = editSchDay,
                        onSelect = { editSchDay = it },
                        isDarkTheme = isDarkTheme
                    )
                    WeekTypeSelector(
                        selectedWeekType = editSchWeekType,
                        onSelect = { editSchWeekType = it },
                        isDarkTheme = isDarkTheme
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = editSchStartWeek.toString(),
                            onValueChange = { v -> v.toIntOrNull()?.let { editSchStartWeek = it.coerceIn(1, 20) } },
                            label = { Text("起始周") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = editSchEndWeek.toString(),
                            onValueChange = { v -> v.toIntOrNull()?.let { editSchEndWeek = it.coerceIn(1, 20) } },
                            label = { Text("结束周") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = editSchTeacher,
                        onValueChange = { editSchTeacher = it },
                        label = { Text("任课教师（可选）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editSchRemark,
                        onValueChange = { editSchRemark = it },
                        label = { Text("备注内容") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val index = allSchedules.indexOf(schedule)
                    if (index != -1) {
                        val sW = minOf(editSchStartWeek, editSchEndWeek)
                        val eW = maxOf(editSchStartWeek, editSchEndWeek)
                        allSchedules[index] = schedule.copy(
                            title = if (editSchTitle.isBlank()) schedule.title else editSchTitle.trim(),
                            time = if (editSchTime.isBlank()) schedule.time else editSchTime.trim(),
                            location = if (editSchLoc.isBlank()) schedule.location else editSchLoc.trim(),
                            type = if (editSchType.isBlank()) schedule.type else editSchType.trim(),
                            remark = editSchRemark.trim(),
                            dayOfWeek = editSchDay,
                            sectionSlot = editSchSlot,
                            startWeek = sW,
                            endWeek = eW,
                            weekType = editSchWeekType,
                            teacher = editSchTeacher.trim()
                        )
                        saveChanges()
                    }
                    selectedScheduleForDetail = null
                }) {
                    Text("保存修改")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        selectedScheduleForDetail = null
                        scheduleToDelete = schedule
                    }) {
                        Text("删除", color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = { selectedScheduleForDetail = null }) {
                        Text("关闭")
                    }
                }
            }
        )
    }

    // 5. 编辑待办弹窗
    selectedTodoForDetail?.let { todo ->
        AlertDialog(
            onDismissRequest = { selectedTodoForDetail = null },
            title = { Text(text = "编辑待办信息", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editTodoContent,
                        onValueChange = { editTodoContent = it },
                        label = { Text("待办内容") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "当前状态：${if (todo.isCompleted) "已完成" else "未完成"}",
                        fontSize = 13.sp,
                        color = palette.descText
                    )
                    OutlinedTextField(
                        value = editTodoRemark,
                        onValueChange = { editTodoRemark = it },
                        label = { Text("备注内容") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val index = todoList.indexOf(todo)
                    if (index != -1) {
                        todoList[index] = todo.copy(
                            content = if (editTodoContent.isBlank()) todo.content else editTodoContent.trim(),
                            remark = editTodoRemark.trim()
                        )
                        saveChanges()
                    }
                    selectedTodoForDetail = null
                }) {
                    Text("保存修改")
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedTodoForDetail = null }) {
                    Text("关闭")
                }
            }
        )
    }

    // 6. 删除确认弹窗
    scheduleToDelete?.let { schedule ->
        AlertDialog(
            onDismissRequest = { scheduleToDelete = null },
            title = { Text("确认删除", fontWeight = FontWeight.Bold) },
            text = { Text("确定要删除“${schedule.title}”吗？删除后无法恢复。") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        allSchedules.remove(schedule)
                        saveChanges()
                        scheduleToDelete = null
                    }
                ) {
                    Text("确认删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { scheduleToDelete = null }) {
                    Text("取消")
                }
            }
        )
    }

    todoToDelete?.let { todo ->
        AlertDialog(
            onDismissRequest = { todoToDelete = null },
            title = { Text("确认删除", fontWeight = FontWeight.Bold) },
            text = { Text("确定要删除待办“${todo.content}”吗？删除后无法恢复。") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        todoList.remove(todo)
                        saveChanges()
                        todoToDelete = null
                    }
                ) {
                    Text("确认删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { todoToDelete = null }) {
                    Text("取消")
                }
            }
        )
    }

    // 7. OPPO 风格「课表设置」弹窗（显示周末、显示非本周课程、当前周/总周数、课程时间设置）
    if (showTimetableSettingsDialog) {
        var expandTimeSettings by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showTimetableSettingsDialog = false },
            title = { Text("课表设置", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 当前周数
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("当前周数", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = palette.titleText)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    if (currentSemesterWeek > 1) {
                                        currentSemesterWeek--
                                        viewingWeek = currentSemesterWeek
                                        sharedPrefs.edit().putInt(KEY_CURRENT_WEEK, currentSemesterWeek).apply()
                                    }
                                },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Default.ChevronLeft, contentDescription = "减一周", tint = palette.titleText)
                            }
                            Text(
                                text = "第 $currentSemesterWeek 周",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.accentBlue,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                            IconButton(
                                onClick = {
                                    if (currentSemesterWeek < totalSemesterWeeks) {
                                        currentSemesterWeek++
                                        viewingWeek = currentSemesterWeek
                                        sharedPrefs.edit().putInt(KEY_CURRENT_WEEK, currentSemesterWeek).apply()
                                    }
                                },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Default.ChevronRight, contentDescription = "加一周", tint = palette.titleText)
                            }
                        }
                    }

                    // 本学期周数
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("本学期周数", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = palette.titleText)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    if (totalSemesterWeeks > 12) {
                                        totalSemesterWeeks--
                                        if (currentSemesterWeek > totalSemesterWeeks) {
                                            currentSemesterWeek = totalSemesterWeeks
                                            sharedPrefs.edit().putInt(KEY_CURRENT_WEEK, currentSemesterWeek).apply()
                                        }
                                        if (viewingWeek > totalSemesterWeeks) viewingWeek = totalSemesterWeeks
                                        sharedPrefs.edit().putInt(KEY_TOTAL_WEEKS, totalSemesterWeeks).apply()
                                    }
                                },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Default.ChevronLeft, contentDescription = "减少总周数", tint = palette.titleText)
                            }
                            Text(
                                text = "$totalSemesterWeeks 周",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.titleText,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                            IconButton(
                                onClick = {
                                    if (totalSemesterWeeks < 25) {
                                        totalSemesterWeeks++
                                        sharedPrefs.edit().putInt(KEY_TOTAL_WEEKS, totalSemesterWeeks).apply()
                                    }
                                },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Default.ChevronRight, contentDescription = "增加总周数", tint = palette.titleText)
                            }
                        }
                    }

                    HorizontalDivider(color = palette.divider.copy(alpha = 0.5f))

                    // 显示周末
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("显示周末", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = palette.titleText)
                            Text("开启后会显示周六、周日的课程", fontSize = 11.sp, color = palette.descText)
                        }
                        Switch(
                            checked = showWeekend,
                            onCheckedChange = {
                                showWeekend = it
                                sharedPrefs.edit().putBoolean(KEY_SHOW_WEEKEND, it).apply()
                            }
                        )
                    }

                    // 显示非本周课程（默认关闭）
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("显示非本周课程", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = palette.titleText)
                            Text("开启后单双周及非本周课程将以灰卡显示", fontSize = 11.sp, color = palette.descText)
                        }
                        Switch(
                            checked = showNonCurrentWeek,
                            onCheckedChange = {
                                showNonCurrentWeek = it
                                sharedPrefs.edit().putBoolean(KEY_SHOW_NON_CURRENT_WEEK, it).apply()
                            }
                        )
                    }

                    HorizontalDivider(color = palette.divider.copy(alpha = 0.5f))

                    // 课程时间设置（可折叠展开）
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { expandTimeSettings = !expandTimeSettings }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("课程时间设置", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = palette.titleText)
                            Text("自定义各大节上下课时间（默认马院作息）", fontSize = 11.sp, color = palette.descText)
                        }
                        Text(
                            text = if (expandTimeSettings) "收起" else "展开",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.accentBlue
                        )
                    }

                    if (expandTimeSettings) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            TIMETABLE_SLOTS.forEach { slot ->
                                val pair = customSlotTimes.getOrElse(slot.slotIndex) {
                                    slot.startTimeHint to slot.endTimeHint
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${slot.sectionLabel}节",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.titleText,
                                        modifier = Modifier.width(38.dp)
                                    )
                                    OutlinedTextField(
                                        value = pair.first,
                                        onValueChange = { v ->
                                            customSlotTimes[slot.slotIndex] = v.take(5) to pair.second
                                            saveSlotTimes()
                                        },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                        label = { Text("开始", fontSize = 10.sp) }
                                    )
                                    OutlinedTextField(
                                        value = pair.second,
                                        onValueChange = { v ->
                                            customSlotTimes[slot.slotIndex] = pair.first to v.take(5)
                                            saveSlotTimes()
                                        },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                        label = { Text("结束", fontSize = 10.sp) }
                                    )
                                }
                            }
                            TextButton(
                                onClick = {
                                    TIMETABLE_SLOTS.forEach { slot ->
                                        customSlotTimes[slot.slotIndex] = slot.startTimeHint to slot.endTimeHint
                                    }
                                    saveSlotTimes()
                                    Toast.makeText(context, "已恢复马院默认作息时间", Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Text("恢复马院默认作息", fontSize = 12.sp, color = palette.accentBlue)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showTimetableSettingsDialog = false }) {
                    Text("完成")
                }
            }
        )
    }
}

@Composable
private fun PeriodDividerRow(label: String, isDarkTheme: Boolean) {
    val palette = AppPalette.of(isDarkTheme)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = 0.6.dp,
            color = palette.divider.copy(alpha = 0.55f)
        )
        Text(
            text = label,
            fontSize = 10.sp,
            color = palette.descText.copy(alpha = 0.8f),
            modifier = Modifier.padding(horizontal = 10.dp)
        )
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = 0.6.dp,
            color = palette.divider.copy(alpha = 0.55f)
        )
    }
}

@Composable
private fun DetailInfoLine(label: String, value: String, labelColor: Color, valueColor: Color) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "$label：",
            fontSize = 13.sp,
            color = labelColor,
            modifier = Modifier.width(48.dp)
        )
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = valueColor,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun WeekTypeSelector(
    selectedWeekType: Int,
    onSelect: (Int) -> Unit,
    isDarkTheme: Boolean
) {
    val palette = AppPalette.of(isDarkTheme)
    val options = listOf(0 to "全周", 1 to "单周", 2 to "双周")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (code, label) ->
            val selected = selectedWeekType == code
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (selected) palette.accentBlue else palette.elevatedBg,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onSelect(code) }
            ) {
                Box(
                    modifier = Modifier.padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (selected) Color.White else palette.secondaryText
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionSlotChipRow(
    selectedSlot: Int,
    onSelect: (Int) -> Unit,
    isDarkTheme: Boolean
) {
    val palette = AppPalette.of(isDarkTheme)
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(TIMETABLE_SLOTS) { slot ->
            val selected = selectedSlot == slot.slotIndex
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (selected) palette.accentBlue else palette.elevatedBg,
                modifier = Modifier
                    .centerFocusScale(isFocused = selected, focusedScale = 1.04f, unfocusedScale = 0.96f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onSelect(slot.slotIndex) }
            ) {
                Text(
                    text = "${slot.sectionLabel}节",
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    color = if (selected) Color.White else palette.secondaryText,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun ScheduleTypeSelector(
    selectedType: String,
    onSelect: (String) -> Unit,
    isDarkTheme: Boolean
) {
    val palette = AppPalette.of(isDarkTheme)
    val types = listOf("课程", "自习", "事务")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        types.forEach { type ->
            val selected = selectedType == type
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (selected) palette.accentBlue else palette.elevatedBg,
                modifier = Modifier
                    .weight(1f)
                    .centerFocusScale(isFocused = selected, focusedScale = 1.03f, unfocusedScale = 0.97f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onSelect(type) }
            ) {
                Box(
                    modifier = Modifier.padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = type,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (selected) Color.White else palette.secondaryText
                    )
                }
            }
        }
    }
}

@Composable
private fun WeekdayChipRow(
    selectedDay: Int,
    onSelect: (Int) -> Unit,
    isDarkTheme: Boolean
) {
    val palette = AppPalette.of(isDarkTheme)
    val days = listOf(1, 2, 3, 4, 5, 6, 7, 0)
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(days) { day ->
            val selected = selectedDay == day
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (selected) palette.accentBlue else palette.elevatedBg,
                modifier = Modifier
                    .centerFocusScale(isFocused = selected, focusedScale = 1.04f, unfocusedScale = 0.96f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onSelect(day) }
            ) {
                Text(
                    text = weekdayLabel(day),
                    fontSize = 12.sp,
                    color = if (selected) Color.White else palette.secondaryText,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}
