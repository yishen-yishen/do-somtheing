package com.mdashen.niyaogansha.data

/** Ordered, app-wide quick durations. Stored and submitted as minutes. */
object DurationPresets {
    const val MIN_COUNT = 2
    const val MAX_COUNT = 6
    val defaults: List<Int> = listOf(5, 10, 30, 60)

    fun isValid(minutes: List<Int>): Boolean =
        minutes.size in MIN_COUNT..MAX_COUNT && minutes.all { it in 1..180 }

    fun initialMinutes(minutes: List<Int>): Int = (if (isValid(minutes)) minutes else defaults).first()

    fun label(minutes: Int): String =
        if (minutes > 0 && minutes % 60 == 0) "${minutes / 60}h" else "${minutes}min"

    fun parseDraft(values: List<String>): List<Int>? {
        val minutes = values.map { it.trim().toIntOrNull() ?: return null }
        return minutes.takeIf(::isValid)
    }

    fun decode(stored: String?): List<Int> = stored?.split(',')?.let(::parseDraft) ?: defaults

    fun encode(minutes: List<Int>): String {
        require(isValid(minutes)) { "快捷时长需要 2～6 项，每项 1～180 分钟" }
        return minutes.joinToString(",")
    }
}
