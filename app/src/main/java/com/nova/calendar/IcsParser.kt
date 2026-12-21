package com.nova.calendar

import java.io.InputStream
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

data class IcsEvent(
    val uid: String,
    val title: String,
    val startMillis: Long,
    val endMillis: Long?,
    val location: String?,
    val description: String?
)

object IcsParser {

    private data class Property(val params: String, val value: String)

    // NAME;PARAM=x;PARAM="a:b":VALUE
    private val line = Regex("""^([A-Za-z0-9-]+)((?:;(?:"[^"]*"|[^":;])*)*):(.*)$""")
    private val tzid = Regex("""TZID="?([^";]+)""")
    private val escape = Regex("""\\(.)""")
    private val dateTime = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

    fun parse(inputStream: InputStream): List<IcsEvent> {
        // Long lines are folded: a continuation starts with a space or tab
        val text = inputStream.bufferedReader().readText()
            .removePrefix("\uFEFF")
            .replace(Regex("\r?\n[ \t]"), "")

        val events = mutableListOf<IcsEvent>()
        val props = mutableMapOf<String, Property>()
        val open = ArrayDeque<String>()

        for (raw in text.lineSequence()) {
            val match = line.find(raw) ?: continue
            val (rawName, params, value) = match.destructured
            when (val name = rawName.uppercase()) {
                "BEGIN" -> {
                    open.addLast(value.uppercase())
                    if (open.last() == "VEVENT") props.clear()
                }
                "END" -> {
                    if (open.removeLastOrNull() == "VEVENT") toEvent(props)?.let(events::add)
                }
                // Ignore properties of nested blocks such as VALARM
                else -> if (open.lastOrNull() == "VEVENT") props[name] = Property(params, value)
            }
        }
        return events.sortedBy { it.startMillis }
    }

    private fun toEvent(props: Map<String, Property>): IcsEvent? {
        fun text(name: String) = props[name]?.value?.replace(escape) {
            val c = it.groupValues[1]
            if (c == "n" || c == "N") "\n" else c
        }?.takeIf { it.isNotBlank() }

        return IcsEvent(
            uid = text("UID") ?: return null,
            title = text("SUMMARY") ?: "(No title)",
            startMillis = millis(props["DTSTART"]) ?: return null,
            endMillis = millis(props["DTEND"]),
            location = text("LOCATION"),
            description = text("DESCRIPTION")
        )
    }

    private fun millis(property: Property?): Long? {
        val value = property?.value?.trim() ?: return null
        return runCatching {
            // Unknown or missing TZID falls back to the device's time zone
            val zone = if (value.endsWith("Z")) ZoneOffset.UTC else
                tzid.find(property.params)?.let { runCatching { ZoneId.of(it.groupValues[1]) }.getOrNull() }
                    ?: ZoneId.systemDefault()
            val local =
                if (value.length == 8) LocalDate.parse(value, DateTimeFormatter.BASIC_ISO_DATE).atStartOfDay()
                else LocalDateTime.parse(value.removeSuffix("Z"), dateTime)
            local.atZone(zone).toInstant().toEpochMilli()
        }.getOrNull()
    }
}
