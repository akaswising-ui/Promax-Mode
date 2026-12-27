package com.promax.mode.ui
import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.promax.mode.data.GameSessionEntity
import com.promax.mode.data.GlobalGameSettings
import com.promax.mode.model.GameProfile
import java.text.DateFormat
import java.util.Date
import com.promax.mode.data.ProfileStore
import com.promax.mode.model.BoosterMode
import com.promax.mode.model.GameInfo
import com.promax.mode.system.BoosterEngine
import com.promax.mode.system.GameCatalog
import com.promax.mode.system.GameLauncher
import com.promax.mode.system.TelemetryReader
import com.promax.mode.voice.VoiceEffectEngine
import com.promax.mode.voice.VoicePreset

private enum class HomeTab(val title: String, val glyph: String) {
    GAMES("Games", "▦"), PROFILES("Profiles", "◈"), VITALS("Vitals", "⌁"), VOICE("Voice", "♫"), ACCESS("Access", "⚙")
}

@Composable
fun GameSpaceScreen(activity: ComponentActivity) {
    val context = LocalContext.current
    val store = remember { ProfileStore(context) }
    val viewModel: GameSpaceViewModel = hiltViewModel()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val sessions by viewModel.recentSessions.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf(HomeTab.GAMES) }
    var apps by remember { mutableStateOf(GameCatalog.load(context)) }
    var snapshot by remember { mutableStateOf(TelemetryReader.read(context)) }
    var latency by remember { mutableStateOf<Long?>(null) }
    var selectedPreset by remember { mutableStateOf(VoicePreset.NATURAL) }
    var voiceRunning by remember { mutableStateOf(false) }
    var permissionRefresh by remember { mutableStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val voiceEngine = remember { VoiceEffectEngine(context) }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) runCatching { voiceEngine.start(selectedPreset); voiceRunning = true }
            .onFailure { Toast.makeText(context, it.message ?: "Microphone unavailable.", Toast.LENGTH_LONG).show() }
        else Toast.makeText(context, "Microphone permission was not granted.", Toast.LENGTH_SHORT).show()
    }
    val notificationsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    DisposableEffect(Unit) { onDispose { voiceEngine.stop() } }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionRefresh += 1
                snapshot = TelemetryReader.read(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun refresh() {
        snapshot = TelemetryReader.read(context)
        apps = GameCatalog.load(context)
        Thread {
            val result = TelemetryReader.measureTcpLatencyMs()
            activity.runOnUiThread { latency = result }
        }.start()
    }

    val tracked = apps.filter { it.looksLikeGame || store.isTracked(it.packageName) }
    val candidates = apps.filterNot { it.looksLikeGame || store.isTracked(it.packageName) }.take(30)

    fun launchGame(game: GameInfo) {
        val profile = profiles[game.packageName]
            ?: store.getProfile(game.packageName).copy(mode = settings.defaultMode)
        viewModel.saveProfile(game.packageName, profile)
        GameLauncher.launch(activity, game, profile, settings.overlayEnabled)
    }
    Scaffold(
        containerColor = Color(0xFF0B0F19),
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF111A2B)) {
                HomeTab.values().forEach { item ->
                    NavigationBarItem(
                        selected = tab == item, onClick = { tab = item },
                        icon = { Text(item.glyph, fontSize = 20.sp, color = if (tab == item) Color(0xFF27DDE0) else Color(0xFF8FA0B7)) },
                        label = { Text(item.title, fontSize = 11.sp) }
                    )
                }
            }
        }
    ) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).background(Color(0xFF0B0F19)).padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("GAME SPACE", color = Color(0xFF29DDE0), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    Text("Play without leaving your game", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
                Text("GS", color = Color(0xFF06202A), fontSize = 15.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.background(Color(0xFF29DDE0), RoundedCornerShape(16.dp)).padding(horizontal = 15.dp, vertical = 11.dp))
            }
            Spacer(Modifier.height(12.dp))
            when (tab) {
                HomeTab.GAMES -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            SectionHeading(
                                "FEATURED GAMES",
                                if (tracked.isEmpty()) "LIBRARY EMPTY" else tracked.size.toString() + " READY"
                            )
                        }
                        item {
                            if (tracked.isNotEmpty()) {
                                LazyRow(
                                    contentPadding = PaddingValues(end = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    itemsIndexed(tracked.take(10), key = { _, game -> game.packageName }) { index, game ->
                                        FeaturedGameCard(game, index) { launchGame(game) }
                                    }
                                }
                            } else {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF111A2B)),
                                    shape = RoundedCornerShape(22.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(Modifier.fillMaxWidth().padding(20.dp)) {
                                        Text("YOUR GAME LIBRARY", color = Color(0xFF38E6D0), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                                        Text("No games selected yet", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                        Text("Add an installed game below. Its real app icon and name will appear in your carousel.", color = Color(0xFF9BAEC5), fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                        item {
                            SectionHeading("PERFORMANCE PROFILE", "SESSION DEFAULT")
                            PerformanceModeCard(settings.defaultMode, viewModel::setDefaultMode)
                        }
                        item { QuickStatusCard(snapshot) }
                        item { SectionHeading("YOUR GAME LIBRARY", tracked.size.toString() + " tracked") }
                        items(tracked, key = { it.packageName }) { game ->
                            GameCard(
                                game = game,
                                onPlay = { launchGame(game) },
                                onRemove = {
                                    store.setTracked(game.packageName, false)
                                    apps = GameCatalog.load(context)
                                }
                            )
                        }
                        if (candidates.isNotEmpty()) {
                            item { SectionHeading("DISCOVER INSTALLED GAMES", "ADD TO LIBRARY") }
                            items(candidates, key = { "candidate:" + it.packageName }) { game ->
                                CandidateCard(game) {
                                    store.setTracked(game.packageName, true)
                                    apps = GameCatalog.load(context)
                                }
                            }
                        }
                        item {
                            OutlinedButton(onClick = { refresh() }, modifier = Modifier.fillMaxWidth()) {
                                Text("Refresh installed apps")
                            }
                        }
                    }
                }
                HomeTab.PROFILES -> {
                    SectionHeading("Game profiles", "Saved per app")
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.weight(1f)) {
                        item {
                            GlobalSettingsCard(
                                settings = settings,
                                onOverlayChange = viewModel::setOverlayEnabled,
                                onDefaultModeChange = viewModel::setDefaultMode
                            )
                        }
                        items(tracked, key = { it.packageName }) { game ->
                            ProfileCard(
                                game = game,
                                initialProfile = profiles[game.packageName] ?: store.getProfile(game.packageName).copy(mode = settings.defaultMode),
                                onChange = { updated -> viewModel.saveProfile(game.packageName, updated) }
                            )
                        }
                        item { InfoCard("Automation", "When you tap Play, the saved profile is loaded. DND and brightness are applied only when permitted, then restored when the session ends.") }
                    }
                }
                HomeTab.VITALS -> {
                    SectionHeading("Device telemetry", "Live system readings")
                    Spacer(Modifier.height(8.dp))
                    TelemetryPanel(snapshot, latency) { refresh() }
                    Spacer(Modifier.height(10.dp))
                    SessionHistoryCard(sessions)
                    InfoCard("FPS and temperature limits", "Android does not expose another app's live FPS or CPU/GPU temperature to an ordinary app. This panel reports RAM, battery temperature and network state; external-game FPS is unavailable.")
                    Spacer(Modifier.weight(1f))
                }
                HomeTab.ACCESS -> {
                    SectionHeading("Permissions & safety", "Android access control")
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        item {
                            PermissionPanel(
                                context,
                                notificationsPermission,
                                micPermission,
                                permissionRefresh
                            )
                        }
                        item {
                            InfoCard(
                                "Safe permission behaviour",
                                "If a permission is denied, the game still launches where possible. The affected control stays unavailable and this page explains how to enable it. Game Space never clicks Android permission dialogs or silently grants access."
                            )
                        }
                        item {
                            InfoCard(
                                "Features limited by Vivo / Android",
                                "Third-party game FPS, CPU/GPU clock control, bypass charging, OEM touch-gesture suppression, model-specific HyperRendering, and injecting a changed microphone stream into another game's voice chat are not exposed to ordinary Android apps. These are shown as unsupported, not fake switches."
                            )
                        }
                    }
                }
                HomeTab.VOICE -> {
                    SectionHeading("Voice studio", "Mic effects preview")
                    Spacer(Modifier.height(8.dp))
                    VoicePanel(selectedPreset, voiceRunning, onSelect = {
                        if (voiceRunning) { voiceEngine.stop(); voiceRunning = false }
                        selectedPreset = it
                    }, onToggle = {
                        if (voiceRunning) { voiceEngine.stop(); voiceRunning = false }
                        else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            runCatching { voiceEngine.start(selectedPreset); voiceRunning = true }
                                .onFailure { Toast.makeText(context, it.message ?: "Could not start mic preview.", Toast.LENGTH_LONG).show() }
                        } else micPermission.launch(Manifest.permission.RECORD_AUDIO)
                    })
                    InfoCard("In-game voice changer limit", "This preview applies effects inside Game Space. Stock Android on Vivo does not expose a public API for injecting modified microphone audio into another game's voice chat. Stop the preview before opening game voice chat.")
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}


@Composable
private fun FeaturedGameCard(game: GameInfo, index: Int, onPlay: () -> Unit) {
    val palettes = listOf(
        listOf(Color(0xFF0C7771), Color(0xFF10243B)),
        listOf(Color(0xFF244A89), Color(0xFF171D37)),
        listOf(Color(0xFF8B4C25), Color(0xFF271A30)),
        listOf(Color(0xFF653F91), Color(0xFF15253E)),
        listOf(Color(0xFF176A80), Color(0xFF12243C))
    )
    val colors = palettes[index % palettes.size]
    Card(
        modifier = Modifier.width(292.dp).height(232.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 7.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(colors))
                .padding(16.dp)
        ) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("GAME SPACE", color = Color(0xFFB8FFF1), fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.7.sp)
                    Text("0" + (index + 1).toString(), color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Column {
                    Text(
                        game.displayName.take(2).uppercase(),
                        color = Color.White.copy(alpha = 0.16f),
                        fontSize = 58.sp,
                        fontWeight = FontWeight.Black,
                        lineHeight = 60.sp
                    )
                    Text(game.displayName, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                    Text("READY TO PLAY  •  " + game.packageName, color = Color.White.copy(alpha = 0.72f), fontSize = 8.sp, maxLines = 1)
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = onPlay, modifier = Modifier.fillMaxWidth()) {
                        Text("START GAME  →", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionPanel(
    context: Context,
    notificationsPermission: androidx.activity.result.ActivityResultLauncher<String>,
    microphonePermission: androidx.activity.result.ActivityResultLauncher<String>,
    refreshKey: Int
) {
    val overlay = Settings.canDrawOverlays(context)
    val notificationManager = context.getSystemService(NotificationManager::class.java)
    val dnd = runCatching { notificationManager.isNotificationPolicyAccessGranted }.getOrDefault(false)
    val usage = BoosterEngine.hasUsageAccess(context)
    val brightness = Settings.System.canWrite(context)
    val notifications = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    val notificationListener = BoosterEngine.hasNotificationListenerAccess(context)
    val microphone = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111E31)),
        shape = RoundedCornerShape(17.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Device access", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(
                    if (refreshKey >= 0) "Live status" else "Check status",
                    color = Color(0xFF2BDDE0),
                    fontSize = 10.sp
                )
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                StatusChip("HUD", overlay)
                StatusChip("Usage", usage)
                StatusChip("DND", dnd)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                StatusChip("Bright", brightness)
                StatusChip("Notifications", notifications)
                StatusChip("Msg access", notificationListener)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                StatusChip("Microphone", microphone)
            }

            Text("Required for in-game sidebar and session tracking", color = Color(0xFF9DB0C6), fontSize = 10.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:" + context.packageName)
                            )
                        )
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("HUD", fontSize = 10.sp) }
                OutlinedButton(
                    onClick = { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) },
                    modifier = Modifier.weight(1f)
                ) { Text("Usage", fontSize = 10.sp) }
                OutlinedButton(
                    onClick = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) },
                    modifier = Modifier.weight(1f)
                ) { Text("DND", fontSize = 10.sp) }
            }

            Text("Notifications and system tools", color = Color(0xFF9DB0C6), fontSize = 10.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= 33 && !notifications) {
                            notificationsPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    enabled = Build.VERSION.SDK_INT >= 33 && !notifications,
                    modifier = Modifier.weight(1f)
                ) { Text(if (notifications) "Notifs ✓" else "POST_NOTIFS", fontSize = 9.sp) }
                OutlinedButton(
                    onClick = {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Msg access", fontSize = 9.sp) }
                OutlinedButton(
                    onClick = {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                                Uri.parse("package:" + context.packageName)
                            )
                        )
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Brightness", fontSize = 9.sp) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = {
                        if (!microphone) microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    enabled = !microphone,
                    modifier = Modifier.weight(1f)
                ) { Text(if (microphone) "Mic ✓" else "Microphone", fontSize = 9.sp) }
            }

            Text(
                "Usage Access tracks which app is in front. HUD permission displays the swipe grip. DND and brightness each have their own Android settings approval. Notification Access is optional and is only used for supported-message previews and media-session controls.",
                color = Color(0xFF9CAFC4),
                fontSize = 9.sp,
                lineHeight = 13.sp
            )
        }
    }
}

@Composable
private fun StatusChip(label: String, allowed: Boolean) {
    Text(label + if (allowed) " ✓" else " !", color = if (allowed) Color(0xFF72E6B2) else Color(0xFFFFC16B),
        fontSize = 9.sp, modifier = Modifier.background(Color(0xFF1B2C42), RoundedCornerShape(20.dp)).padding(horizontal = 7.dp, vertical = 5.dp))
}
@Composable
private fun SectionHeading(title: String, subtitle: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = Color(0xFF8FA2BA), fontSize = 10.sp)
    }
}
@Composable
private fun GameCard(game: GameInfo, onPlay: () -> Unit, onRemove: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF111E31)), shape = RoundedCornerShape(16.dp)) {
        Row(Modifier.fillMaxWidth().padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(game.displayName.take(1).uppercase(), color = Color(0xFF06202A), fontWeight = FontWeight.Black, fontSize = 17.sp,
                modifier = Modifier.background(Color(0xFF28D8DC), RoundedCornerShape(12.dp)).padding(12.dp))
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(game.displayName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(game.packageName, color = Color(0xFF8FA2BA), fontSize = 8.sp)
                Text("Remove", color = Color(0xFF8FA2BA), fontSize = 9.sp, modifier = Modifier.clickable { onRemove() })
            }
            Button(onClick = onPlay) { Text("PLAY", fontSize = 10.sp) }
        }
    }
}
@Composable
private fun CandidateCard(game: GameInfo, onAdd: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF0E1929)), shape = RoundedCornerShape(12.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(game.displayName, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(game.packageName, color = Color(0xFF8296B0), fontSize = 8.sp)
            }
            OutlinedButton(onClick = onAdd) { Text("ADD", fontSize = 9.sp) }
        }
    }
}
@Composable
private fun PerformanceModeCard(
    selected: BoosterMode,
    onModeChange: (BoosterMode) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111E31)),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("PERFORMANCE MODE", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                Text("Per-game override in Profiles", color = Color(0xFF8FA2BA), fontSize = 8.sp)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                BoosterMode.values().forEach { mode ->
                    FilterChip(
                        selected = selected == mode,
                        onClick = { onModeChange(mode) },
                        modifier = Modifier.weight(1f),
                        label = {
                            Text(
                                when (mode) {
                                    BoosterMode.BATTERY_SAVER -> "Power save"
                                    BoosterMode.BALANCED -> "Balanced"
                                    BoosterMode.PERFORMANCE -> "Pro gamer"
                                },
                                fontSize = 9.sp,
                                maxLines = 1
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickStatusCard(snapshot: com.promax.mode.system.DeviceSnapshot) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF18243A)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            QuickStatusValue(
                title = "BATTERY",
                value = if (snapshot.batteryPercent >= 0) snapshot.batteryPercent.toString() + "%" else "—"
            )
            QuickStatusValue(title = "NETWORK", value = snapshot.network)
            QuickStatusValue(title = "RAM USED", value = snapshot.usedRamMb.toString() + " MB")
            QuickStatusValue(
                title = "BAT TEMP",
                value = snapshot.batteryTemperatureC?.let { String.format("%.1f°", it) } ?: "—"
            )
        }
    }
}

@Composable
private fun QuickStatusValue(title: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 2.dp)) {
        Text(title, color = Color(0xFF8FA2BA), fontSize = 7.sp, fontWeight = FontWeight.Bold)
        Text(value, color = Color(0xFF42DDE0), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun ProfileCard(
    game: GameInfo,
    initialProfile: GameProfile,
    onChange: (GameProfile) -> Unit
) {
    var profile by remember(game.packageName, initialProfile) { mutableStateOf(initialProfile) }

    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF111E31)), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(game.displayName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                BoosterMode.values().forEach { mode ->
                    FilterChip(
                        selected = profile.mode == mode,
                        onClick = {
                            val updated = profile.copy(mode = mode)
                            profile = updated
                            onChange(updated)
                        },
                        label = {
                            Text(
                                when (mode) {
                                    BoosterMode.PERFORMANCE -> "Pro"
                                    BoosterMode.BALANCED -> "Balanced"
                                    BoosterMode.BATTERY_SAVER -> "Saver"
                                },
                                fontSize = 9.sp
                            )
                        }
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Do Not Disturb", color = Color(0xFFDDE6F1), fontSize = 11.sp)
                Switch(
                    checked = profile.dndEnabled,
                    onCheckedChange = { enabled ->
                        val updated = profile.copy(dndEnabled = enabled)
                        profile = updated
                        onChange(updated)
                    }
                )
            }
            Text(
                "Preferred brightness " + (profile.brightness * 100).toInt() + "%",
                color = Color(0xFF9DB0C6),
                fontSize = 10.sp
            )
            Slider(
                value = profile.brightness,
                onValueChange = { value ->
                    profile = profile.copy(brightness = value)
                },
                onValueChangeFinished = { onChange(profile) },
                valueRange = 0.25f..1f
            )
            Text(
                "Modes tune Game Space sampling and supported settings; they do not overclock the CPU or GPU.",
                color = Color(0xFF8296B0),
                fontSize = 9.sp
            )
        }
    }
}

@Composable
private fun GlobalSettingsCard(
    settings: GlobalGameSettings,
    onOverlayChange: (Boolean) -> Unit,
    onDefaultModeChange: (BoosterMode) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111E31)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Game Space controls", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Floating HUD on Play", color = Color(0xFFDDE6F1), fontSize = 11.sp)
                    Text("Starts the overlay when Android permission is available.", color = Color(0xFF8296B0), fontSize = 9.sp)
                }
                Switch(checked = settings.overlayEnabled, onCheckedChange = onOverlayChange)
            }
            Text("Default game mode", color = Color(0xFF9DB0C6), fontSize = 10.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                BoosterMode.values().forEach { mode ->
                    FilterChip(
                        selected = settings.defaultMode == mode,
                        onClick = { onDefaultModeChange(mode) },
                        label = {
                            Text(
                                when (mode) {
                                    BoosterMode.PERFORMANCE -> "Pro"
                                    BoosterMode.BALANCED -> "Balanced"
                                    BoosterMode.BATTERY_SAVER -> "Saver"
                                },
                                fontSize = 9.sp
                            )
                        }
                    )
                }
            }
            Text(
                "Session end always attempts to restore the brightness and DND state saved before Play.",
                color = Color(0xFF8296B0),
                fontSize = 9.sp
            )
        }
    }
}

@Composable
private fun SessionHistoryCard(sessions: List<GameSessionEntity>) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111E31)),
        shape = RoundedCornerShape(17.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Recent sessions", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            if (sessions.isEmpty()) {
                Text("Your completed game sessions will appear here.", color = Color(0xFF8FA2BA), fontSize = 10.sp)
            } else {
                sessions.take(5).forEach { session ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(session.packageName, color = Color(0xFFDCE7F3), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        val duration = session.durationMs / 60000L
                        val time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                            .format(Date(session.startedAt))
                        Text(
                            time + " • " + duration + " min • " + session.mode +
                                if (session.endedAt == null) " • Incomplete" else " • Saved",
                            color = Color(0xFF8296B0),
                            fontSize = 9.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryPanel(snapshot: com.promax.mode.system.DeviceSnapshot, latency: Long?, onRefresh: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF111E31)), shape = RoundedCornerShape(17.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            MetricRow("RAM USED", snapshot.usedRamMb.toString() + " MB", snapshot.totalRamMb.toString() + " MB total")
            MetricRow("BATTERY", if (snapshot.batteryPercent >= 0) snapshot.batteryPercent.toString() + "%" else "—",
                snapshot.batteryTemperatureC?.let { String.format("%.1f°C", it) } ?: "Temperature unavailable")
            MetricRow("POWER", if (snapshot.charging) "Charging" else "Not charging", "Battery sensor")
            MetricRow("NETWORK", snapshot.network, latency?.let { it.toString() + " ms TCP" } ?: "Latency not tested")
            MetricRow("GAME FPS", "N/A", "External-app FPS restricted by Android")
            OutlinedButton(onClick = onRefresh, modifier = Modifier.fillMaxWidth()) { Text("Refresh and test latency") }
        }
    }
}
@Composable
private fun MetricRow(label: String, value: String, detail: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column {
            Text(label, color = Color(0xFF8FA4BC), fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Text(detail, color = Color(0xFF7389A4), fontSize = 9.sp)
        }
        Text(value, color = Color(0xFF35DDE0), fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}
@Composable
private fun VoicePanel(selected: VoicePreset, running: Boolean, onSelect: (VoicePreset) -> Unit, onToggle: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF111E31)), shape = RoundedCornerShape(17.dp)) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Choose a voice effect", color = Color.White, fontWeight = FontWeight.Bold)
            VoicePreset.values().forEach { preset ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(preset.title, color = Color(0xFFDCE7F3), fontSize = 12.sp)
                    FilterChip(selected = selected == preset, onClick = { onSelect(preset) },
                        label = { Text(if (selected == preset) "Selected" else "Select", fontSize = 9.sp) })
                }
            }
            Button(onClick = onToggle, modifier = Modifier.fillMaxWidth()) {
                Text(if (running) "STOP MIC PREVIEW" else "START MIC PREVIEW")
            }
            Text("Local mic monitor only. Stop it before opening a game's voice chat.", color = Color(0xFFFFC16B), fontSize = 9.sp)
        }
    }
}
@Composable
private fun InfoCard(title: String, message: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF132239)), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(12.dp)) {
            Text(title, color = Color(0xFF35DDE0), fontWeight = FontWeight.Bold, fontSize = 11.sp)
            Spacer(Modifier.height(4.dp))
            Text(message, color = Color(0xFFBDCAD9), fontSize = 10.sp, lineHeight = 15.sp)
        }
    }
}
