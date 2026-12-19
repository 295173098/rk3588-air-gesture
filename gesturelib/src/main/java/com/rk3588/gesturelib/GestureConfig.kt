package com.rk3588.gesturelib

import android.content.Context
import android.content.SharedPreferences

/**
 * 全局配置（SharedPreferences 持久化）
 */
object GestureConfig {
    private lateinit var sp: SharedPreferences

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("gesture_cfg", Context.MODE_PRIVATE)
    }

    /** 本应用重启后以注入常量为准，防止历史缓存掩盖 AppConfig 的修改。 */
    internal fun applyTuning(tuning: GestureTuning) {
        sp.edit()
            .putFloat("swipe_threshold", tuning.stateMachine.swipeThreshold)
            .putInt("confirm_frames", tuning.stateMachine.confirmFrames)
            .putInt("cooldown_ms", tuning.stateMachine.cooldownMs)
            .putInt("action_gap_ms", tuning.stateMachine.actionGapMs)
            .apply()
    }

    private fun key(name: String) = name

    fun get(name: String, def: Boolean) = sp.getBoolean(key(name), def)
    fun set(name: String, v: Boolean) = sp.edit().putBoolean(key(name), v).apply()
    fun get(name: String, def: Int) = sp.getInt(key(name), def)
    fun set(name: String, v: Int) = sp.edit().putInt(key(name), v).apply()
    fun get(name: String, def: Float) = sp.getFloat(key(name), def)
    fun set(name: String, v: Float) = sp.edit().putFloat(key(name), v).apply()
    fun get(name: String, def: String) = sp.getString(key(name), def) ?: def
    fun set(name: String, v: String) = sp.edit().putString(key(name), v).apply()

    // ---- 开关 ----
    var useFrontCamera: Boolean
        get() = get("use_front_cam", false)
        set(v) = set("use_front_cam", v)

    var showHud: Boolean
        get() = get("show_hud", true)
        set(v) = set("show_hud", v)

    /** 水平翻转推理帧（与预览同步）。默认关: 相机原始画面即为正向 */
    var flipH: Boolean
        get() = get("flip_h_v2", false)
        set(v) = set("flip_h_v2", v)

    var rootFallback: Boolean
        get() = get("root_fallback", true)
        set(v) = set("root_fallback", v)

    var bootStart: Boolean
        get() = get("boot_start", false)
        set(v) = set("boot_start", v)

    // ---- 手势开关 ----
    /** 🖐 五指并拢快摆 = 4 方向滑动 */
    var enableSwipe: Boolean
        get() = get("en_swipe", true); set(v) = set("en_swipe", v)

    /** ✌️ 剪刀手 = 返回 */
    var enableVictory: Boolean
        get() = get("en_victory", true); set(v) = set("en_victory", v)

    /** ✊ 锤子 = 确定 */
    var enableFist: Boolean
        get() = get("en_fist", true); set(v) = set("en_fist", v)

    /** 👋 挥动手臂 (五指并拢下, 默认只回调不动作) */
    var enableWave: Boolean
        get() = get("en_wave", true); set(v) = set("en_wave", v)

    /** ✋ 五指张开 (静态姿势, 只回调) */
    var enablePalm: Boolean
        get() = get("en_palm", true); set(v) = set("en_palm", v)

    /** 🖐 五指并拢 (挥动检测的载体姿势) */
    var enableFlat: Boolean
        get() = get("en_flat", true); set(v) = set("en_flat", v)

    // ---- 灵敏度/阈值 ----
    /** 滑动触发位移阈值 (归一化画面比例) 0.10~0.35, 越小越灵敏。
     *  滑动在五指并拢姿势下检测;
     *  0.16 时中等幅度的左右挥动够不到阈值被记成挥手, 真机调到 0.12 */
    var swipeThreshold: Float
        get() = get("swipe_threshold", GestureRuntime.tuning.stateMachine.swipeThreshold)
        set(v) = set("swipe_threshold", v)

    /** 手势确认所需连续帧数 1~8 */
    var confirmFrames: Int
        get() = get("confirm_frames", GestureRuntime.tuning.stateMachine.confirmFrames)
        set(v) = set("confirm_frames", v)

    /** 普通动作冷却 ms */
    var cooldownMs: Int
        get() = get("cooldown_ms", GestureRuntime.tuning.stateMachine.cooldownMs)
        set(v) = set("cooldown_ms", v)

    /** 全局动作间隔: 任一动作触发后, 间隔内不再识别下一个动作。
     *  真机实测 3000 会把连做的手势成片吞掉 (WAVE WAIT 刷屏), 降到 1000;
     *  同类动作防连发由各动作自身冷却 (cooldownMs/waveCooldownMs) 负责 */
    var actionGapMs: Int
        get() = get("action_gap_ms", GestureRuntime.tuning.stateMachine.actionGapMs)
        set(v) = set("action_gap_ms", v)

    // ---- 手势动作启用 (按手势 id, 持久化) ----

    fun setEnabled(gesture: Int, enabled: Boolean) {
        val key = when (gesture) {
            GestureId.PALM -> "en_palm"
            GestureId.FIST -> "en_fist"
            GestureId.VICTORY -> "en_victory"
            GestureId.WAVE -> "en_wave"
            GestureId.FLAT -> "en_flat"
            GestureId.ZOOM_IN -> "en_zoom_in"
            GestureId.ZOOM_OUT -> "en_zoom_out"
            else -> return
        }
        set(key, enabled)
    }

    fun isEnabled(gesture: Int): Boolean = when (gesture) {
        GestureId.PALM -> enablePalm
        GestureId.FIST -> enableFist
        GestureId.VICTORY -> enableVictory
        GestureId.WAVE -> enableWave
        GestureId.FLAT -> enableFlat
        GestureId.ZOOM_IN -> get("en_zoom_in", true)
        GestureId.ZOOM_OUT -> get("en_zoom_out", true)
        else -> true
    }
}
