package com.zenkit.flashlight.domain

/** 定时关闭的可选时长；[OFF] 表示不启用定时。 */
enum class AutoOffTimer(val minutes: Int) {
    OFF(0),
    FIVE(5),
    FIFTEEN(15),
    THIRTY(30),
    ;

    val totalSeconds: Int get() = minutes * 60
}
