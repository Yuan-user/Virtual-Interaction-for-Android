package com.yuan.kongqidanmu

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    private const val NAME = "danmu_prefs"
    private const val KEY_TEXTS = "texts"
    private const val KEY_SIZE = "size"
    private const val KEY_SPEED = "speed"
    private const val KEY_ALPHA = "alpha"
    private const val KEY_CUR = "current_text"
    private const val KEY_TRACKS = "tracks"
    private const val KEY_DENSITY = "density"
    private const val KEY_THEME = "theme"

    val PRESET_TEXTS = listOf(
        "哈哈哈哈哈哈",
        "主播好可爱！",
        "前排围观",
        "66666666",
        "来了来了",
        "这个我也想学",
        "主播今天状态不错啊",
        "草",
        "这是啥操作",
        "？？？",
        "有点东西",
        "原来如此",
        "已关注",
        "笑死我了",
        "再来一次",
        "主播别慌",
        "好家伙",
        "这波不亏",
        "学到了学到了",
        "晚安"
    )

    private fun sp(context: Context): SharedPreferences =
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun readTexts(context: Context): MutableList<String> {
        val raw = sp(context).getString(KEY_TEXTS, null)
        if (raw.isNullOrEmpty()) return PRESET_TEXTS.toMutableList()
        return raw.split("\n").filter { it.isNotBlank() }.toMutableList()
    }

    fun saveTexts(context: Context, texts: List<String>) {
        sp(context).edit().putString(KEY_TEXTS, texts.joinToString("\n")).apply()
    }

    fun size(context: Context): Float = sp(context).getInt(KEY_SIZE, 16).toFloat()
    fun saveSize(context: Context, value: Float) {
        sp(context).edit().putInt(KEY_SIZE, value.toInt()).apply()
    }

    fun speed(context: Context): Float = sp(context).getInt(KEY_SPEED, 120).toFloat()
    fun saveSpeed(context: Context, value: Float) {
        sp(context).edit().putInt(KEY_SPEED, value.toInt()).apply()
    }

    fun alpha(context: Context): Float = sp(context).getInt(KEY_ALPHA, 100) / 100f
    fun saveAlpha(context: Context, value: Float) {
        sp(context).edit().putInt(KEY_ALPHA, (value * 100).toInt()).apply()
    }

    fun tracks(context: Context): Int = sp(context).getInt(KEY_TRACKS, 6)
    fun saveTracks(context: Context, value: Int) {
        sp(context).edit().putInt(KEY_TRACKS, value).apply()
    }

    fun density(context: Context): Int = sp(context).getInt(KEY_DENSITY, 50)
    fun saveDensity(context: Context, value: Int) {
        sp(context).edit().putInt(KEY_DENSITY, value).apply()
    }

    /** 0 = 跟随系统, 1 = 深色, 2 = 浅色 */
    fun themeMode(context: Context): Int = sp(context).getInt(KEY_THEME, 0)
    fun saveThemeMode(context: Context, value: Int) {
        sp(context).edit().putInt(KEY_THEME, value).apply()
    }

    fun currentText(context: Context): String = sp(context).getString(KEY_CUR, "") ?: ""
    fun saveCurrentText(context: Context, value: String) {
        sp(context).edit().putString(KEY_CUR, value).apply()
    }
}
