package com.nova.calendar

import java.time.*
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

data class IcsEvent(
    val uid: String, val title: String,
    val start: ZonedDateTime, val end: ZonedDateTime, val allDay: Boolean,
    val location: String?, val description: String?,
    val rrule: Map<String, String> = emptyMap(),
    val skipped: Set<Instant> = emptySet()
)

object IcsParser {
    private val line = Regex("""^([A-Za-z0-9-]+)((?:;(?:"[^"]*"|[^":;])*)*):(.*)$""")
    private val tzid = Regex("""TZID="?([^";]+)""")
    private val escape = Regex("""\\(.)""")
    private val stamp = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

    fun parse(source: String): List<IcsEvent> {
        val events = mutableListOf<IcsEvent>()
        val moved = mutableMapOf<String, MutableSet<Instant>>()
        val props = mutableMapOf<String, Pair<String, String>>()
        val skipped = mutableSetOf<Instant>()
        val open = ArrayDeque<String>()
        for (raw in source.removePrefix("\uFEFF").replace(Regex("\r?\n[ \t]"), "").lineSequence()) {
            val (rawName, params, value) = line.find(raw)?.destructured ?: continue
            val name = rawName.uppercase()
            if (name == "BEGIN") {
                open.addLast(value.uppercase())
                if (open.last() == "VEVENT") { props.clear(); skipped.clear() }
            } else if (name == "END") {
                if (open.removeLastOrNull() != "VEVENT") continue
                val event = toEvent(props) ?: continue
                events += event.copy(skipped = skipped.toSet())
                props["RECURRENCE-ID"]?.let { time(it.first, it.second) }
                    ?.let { moved.getOrPut(event.uid) { mutableSetOf() }.add(it.toInstant()) }
            } else if (open.lastOrNull() == "VEVENT") {
                if (name == "EXDATE") value.split(",").forEach { v -> time(params, v)?.let { skipped += it.toInstant() } }
                else props[name] = params to value
            }
        }
        return events.map { if (it.rrule.isEmpty()) it else it.copy(skipped = it.skipped + moved[it.uid].orEmpty()) }
    }

    private fun toEvent(props: Map<String, Pair<String, String>>): IcsEvent? {
        if (props["STATUS"]?.second == "CANCELLED") return null
        fun text(name: String) = props[name]?.second?.replace(escape) {
            val c = it.groupValues[1]
            if (c.equals("n", true)) "\n" else c
        }?.takeIf { it.isNotBlank() }
        val dtStart = props["DTSTART"] ?: return null
        val start = time(dtStart.first, dtStart.second) ?: return null
        val allDay = dtStart.second.trim().length == 8
        val end = props["DTEND"]?.let { time(it.first, it.second) }
            ?: if (allDay) start.plusDays(1) else start.plusHours(1)
        val rule = props["RRULE"]?.second?.split(";")?.associate { it.substringBefore("=") to it.substringAfter("=") }
        return IcsEvent(
            text("UID") ?: return null, text("SUMMARY") ?: "(No title)", start, end, allDay,
            text("LOCATION"), text("DESCRIPTION"), rule.orEmpty()
        )
    }

    private fun time(params: String, raw: String): ZonedDateTime? = runCatching {
        val value = raw.trim()
        val zone = if (value.endsWith("Z")) ZoneOffset.UTC else
            tzid.find(params)?.let { runCatching { ZoneId.of(it.groupValues[1]) }.getOrNull() } ?: ZoneId.systemDefault()
        if (value.length == 8) LocalDate.parse(value, DateTimeFormatter.BASIC_ISO_DATE).atStartOfDay(zone)
        else LocalDateTime.parse(value.removeSuffix("Z"), stamp).atZone(zone)
    }.getOrNull()

    /** All events, including repeats, that touch [day] in the device's time zone. */
    fun on(events: List<IcsEvent>, day: LocalDate): List<IcsEvent> {
        val from = day.atStartOfDay(ZoneId.systemDefault()).toInstant()
        val to = day.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant()
        return events.flatMap { occurrences(it, day) }.filter {
            it.start.toInstant() < to && (it.end.toInstant() > from || it.start.toInstant() >= from)
        }.sortedWith(compareBy({ !it.allDay }, { it.start.toInstant() }))
    }

    private fun occurrences(e: IcsEvent, day: LocalDate): List<IcsEvent> {
        if (e.rrule.isEmpty()) return listOf(e)
        val first = e.start.toLocalDate()
        val length = Duration.between(e.start, e.end)
        val span = length.toDays() + 2
        val until = e.rrule["UNTIL"]?.take(8)?.let { LocalDate.parse(it, DateTimeFormatter.BASIC_ISO_DATE) }
        val limit = e.rrule["COUNT"]?.toIntOrNull() ?: Int.MAX_VALUE
        var date = first
        var count = 0
        val result = mutableListOf<IcsEvent>()
        while (date <= day.plusDays(1) && count < limit && (until == null || date <= until)) {
            if (matches(e.rrule, first, date)) {
                count++
                val start = ZonedDateTime.of(date, e.start.toLocalTime(), e.start.zone)
                if (date >= day.minusDays(span) && start.toInstant() !in e.skipped)
                    result += e.copy(start = start, end = start.plus(length))
            }
            date = date.plusDays(1)
        }
        return result
    }

    private fun matches(rule: Map<String, String>, first: LocalDate, date: LocalDate): Boolean {
        val every = rule["INTERVAL"]?.toLongOrNull() ?: 1
        val byDay = rule["BYDAY"]?.split(",")
        val code = date.dayOfWeek.name.take(2)
        fun monday(d: LocalDate) = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        fun months() = (date.year - first.year) * 12L + date.monthValue - first.monthValue
        return when (rule["FREQ"]) {
            "DAILY" -> ChronoUnit.DAYS.between(first, date) % every == 0L && (byDay == null || code in byDay)
            "WEEKLY" -> ChronoUnit.WEEKS.between(monday(first), monday(date)) % every == 0L &&
                (byDay?.contains(code) ?: (date.dayOfWeek == first.dayOfWeek))
            "MONTHLY" -> months() % every == 0L && (byDay?.any {
                val n = it.dropLast(2).toIntOrNull()
                it.takeLast(2) == code && (n == null || n == (date.dayOfMonth - 1) / 7 + 1 ||
                    n == -((date.lengthOfMonth() - date.dayOfMonth) / 7 + 1))
            } ?: (date.dayOfMonth == first.dayOfMonth))
            "YEARLY" -> months() % (12 * every) == 0L && date.dayOfMonth == first.dayOfMonth
            else -> date == first
        }
    }
}
