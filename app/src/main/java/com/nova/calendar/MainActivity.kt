package com.nova.calendar

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.nadeemiqbal.liquidglass.liquidGlass
import io.github.nadeemiqbal.liquidglass.liquidGlassSource
import io.github.nadeemiqbal.liquidglass.rememberLiquidGlassState
import java.text.SimpleDateFormat
import java.util.*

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
    var events by remember { mutableStateOf<List<IcsEvent>>(emptyList()) }

    val contentResolver = LocalContext.current.contentResolver
    val glass = rememberLiquidGlassState()

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            contentResolver.openInputStream(uri)?.use { stream ->
                events = IcsParser.parse(stream)
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        ShootingStarsBackground(Modifier.fillMaxSize().liquidGlassSource(glass))

        Column(
            Modifier
                .fillMaxSize()
                .padding(16.dp)
                .windowInsetsPadding(WindowInsets.systemBars)
        ) {
            // Header card — backdrop blur + liquid glass
            Box(
                Modifier
                    .fillMaxWidth()
                    .liquidGlass(
                        state = glass,
                        blurRadius = 24.dp,
                        shape = RoundedCornerShape(28.dp),
                        tint = Color(0xFF1A2238).copy(alpha = 0.35f)
                    )
                    .padding(20.dp)
            ) {
                Column {
                    Text(
                        "Nova Calendar",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Import an .ics file to populate your cosmos",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Import button
            Button(
                onClick = {
                    picker.launch(arrayOf("text/calendar", "application/octet-stream"))
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF2A3A6A).copy(alpha = 0.6f)
                )
            ) {
                Text("Import .ics file", color = Color.White)
            }

            Spacer(Modifier.height(16.dp))

            // Event list — each card is translucent
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(events) { event ->
                    EventCard(event)
                }
            }
        }
    }
}

@Composable
fun EventCard(event: IcsEvent) {
    val formatter = remember {
        SimpleDateFormat("EEE, MMM d · HH:mm", Locale.getDefault())
    }

    Box(
        Modifier
            .fillMaxWidth()
            .background(
                Brush.horizontalGradient(
                    listOf(
                        Color(0xFF1A2238).copy(alpha = 0.55f),
                        Color(0xFF0B0E1A).copy(alpha = 0.45f)
                    )
                ),
                RoundedCornerShape(22.dp)
            )
            .padding(16.dp)
    ) {
        Column {
            Text(
                event.title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )
            Spacer(Modifier.height(4.dp))
            Text(
                formatter.format(Date(event.startMillis)),
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF8EC5FF).copy(alpha = 0.9f)
            )
            event.location?.let {
                Spacer(Modifier.height(2.dp))
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.65f)
                )
            }
        }
    }
}