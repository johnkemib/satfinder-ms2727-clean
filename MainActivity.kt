package com.gmscreen.satfinderpro

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

val BgDark = Color(0xFF0A111F)
val PanelDark = Color(0xFF101C30)
val CardBorder = Color(0xFF1E3252)
val NeonGreen = Color(0xFF28E046)
val AccentBlue = Color(0xFF1B7CFF)
val AccentCyan = Color(0xFF00D2FF)
val TextPrimary = Color(0xFFF0F4FA)
val TextMuted = Color(0xFF8CA0BC)

enum class AppSection(val label: String, val icon: ImageVector) {
    SATFINDER("Satellite Finder", Icons.Default.TrackChanges),
    REMOTE("Virtual Remote", Icons.Default.SettingsRemote),
    SCREENCAST("Screencast & Cast", Icons.Default.Cast),
    MEDIA("Media Player", Icons.Default.PlayCircle),
    CHANNELS("Channel & EPG", Icons.Default.Tv),
    MONITOR("Signal Monitor", Icons.Default.BarChart),
    SETTINGS("Settings", Icons.Default.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            GMScreenSatFinderApp()
        }
    }
}

@Composable
fun GMScreenSatFinderApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedSection by remember { mutableStateOf(AppSection.SATFINDER) }
    var stbIp by remember { mutableStateOf("192.168.1.100") }
    var stbPort by remember { mutableStateOf("20000") }
    var isStbConnected by remember { mutableStateOf(false) }
    var isBtConnected by remember { mutableStateOf(false) }
    var liveTvEnabled by remember { mutableStateOf(true) }
    var audioBeepEnabled by remember { mutableStateOf(false) }
    var signalStrength by remember { mutableStateOf(92) }
    var signalQuality by remember { mutableStateOf(87) }
    var selectedSatellite by remember { mutableStateOf("Nilesat 7.0°W") }
    var statusMessage by remember { mutableStateOf("Alignment Success! Dish is correctly aligned.") }
    val stbClient = remember { StbSocketClient() }

    val permissionsToRequest = remember {
        buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
                add(Manifest.permission.BLUETOOTH_SCAN)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.READ_MEDIA_AUDIO)
                add(Manifest.permission.READ_MEDIA_VIDEO)
            } else {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }.toTypedArray()
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {}

    LaunchedEffect(Unit) {
        permLauncher.launch(permissionsToRequest)
    }

    // Audio beep feedback loop when SatFinder beep is ON
    LaunchedEffect(audioBeepEnabled, signalQuality) {
        if (audioBeepEnabled) {
            val toneGen = ToneGenerator(AudioManager.STREAM_ALARM, 75)
            while (audioBeepEnabled) {
                val toneType = if (signalQuality >= 70) ToneGenerator.TONE_PROP_ACK else ToneGenerator.TONE_PROP_BEEP
                toneGen.startTone(toneType, 120)
                val waitMs = (600 - (signalQuality * 4)).coerceIn(150, 600).toLong()
                delay(waitMs)
            }
            toneGen.release()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
    ) {
        // Top Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .background(PanelDark)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.SatelliteAlt, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("G-MScreen SatFinder Pro", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("Satellite Finder & Multi-Screen Media Hub", color = TextMuted, fontSize = 10.sp)
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // Bluetooth Toggle Badge
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isBtConnected) AccentBlue.copy(alpha = 0.25f) else Color(0xFF192842))
                        .border(1.dp, if (isBtConnected) AccentCyan else CardBorder, RoundedCornerShape(8.dp))
                        .clickable {
                            val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                            val btAdapter: BluetoothAdapter? = btManager?.adapter
                            isBtConnected = btAdapter?.isEnabled == true
                            context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Bluetooth, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isBtConnected) "BT Ready" else "Bluetooth", color = TextPrimary, fontSize = 12.sp)
                    }
                }

                // Wi-Fi STB Status
                IconButton(onClick = {
                    scope.launch {
                        stbClient.host = stbIp
                        stbClient.port = stbPort.toIntOrNull() ?: 20000
                        isStbConnected = stbClient.connect()
                        statusMessage = if (isStbConnected) "Connected to STB $stbIp:$stbPort" else "Offline / Compass Mode ($selectedSatellite)"
                    }
                }) {
                    Icon(
                        Icons.Default.Wifi,
                        contentDescription = "Wi-Fi STB",
                        tint = if (isStbConnected) NeonGreen else TextMuted
                    )
                }

                IconButton(onClick = { selectedSection = AppSection.SCREENCAST }) {
                    Icon(Icons.Default.Cast, contentDescription = "Screencast", tint = TextPrimary)
                }
                IconButton(onClick = { selectedSection = AppSection.SETTINGS }) {
                    Icon(Icons.Default.Settings, contentDescription = "Settings", tint = TextPrimary)
                }
            }
        }

        // Main Workspace: Sidebar + Content
        Row(modifier = Modifier.fillMaxSize()) {
            // Left Sidebar
            Column(
                modifier = Modifier
                    .width(126.dp)
                    .fillMaxHeight()
                    .background(PanelDark)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AppSection.entries.forEach { section ->
                    val isSelected = selectedSection == section
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isSelected) Brush.horizontalGradient(listOf(AccentBlue, Color(0xFF0E4B99)))
                                else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                            )
                            .border(
                                width = if (isSelected) 1.dp else 0.dp,
                                color = if (isSelected) AccentCyan else Color.Transparent,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { selectedSection = section }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            section.icon,
                            contentDescription = section.label,
                            tint = if (isSelected) Color.White else TextMuted,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            section.label,
                            color = if (isSelected) Color.White else TextMuted,
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1
                        )
                    }
                }
            }

            // Dynamic Content Pane
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(12.dp)
            ) {
                when (selectedSection) {
                    AppSection.SATFINDER -> SatFinderDashboard(
                        selectedSatellite = selectedSatellite,
                        signalStrength = signalStrength,
                        signalQuality = signalQuality,
                        liveTvEnabled = liveTvEnabled,
                        onToggleLiveTv = { liveTvEnabled = it },
                        audioBeepEnabled = audioBeepEnabled,
                        onToggleBeep = { audioBeepEnabled = !audioBeepEnabled },
                        statusMessage = statusMessage,
                        onScanClick = {
                            signalStrength = (82..96).random()
                            signalQuality = (75..92).random()
                            statusMessage = "Scan complete on $selectedSatellite (11996 H 27500)"
                        },
                        onScreencastClick = { selectedSection = AppSection.SCREENCAST },
                        onBluetoothClick = {
                            context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                        }
                    )
                    AppSection.REMOTE -> VirtualRemoteScreen(onSendKey = { key ->
                        scope.launch { stbClient.sendKeyCommand(key) }
                    })
                    AppSection.SCREENCAST -> ScreencastScreen()
                    AppSection.MEDIA -> LocalMediaPlayerScreen()
                    AppSection.CHANNELS -> ChannelManagerScreen()
                    AppSection.MONITOR -> SignalMonitorScreen(signalStrength, signalQuality, selectedSatellite)
                    AppSection.SETTINGS -> SettingsScreen(
                        stbIp = stbIp,
                        onIpChange = { stbIp = it },
                        stbPort = stbPort,
                        onPortChange = { stbPort = it },
                        selectedSatellite = selectedSatellite,
                        onSatelliteChange = { selectedSatellite = it }
                    )
                }
            }
        }
    }
}

@Composable
fun SatFinderDashboard(
    selectedSatellite: String,
    signalStrength: Int,
    signalQuality: Int,
    liveTvEnabled: Boolean,
    onToggleLiveTv: (Boolean) -> Unit,
    audioBeepEnabled: Boolean,
    onToggleBeep: () -> Unit,
    statusMessage: String,
    onScanClick: () -> Unit,
    onScreencastClick: () -> Unit,
    onBluetoothClick: () -> Unit
) {
    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        // Left Column: Alignment Status, Compass, Dish Metrics, Transponder Bar
        Column(modifier = Modifier.weight(0.45f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0E2B1C))
                    .border(1.dp, NeonGreen, RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = NeonGreen, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("Alignment Success!", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(statusMessage, color = TextMuted, fontSize = 10.sp)
                    }
                }
                Icon(
                    if (audioBeepEnabled) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                    contentDescription = null,
                    tint = if (audioBeepEnabled) NeonGreen else TextMuted,
                    modifier = Modifier.clickable { onToggleBeep() }
                )
            }

            // Compass Dial
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(PanelDark)
                    .border(1.dp, CardBorder, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(160.dp)) {
                    val radius = size.minDimension / 2f
                    val center = Offset(size.width / 2f, size.height / 2f)
                    drawCircle(color = CardBorder, radius = radius, style = Stroke(width = 3f))
                    for (deg in 0 until 360 step 15) {
                        val rad = Math.toRadians(deg.toDouble())
                        val inner = if (deg % 90 == 0) radius - 14f else radius - 8f
                        drawLine(
                            color = if (deg % 90 == 0) AccentCyan else TextMuted,
                            start = Offset(center.x + inner * cos(rad).toFloat(), center.y + inner * sin(rad).toFloat()),
                            end = Offset(center.x + radius * cos(rad).toFloat(), center.y + radius * sin(rad).toFloat()),
                            strokeWidth = if (deg % 90 == 0) 4f else 2f
                        )
                    }
                    // Dish alignment vector arrow (green)
                    val arrowRad = Math.toRadians(-42.0)
                    drawLine(
                        color = NeonGreen,
                        start = center,
                        end = Offset(center.x + (radius - 16f) * cos(arrowRad).toFloat(), center.y + (radius - 16f) * sin(arrowRad).toFloat()),
                        strokeWidth = 8f
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(selectedSatellite, color = NeonGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("N / E / S / W", color = TextMuted, fontSize = 9.sp)
                }
            }

            // Azimuth / Elevation / LNB Skew / Distance Grid
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricBox("Azimuth", "142.4°", Modifier.weight(1f))
                MetricBox("Elevation", "37.6°", Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricBox("LNB Skew", "-7.2°", Modifier.weight(1f))
                MetricBox("Distance", "35,786 km", Modifier.weight(1f))
            }

            // Transponder Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0D1D14))
                    .border(1.dp, NeonGreen.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text("Freq: 11996 MHz | Pol: H | SR: 27500 | FEC: 5/6 | DVB-S2", color = TextPrimary, fontSize = 10.sp)
            }
        }

        // Right Column: Live TV Window (ON/OFF), Signal Bars, Action Buttons
        Column(modifier = Modifier.weight(0.55f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Live TV Window Card
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(PanelDark)
                    .border(1.dp, CardBorder, RoundedCornerShape(12.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Tv, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Live TV: NTV Kenya (STB Stream)", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (liveTvEnabled) "ON" else "OFF", color = if (liveTvEnabled) AccentCyan else TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(6.dp))
                        Switch(checked = liveTvEnabled, onCheckedChange = onToggleLiveTv)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    if (liveTvEnabled) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.LiveTv, contentDescription = null, tint = NeonGreen, modifier = Modifier.size(44.dp))
                            Spacer(Modifier.height(6.dp))
                            Text("Live TV Preview Active", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("Ready for STB RTSP / Sat-to-IP stream URL", color = TextMuted, fontSize = 11.sp)
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.TvOff, contentDescription = null, tint = TextMuted, modifier = Modifier.size(40.dp))
                            Spacer(Modifier.height(4.dp))
                            Text("Live TV Window Turned OFF", color = TextMuted, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Signal Strength & Signal Quality Bars
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SignalBarCard("Signal Strength", signalStrength, NeonGreen, Modifier.weight(1f))
                SignalBarCard("Signal Quality", signalQuality, AccentCyan, Modifier.weight(1f))
            }

            // SNR, BER, Lock
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricBox("SNR", "14.3 dB", Modifier.weight(1f))
                MetricBox("BER", "1.0E-7", Modifier.weight(1f))
                MetricBox("Lock", if (signalQuality > 50) "Yes" else "No", Modifier.weight(1f))
            }

            // Bottom Action Bar
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onScanClick, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)) {
                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Scan", fontSize = 12.sp)
                }
                OutlinedButton(onClick = onToggleBeep, modifier = Modifier.weight(1f)) {
                    Text(if (audioBeepEnabled) "Beep: ON" else "Beep: OFF", color = TextPrimary, fontSize = 11.sp)
                }
                OutlinedButton(onClick = onScreencastClick, modifier = Modifier.weight(1f)) {
                    Text("Cast TV", color = AccentCyan, fontSize = 11.sp)
                }
                OutlinedButton(onClick = onBluetoothClick, modifier = Modifier.weight(1f)) {
                    Text("BT Link", color = TextPrimary, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
fun MetricBox(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(PanelDark)
            .border(1.dp, CardBorder, RoundedCornerShape(8.dp))
            .padding(vertical = 8.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, color = TextMuted, fontSize = 10.sp)
        Text(value, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun SignalBarCard(title: String, percent: Int, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(PanelDark)
            .border(1.dp, CardBorder, RoundedCornerShape(10.dp))
            .padding(10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, color = TextPrimary, fontSize = 11.sp)
            Text("$percent%", color = color, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { percent / 100f },
            modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(6.dp)),
            color = color,
            trackColor = Color(0xFF1A2942)
        )
    }
}

@Composable
fun VirtualRemoteScreen(onSendKey: (String) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(PanelDark).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly
    ) {
        Text("Virtual STB Remote Control", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Button(onClick = { onSendKey("KEY_POWER") }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F))) { Text("POWER") }
            Button(onClick = { onSendKey("KEY_MUTE") }) { Text("MUTE") }
            Button(onClick = { onSendKey("KEY_MENU") }) { Text("MENU") }
            Button(onClick = { onSendKey("KEY_EPG") }) { Text("EPG") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { onSendKey("KEY_LEFT") }) { Text("◀") }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onSendKey("KEY_UP") }) { Text("▲") }
                Button(onClick = { onSendKey("KEY_OK") }, colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)) { Text("OK") }
                Button(onClick = { onSendKey("KEY_DOWN") }) { Text("▼") }
            }
            Button(onClick = { onSendKey("KEY_RIGHT") }) { Text("▶") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            OutlinedButton(onClick = { onSendKey("KEY_VOL_UP") }) { Text("VOL +", color = TextPrimary) }
            OutlinedButton(onClick = { onSendKey("KEY_VOL_DOWN") }) { Text("VOL -", color = TextPrimary) }
            OutlinedButton(onClick = { onSendKey("KEY_CH_UP") }) { Text("CH +", color = TextPrimary) }
            OutlinedButton(onClick = { onSendKey("KEY_CH_DOWN") }) { Text("CH -", color = TextPrimary) }
        }
    }
}

@Composable
fun ScreencastScreen() {
    val context = LocalContext.current
    Column(
        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(PanelDark).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Default.CastConnected, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(64.dp))
        Spacer(Modifier.height(12.dp))
        Text("Screencast & DLNA Mirroring", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text("Cast your phone screen, videos, or MP3s wirelessly to your Smart TV or STB.", color = TextMuted, fontSize = 12.sp)
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = { context.startActivity(Intent(Settings.ACTION_CAST_SETTINGS)) },
            colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
        ) {
            Text("Open Wireless Display / Cast Settings")
        }
    }
}

@Composable
fun LocalMediaPlayerScreen() {
    val context = LocalContext.current
    var showVideos by remember { mutableStateOf(false) }
    var audioList by remember { mutableStateOf<List<LocalMediaItem>>(emptyList()) }
    var videoList by remember { mutableStateOf<List<LocalMediaItem>>(emptyList()) }
    var activeUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(Unit) {
        audioList = LocalMediaRepository.loadAudioFiles(context)
        videoList = LocalMediaRepository.loadVideoFiles(context)
    }

    val exoPlayer = remember { ExoPlayer.Builder(context).build() }
    DisposableEffect(Unit) {
        onDispose { exoPlayer.release() }
    }

    LaunchedEffect(activeUri) {
        activeUri?.let {
            exoPlayer.setMediaItem(MediaItem.fromUri(it))
            exoPlayer.prepare()
            exoPlayer.play()
        }
    }

    Column(modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(PanelDark).padding(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Local Media Folders", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            FilterChip(selected = !showVideos, onClick = { showVideos = false }, label = { Text("MP3 Audio (${audioList.size})") })
            FilterChip(selected = showVideos, onClick = { showVideos = true }, label = { Text("Videos (${videoList.size})") })
        }

        if (activeUri != null) {
            AndroidView(
                factory = { ctx -> PlayerView(ctx).apply { player = exoPlayer } },
                modifier = Modifier.fillMaxWidth().height(160.dp).padding(vertical = 8.dp)
            )
        }

        val itemsList = if (showVideos) videoList else audioList
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(itemsList) { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF16253E))
                        .clickable { activeUri = item.uri }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(if (item.isVideo) Icons.Default.VideoFile else Icons.Default.AudioFile, contentDescription = null, tint = AccentCyan)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(item.title, color = TextPrimary, fontSize = 13.sp, maxLines = 1)
                        Text("Folder: ${item.folderName}", color = TextMuted, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun ChannelManagerScreen() {
    val sampleChannels = listOf(
        "001  NTV Kenya (HD)" to "11996 H 27500",
        "002  KTN Home" to "11996 H 27500",
        "003  Citizen TV" to "11862 H 27500",
        "004  MBC 2 (Nilesat)" to "11938 V 27500",
        "005  MBC Action" to "11938 V 27500"
    )
    Column(modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(PanelDark).padding(14.dp)) {
        Text("Channel Manager & EPG", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(sampleChannels) { (name, tp) ->
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF16253E)).padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(name, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text(tp, color = AccentCyan, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
fun SignalMonitorScreen(strength: Int, quality: Int, satellite: String) {
    Column(
        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(PanelDark).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Live Signal Monitor — $satellite", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        SignalBarCard("Signal Strength", strength, NeonGreen)
        SignalBarCard("Signal Quality", quality, AccentCyan)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricBox("SNR", "14.3 dB", Modifier.weight(1f))
            MetricBox("BER", "1.0E-7", Modifier.weight(1f))
            MetricBox("Transponder", "11996 H 27500", Modifier.weight(1f))
        }
    }
}

@Composable
fun SettingsScreen(
    stbIp: String,
    onIpChange: (String) -> Unit,
    stbPort: String,
    onPortChange: (String) -> Unit,
    selectedSatellite: String,
    onSatelliteChange: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(PanelDark).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("STB & Satellite Settings", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(value = stbIp, onValueChange = onIpChange, label = { Text("STB IP Address") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = stbPort, onValueChange = onPortChange, label = { Text("STB TCP Port (default 20000)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = selectedSatellite, onValueChange = onSatelliteChange, label = { Text("Target Satellite") }, modifier = Modifier.fillMaxWidth())
    }
}
