package app.zhongjiangme.data

import java.time.DayOfWeek
import java.time.LocalDate

data class IssuePointNext(val issue: String, val date: String)

fun nextDraw(gameId: String, latestIssue: String, latestDate: String): IssuePointNext? {
    if (latestIssue.isBlank() || latestDate.isBlank()) return null
    val days = if (gameId == "dlt") {
        setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.SATURDAY)
    } else {
        setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY, DayOfWeek.SUNDAY)
    }
    val day = runCatching { LocalDate.parse(latestDate) }.getOrNull() ?: return null
    val nextDay = nextDrawDay(day, days)
    return IssuePointNext(nextIssue(latestIssue, nextDay), nextDay.toString())
}

private fun nextDrawDay(from: LocalDate, days: Set<DayOfWeek>): LocalDate {
    var day = from.plusDays(1)
    while (day.dayOfWeek !in days) day = day.plusDays(1)
    return day
}

private fun nextIssue(issue: String, drawDay: LocalDate): String {
    val year = issue.take(4).toIntOrNull() ?: drawDay.year
    val seq = issue.drop(4).toIntOrNull() ?: 0
    val width = (issue.length - 4).coerceAtLeast(3)
    return if (drawDay.year > year) {
        "${drawDay.year}${"1".padStart(width, '0')}"
    } else {
        "$year${(seq + 1).toString().padStart(width, '0')}"
    }
}
