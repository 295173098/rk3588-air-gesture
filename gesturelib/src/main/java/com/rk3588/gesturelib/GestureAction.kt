package com.rk3588.gesturelib

/** 内置动作集合 */
enum class GestureAction(val code: Int, val displayName: String) {
    // 🖐 五指并拢快摆的 4 个方向 (无障碍滑动语义: 朝挥动方向滑动屏幕)
    SWIPE_UP(1, "向上滑动"),
    SWIPE_DOWN(2, "向下滑动"),
    SWIPE_LEFT(3, "向左滑动"),
    SWIPE_RIGHT(4, "向右滑动"),
    // ✌️ 剪刀手
    BACK(5, "返回"),
    // ✊ 锤子 = 确定 (焦点 OK 键)
    CONFIRM(6, "确定"),
    // 挥动手臂默认不执行动作 (只回调, 集成方可 setAction 重映射)
    NONE(0, "无动作"),
    // 静态缩放，由宿主对当前内容执行，不注入系统触控。
    ZOOM_IN(7, "放大"),
    ZOOM_OUT(8, "缩小")
}
