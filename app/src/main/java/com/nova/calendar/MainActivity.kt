package com.nova.calendar

import android.app.TimePickerDialog
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.nadeemiqbal.liquidglass.liquidGlass
import io.github.nadeemiqbal.liquidglass.liquidGlassSource
import io.github.nadeemiqbal.liquidglass.rememberLiquidGlassState
import java.io.File
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.UUID

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge() // Android 17 enforces edge-to-edge

        setContent {
            NovaCalendarTheme {
                NovaCalendarScreen()
            }
        }
    }
}

@Composable
fun NovaCalendarTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFF8EC5FF),
            background = Color(0xFF05060F),
            surface = Color(0xFF0B0E1A)
        ),
        content = content
    )
}

@Composable
fun NovaCalendarScreen() {
    val context = LocalContext.current
    val imported = remember { File(context.filesDir, "imported.ics") }
    val own = remember { File(context.filesDir, "tasks.ics") }
    fun read(file: File) = if (file.exists()) IcsParser.parse(file.readText()) else emptyList()
    var version by remember { mutableIntStateOf(0) }
    val events = remember(version) { read(imported) + read(own) }

    val today = LocalDate.now()
    var selected by remember { mutableStateOf(today) }
    var timeline by remember { mutableStateOf(false) }
    var opened by remember { mutableStateOf<IcsEvent?>(null) }
    var adding by remember { mutableStateOf(false) }
    val monday = selected.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val week = (0L..6L).map { monday.plusDays(it) }
    val byDay = remember(events, monday) { week.associateWith { IcsParser.on(events, it) } }
    val glass = rememberLiquidGlassState()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull()
        val found = text?.let { IcsParser.parse(it) }.orEmpty()
        if (text != null && found.isNotEmpty()) {
            imported.writeText(text)
            version++
        }
        Toast.makeText(context, if (found.isEmpty()) "No events found" else "Imported ${found.size} events", Toast.LENGTH_SHORT).show()
    }

    Box(Modifier.fillMaxSize()) {
        ShootingStarsBackground(Modifier.fillMaxSize().liquidGlassSource(glass))
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Column(
                Modifier.fillMaxWidth()
                    .liquidGlass(state = glass, shape = RoundedCornerShape(28.dp), blurRadius = 24.dp,
                        tint = Color(0xFF1A2238).copy(alpha = 0.35f))
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(selected.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
                            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color.White)
                        val total = byDay.values.sumOf { it.size }
                        Text("$total this week", color = Color.White.copy(alpha = 0.65f))
                    }
                    TextButton(onClick = { picker.launch(arrayOf("text/calendar", "application/octet-stream")) }) { Text("Import") }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { selected = selected.minusWeeks(1) }) { Text("‹") }
                    TextButton(onClick = { selected = today }) { Text("Today") }
                    TextButton(onClick = { selected = selected.plusWeeks(1) }) { Text("›") }
                    Spacer(Modifier.weight(1f))
                    FilterChip(selected = timeline, onClick = { timeline = !timeline }, label = { Text("Timeline") })
                }
            }
            Spacer(Modifier.height(10.dp))
            var drag by remember { mutableFloatStateOf(0f) }
            Box(
                Modifier.weight(1f).pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { drag = 0f },
                        onDragEnd = {
                            if (drag > 120) selected = selected.minusWeeks(1)
                            if (drag < -120) selected = selected.plusWeeks(1)
                        }
                    ) { _, amount -> drag += amount }
                }
            ) {
                if (timeline) WeekTimeline(week, byDay, selected, { selected = it }, { opened = it })
                else WeekGrid(week, byDay, selected, { selected = it }, { opened = it })
            }
        }
        FloatingActionButton(
            onClick = { adding = true },
            modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(20.dp)
        ) { Text("+", style = MaterialTheme.typography.headlineMedium) }
    }

    opened?.let { event ->
        val mine = event.uid.startsWith("nova-")
        AlertDialog(
            onDismissRequest = { opened = null },
            title = { Text(event.title) },
            text = {
                Text(listOfNotNull(
                    event.start.format(DateTimeFormatter.ofPattern("EEEE d MMMM")), timeLabel(event),
                    event.location, event.description
                ).joinToString("\n"))
            },
            confirmButton = { TextButton(onClick = { opened = null }) { Text("Close") } },
            dismissButton = {
                if (mine) TextButton(onClick = {
                    val blocks = own.readText().split("END:VEVENT\n").filter { it.isNotBlank() && "UID:${event.uid}\n" !in it }
                    own.writeText(blocks.joinToString("") { it + "END:VEVENT\n" })
                    version++
                    opened = null
                }) { Text("Delete") }
            }
        )
    }

    if (adding) {
        var title by remember { mutableStateOf("") }
        var time by remember { mutableStateOf(LocalTime.of(9, 0)) }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("New task · " + selected.format(DateTimeFormatter.ofPattern("EEE d MMM"))) },
            text = {
                Column {
                    OutlinedTextField(title, { title = it }, label = { Text("Task") }, singleLine = true)
                    TextButton(onClick = {
                        TimePickerDialog(context, { _, h, m -> time = LocalTime.of(h, m) }, time.hour, time.minute, true).show()
                    }) { Text("Time: $time") }
                }
            },
            confirmButton = {
                TextButton(enabled = title.isNotBlank(), onClick = {
                    val start = selected.atTime(time).format(DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss"))
                    val safe = title.trim().replace("\\", "\\\\")
                    own.appendText("BEGIN:VEVENT\nUID:nova-${UUID.randomUUID()}\nSUMMARY:$safe\nDTSTART:$start\nEND:VEVENT\n")
                    version++
                    adding = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Cancel") } }
        )
    }
}
