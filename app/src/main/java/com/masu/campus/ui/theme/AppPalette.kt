package com.masu.campus.ui.theme

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * 界面视觉风格：极简（原版新拟态留白纯文字）与经典（图标徽章与渐变层次）。
 */
enum class AppUiStyle(val key: String, val label: String, val subtitle: String) {
    MINIMAL("minimal", "极简", "原版新拟态留白，纯粹顺滑"),
    CLASSIC("classic", "经典", "图标徽章与渐变主卡，信息丰富");

    companion object {
        fun fromKey(key: String?): AppUiStyle =
            entries.firstOrNull { it.key == key } ?: MINIMAL
    }
}

/**
 * 马院汇统一视觉色板，集中管理浅色与深色模式下的界面令牌。
 */
@Immutable
data class MasuColors(
    val containerBg: Color,
    val cardBg: Color,
    val elevatedBg: Color,
    val topBarBg: Color,
    val navBarBg: Color,
    val titleText: Color,
    val secondaryText: Color,
    val descText: Color,
    val divider: Color,
    val cardBorder: Color,
    val neuLightShadow: Color,
    val neuDarkShadow: Color,
    val accentBlue: Color = Color(0xFF3B82F6),
    val accentDeepBlue: Color = Color(0xFF2563EB),
    val accentGreen: Color = Color(0xFF10B981),
    val accentSuccess: Color = Color(0xFF4CAF50),
    val accentOrange: Color = Color(0xFFF59E0B),
    val accentRed: Color = Color(0xFFE53E3E),
    val accentPurple: Color = Color(0xFF8B5CF6),
    val accentTeal: Color = Color(0xFF0EA5E9)
)

object AppPalette {
    val Light = MasuColors(
        containerBg = Color(0xFFE4EBF5),
        cardBg = Color(0xFFEEF2F8),
        elevatedBg = Color(0xFFF6F9FC),
        topBarBg = Color(0xFFEEF2F8),
        navBarBg = Color(0xFFEEF2F8),
        titleText = Color(0xFF2D3748),
        secondaryText = Color(0xFF4A5568),
        descText = Color(0xFF718096),
        divider = Color(0xFFD2D6DC),
        cardBorder = Color(0xFFFFFFFF),
        neuLightShadow = Color(0xFFFFFFFF).copy(alpha = 0.88f),
        neuDarkShadow = Color(0xFFBCC8DA).copy(alpha = 0.65f)
    )

    val Dark = MasuColors(
        containerBg = Color(0xFF121212),
        cardBg = Color(0xFF1E1E1E),
        elevatedBg = Color(0xFF262626),
        topBarBg = Color(0xFF1F1F1F),
        navBarBg = Color(0xFF1F1F1F),
        titleText = Color.White,
        secondaryText = Color(0xFFE2E8F0),
        descText = Color(0xFF9E9E9E),
        divider = Color(0xFF2C2C2C),
        cardBorder = Color(0xFF2D2D2D),
        neuLightShadow = Color(0xFF2C2C2C).copy(alpha = 0.55f),
        neuDarkShadow = Color(0xFF060606).copy(alpha = 0.85f)
    )

    fun of(isDarkTheme: Boolean): MasuColors = if (isDarkTheme) Dark else Light
}

/**
 * 深色模式与界面风格偏好持久化工具，保证主页面与各独立 Activity 状态一致。
 */
object ThemePrefs {
    private const val PREF_NAME = "masu_user_prefs"
    private const val KEY_DARK_THEME = "is_dark_theme"
    private const val KEY_UI_STYLE = "ui_style"

    fun load(context: Context, systemDark: Boolean): Boolean {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return if (prefs.contains(KEY_DARK_THEME)) {
            prefs.getBoolean(KEY_DARK_THEME, systemDark)
        } else {
            systemDark
        }
    }

    fun save(context: Context, isDark: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DARK_THEME, isDark)
            .apply()
    }

    fun loadUiStyle(context: Context): AppUiStyle {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return AppUiStyle.fromKey(prefs.getString(KEY_UI_STYLE, AppUiStyle.MINIMAL.key))
    }

    fun saveUiStyle(context: Context, style: AppUiStyle) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_UI_STYLE, style.key)
            .apply()
    }

    fun resolveForActivity(activity: Activity, systemDark: Boolean): Boolean {
        return if (activity.intent.hasExtra("isDarkTheme")) {
            activity.intent.getBooleanExtra("isDarkTheme", systemDark)
        } else {
            load(activity, systemDark)
        }
    }
}
