package com.nova.calendar

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.*
import java.time.format.DateTimeFormatter

private val accents = listOf(Color(0xFF8EC5FF), Color(0xFFC4A7FF), Color(0xFFFF9EC4), Color(0xFF7FE7C4), Color(0xFFFFD58E))
private fun accent(e: IcsEvent) = accents[Math.floorMod(e.uid.hashCode(), accents.size)]
private val panel = Color(0xFF121A30).copy(alpha = 0.62f)
private fun local(t: ZonedDateTime) = t.withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()

fun timeLabel(e: IcsEvent): String {
    if (e.allDay) return "All day"
    val f = DateTimeFormatter.ofPattern("HH:mm")
    return local(e.start).format(f) + " – " + local(e.end).format(f)
}

@Composable
fun WeekGrid(
    week: List<LocalDate>, events: Map<LocalDate, List<IcsEvent>>, selected: LocalDate,
    onDay: (LocalDate) -> Unit, onEvent: (IcsEvent) -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 96.dp)
    ) {
        items(week, span = { GridItemSpan(if (it.dayOfWeek == DayOfWeek.SUNDAY) 2 else 1) }) { day ->
            val shape = RoundedCornerShape(22.dp)
            val border = when (day) {
                selected -> Color(0xFF8EC5FF)
                LocalDate.now() -> Color(0xFFC4A7FF)
                else -> Color.White.copy(alpha = 0.08f)
            }
            Column(
                Modifier.fillMaxWidth().heightIn(min = 150.dp).clip(shape).background(panel)
                    .border(1.dp, border, shape).clickable { onDay(day) }.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(day.format(DateTimeFormatter.ofPattern("EEE d")), color = Color.White, fontWeight = FontWeight.Bold)
                val list = events[day].orEmpty()
                if (list.isEmpty()) Text("Free", color = Color.White.copy(alpha = 0.35f), fontSize = 12.sp)
                list.forEach { e ->
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(accent(e).copy(alpha = 0.18f)).clickable { onEvent(e) }.padding(8.dp)
                    ) {
                        Text(e.title, color = Color.White, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(timeLabel(e), color = accent(e), fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun WeekTimeline(
    week: List<LocalDate>, events: Map<LocalDate, List<IcsEvent>>, selected: LocalDate,
    onDay: (LocalDate) -> Unit, onEvent: (IcsEvent) -> Unit
) {
    val hour = 56.dp
    val gutter = 30.dp
    val start = with(LocalDensity.current) { (hour * 7).roundToPx() }
    val scroll = rememberScrollState(start)
    Column(Modifier.fillMaxSize().clip(RoundedCornerShape(22.dp)).background(panel).padding(4.dp)) {
        Row(Modifier.padding(start = gutter)) {
            week.forEach { day ->
                Column(Modifier.weight(1f).clickable { onDay(day) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    val color = if (day == selected) Color(0xFF8EC5FF) else Color.White
                    Text(day.dayOfWeek.name.take(1), color = color, fontSize = 11.sp)
                    Text("${day.dayOfMonth}", color = color, fontWeight = FontWeight.Bold)
                    events[day].orEmpty().filter { it.allDay }.forEach { e ->
                        Text(e.title, Modifier.fillMaxWidth().padding(1.dp).background(accent(e).copy(alpha = 0.35f))
                            .clickable { onEvent(e) }, color = Color.White, fontSize = 9.sp, maxLines = 1)
                    }
                }
            }
        }
        Row(Modifier.weight(1f).verticalScroll(scroll)) {
            Column(Modifier.width(gutter)) {
                repeat(24) { Text("%02d".format(it), Modifier.height(hour), color = Color.White.copy(alpha = 0.5f), fontSize = 10.sp) }
            }
            week.forEach { day ->
                BoxWithConstraints(Modifier.weight(1f).height(hour * 24).border(0.5.dp, Color.White.copy(alpha = 0.06f))) {
                    val midnight = day.atStartOfDay()
                    // Minutes from this day's midnight, clipped to the day
                    val blocks = events[day].orEmpty().filter { !it.allDay }.map { e ->
                        val from = Duration.between(midnight, local(e.start)).toMinutes().coerceIn(0, 1410)
                        val to = Duration.between(midnight, local(e.end)).toMinutes().coerceIn(from + 30, 1440)
                        Triple(e, from, to)
                    }
                    // Overlapping events sit side by side
                    val ends = mutableListOf<Long>()
                    val lanes = blocks.map { (_, from, to) ->
                        val free = ends.indexOfFirst { it <= from }
                        if (free < 0) { ends.add(to); ends.lastIndex } else { ends[free] = to; free }
                    }
                    val laneWidth = maxWidth / ends.size.coerceAtLeast(1)
                    blocks.forEachIndexed { i, (e, from, to) ->
                        Text(
                            e.title,
                            Modifier.offset(x = laneWidth * lanes[i], y = hour * (from / 60f))
                                .width(laneWidth).height(hour * ((to - from) / 60f)).padding(1.dp)
                                .clip(RoundedCornerShape(6.dp)).background(accent(e).copy(alpha = 0.55f))
                                .clickable { onEvent(e) }.padding(2.dp),
                            color = Color.White, fontSize = 9.sp, lineHeight = 11.sp, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
