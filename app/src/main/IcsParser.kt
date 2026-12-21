package com.nova.calendar

import net.fortuna.ical4j.data.CalendarBuilder
import net.fortuna.ical4j.model.Calendar
import net.fortuna.ical4j.model.Component
import net.fortuna.ical4j.model.component.VEvent
import net.fortuna.ical4j.model.property.Summary
import java.io.InputStream

data class IcsEvent(
    val uid: String,
    val title: String,
    val startMillis: Long,
    val endMillis: Long?,
    val location: String?,
    val description: String?
)

object IcsParser {

    fun parse(inputStream: InputStream): List<IcsEvent> {
        val builder = CalendarBuilder()
        val calendar: Calendar = builder.build(inputStream.bufferedReader())

        val events = mutableListOf<IcsEvent>()

        for (component in calendar.components) {
            if (component.name != Component.VEVENT) continue

            val event = component as VEvent
            val uid = event.uid?.value ?: return@forEach
            val summary = event.getProperty<Summary>(Summary.NAME)?.value ?: "(No title)"
            val start = event.startDate.date.time
            val end = event.endDate?.date?.time
            val location = event.location?.value
            val description = event.description?.value

            events += IcsEvent(
                uid = uid,
                title = summary,
                startMillis = start,
                endMillis = end,
                location = location,
                description = description
            )
        }
        return events
    }
}