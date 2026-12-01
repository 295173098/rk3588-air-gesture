package com.rk3588.airgesture.util

import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object TimeUtils {
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT)

    /** 获取设备当前时区的时分秒，24小时制，例如：09:05:03。 */
    @JvmStatic
    fun getCurrentTime(): String = LocalTime.now().format(timeFormatter)
}
