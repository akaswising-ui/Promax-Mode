package com.promax.mode.ui

import android.content.Context
import android.media.AudioManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.drawable.Drawable
import android.os.BatteryManager
import android.content.IntentFilter
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.promax.mode.audio.VoiceControlSettings
import com.promax.mode.audio.VoiceControlStore
import com.promax.mode.audio.VoiceEffect
import com.promax.mode.data.GameAppRepository
import com.promax.mode.monitor.DeviceMetrics
import com.promax.mode.monitor.DeviceMetricsReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val GameBackground = Color(0xFF070C18)
private val GameSurface = Color(0xFF121B2D)
private val GameSurfaceRaised = Color(0xFF1A2940)
private val GameText = Color(0xFFF4F7FF)
private val GameMuted = Color(0xFF91A3BC)
private val GameCyan = Color(0xFF22E6DE)
private val GamePink = Color(0xFFFF4EAE)
private val GameGreen = Color(0xFF33E4A8)
private val GameOrange = Color(0xFFFFA34A)

@Composable
fun PromaxGameSpaceTheme(content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = GameCyan,
        onPrimary = Color(0xFF06141A),
        secondary = GamePink,
        onSecondary = Color.White,
        tertiary = GameGreen,
        background = GameBackground,
        onBackground = GameText,
        surface = GameSurface,
        onSurface = GameText,
        surfaceVariant = GameSurfaceRaised,
        onSurfaceVariant = Color(0xFFD2DDEF),
        outline = Color(0xFF344763)
    )
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun GameHubScreen(
    savedPackages: Set<String>,
    onOpenLibrary: () -> Unit,
    onOpenVoiceStudio: () -> Unit,
    onOpenProfile: () -> Unit,
    onLaunchGame: (String) -> Unit
) {
    val context = LocalContext.current
    val launchableApps = remember(context) { GameAppRepository.launchableApps(context) }
    val selected = remember(savedPackages, launchableApps) {
        val saved = launchableApps.filter { savedPackages.contains(it.packageName) }
        when {
            saved.isNotEmpty() -> saved
            launchableApps.any { it.isLikelyGame } -> launchableApps.filter { it.isLikelyGame }
            else -> launchableApps.take(8)
        }.take(18)
    }
    var activeSection by remember { mutableStateOf("FEATURES") }

    BoxWithConstraints(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().background(
            Brush.verticalGradient(listOf(Color(0xFF090F20), GameBackground, Color(0xFF050914)))
        )
    ) {
        if (maxWidth > maxHeight) {
            LandscapeHub(
                games = selected,
                allApps = launchableApps,
                activeSection = activeSection,
                onSectionChange = { activeSection = it },
                onOpenLibrary = onOpenLibrary,
                onOpenVoiceStudio = onOpenVoiceStudio,
                onLaunchGame = onLaunchGame,
                compact = maxWidth < 600.dp
            )
        } else {
            PortraitHub(
                games = selected,
                allApps = launchableApps,
                activeSection = activeSection,
                onSectionChange = { activeSection = it },
                onOpenLibrary = onOpenLibrary,
                onOpenVoiceStudio = onOpenVoiceStudio,
                onOpenProfile = onOpenProfile,
                onLaunchGame = onLaunchGame
            )
        }
    }
}

@Composable
private fun HubHeader(
    landscape: Boolean,
    onSearch: () -> Unit,
    onVoice: () -> Unit,
    onSettings: () -> Unit,
    compact: Boolean = false
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = if (landscape) 18.dp else 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(35.dp).clip(RoundedCornerShape(11.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF1B4B70), Color(0xFF6436A0)))),
            contentAlignment = Alignment.Center
        ) {
            Text("✦", color = GameCyan, fontSize = 21.sp, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.width(11.dp))
        Text("GAME HUB", color = GameText, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.weight(1f))
        if (!compact) HeaderAction("⌕", onSearch)
        HeaderAction("♬", onVoice)
        HeaderAction("⚙", onSettings)
    }
}

@Composable
private fun HeaderAction(glyph: String, onClick: () -> Unit) {
    Box(
        Modifier.padding(start = 7.dp).size(36.dp).clip(CircleShape)
            .background(Color(0xFF172238)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(glyph, color = Color(0xFFD7E5F5), fontSize = 19.sp)
    }
}

@Composable
private fun SectionSelector(selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 5.dp)
            .clip(RoundedCornerShape(13.dp)).background(Color(0xFF171F34)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        listOf("FEATURES", "APPS").forEach { label ->
            val chosen = selected == label
            Box(
                Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(10.dp))
                    .background(if (chosen) GameCyan else Color.Transparent)
                    .clickable { onSelect(label) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (label == "FEATURES") "▣  Features" else "▦  Apps",
                    color = if (chosen) Color(0xFF06141A) else GameMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun PortraitHub(
    games: List<com.promax.mode.data.LaunchableApp>,
    allApps: List<com.promax.mode.data.LaunchableApp>,
    activeSection: String,
    onSectionChange: (String) -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenVoiceStudio: () -> Unit,
    onOpenProfile: () -> Unit,
    onLaunchGame: (String) -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        HubHeader(false, onSearch = onOpenLibrary, onVoice = onOpenVoiceStudio, onSettings = onOpenProfile)
        SectionSelector(activeSection, onSectionChange)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(bottom = 10.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 18.dp, top = 17.dp, bottom = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (activeSection == "FEATURES") "Game Cards" else "Installed Apps", color = GameText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text("See All  ›", color = GameCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable(onClick = onOpenLibrary))
            }
            val visible = if (activeSection == "FEATURES") games else allApps
            if (visible.isEmpty()) {
                EmptyGameLibrary(onOpenLibrary)
            } else {
                LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    items(visible.take(12), key = { it.packageName }) { app ->
                        GamePoster(app, onClick = { onLaunchGame(app.packageName) })
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 18.dp, top = 20.dp, bottom = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Game Plays", color = GameText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text("See All  ›", color = GameCyan, fontSize = 11.sp, modifier = Modifier.clickable(onClick = onOpenLibrary))
            }
            val recent = games.takeLast(6).asReversed()
            if (recent.isEmpty()) {
                EmptyGameLibrary(onOpenLibrary)
            } else {
                Column(Modifier.padding(horizontal = 17.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    recent.take(4).forEach { app ->
                        RecentGameRow(app, onLaunch = { onLaunchGame(app.packageName) })
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            VoiceShortcutCard(onClick = onOpenVoiceStudio)
        }
        PortraitNavigation(onGame = onOpenLibrary, onHub = onOpenLibrary, onProfile = onOpenProfile)
    }
}

@Composable
private fun LandscapeHub(
    games: List<com.promax.mode.data.LaunchableApp>,
    allApps: List<com.promax.mode.data.LaunchableApp>,
    activeSection: String,
    onSectionChange: (String) -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenVoiceStudio: () -> Unit,
    onLaunchGame: (String) -> Unit,
    compact: Boolean
) {
    Row(Modifier.fillMaxSize()) {
        Column(
            Modifier.width(if (compact) 44.dp else 64.dp).fillMaxSize().background(Color(0xFF080F20)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(15.dp)
        ) {
            Spacer(Modifier.height(12.dp))
            Text("✦", color = GameCyan, fontSize = 24.sp, modifier = Modifier.padding(bottom = 8.dp))
            RailItem("▦", true, onOpenLibrary)
            RailItem("♧", false, onOpenVoiceStudio)
            RailItem("◉", false, onOpenLibrary)
            RailItem("♜", false, onOpenLibrary)
            RailItem("⚙", false, onOpenLibrary)
            Spacer(Modifier.weight(1f))
            Text("PRO", color = GameMuted, fontSize = 9.sp, modifier = Modifier.padding(bottom = 14.dp))
        }
        Column(Modifier.weight(1f).fillMaxSize()) {
            HubHeader(true, onSearch = onOpenLibrary, onVoice = onOpenVoiceStudio, onSettings = onOpenLibrary, compact = compact)
            SectionSelector(activeSection, onSectionChange, Modifier.padding(horizontal = 4.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Game Cards", color = GameText, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.weight(1f))
                Text("See All  ›", color = GameCyan, fontSize = 11.sp, modifier = Modifier.clickable(onClick = onOpenLibrary))
            }
            val visible = if (activeSection == "FEATURES") games else allApps
            if (visible.isEmpty()) {
                EmptyGameLibrary(onOpenLibrary)
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = if (compact) 82.dp else 116.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 18.dp, end = 18.dp, bottom = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(visible.take(12), key = { it.packageName }) { app ->
                        GamePoster(app, onClick = { onLaunchGame(app.packageName) }, compact = true, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
        GlobalVoiceSettingsPanel(onOpenVoiceStudio, Modifier.width(if (compact) 164.dp else 236.dp).fillMaxSize(), compact = compact)
    }
}

@Composable
private fun RailItem(glyph: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(43.dp).clip(RoundedCornerShape(13.dp))
            .background(if (selected) Color(0xFF103E51) else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(glyph, color = if (selected) GameCyan else GameMuted, fontSize = 20.sp)
    }
}

@Composable
private fun GamePoster(
    app: com.promax.mode.data.LaunchableApp,
    onClick: () -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val icon = remember(app.packageName) { loadAppIcon(context, app.packageName) }
    val tileHeight = if (compact) 108.dp else 118.dp
    val cardWidthModifier = if (compact) modifier.fillMaxWidth() else modifier.width(124.dp)
    Column(
        modifier = cardWidthModifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF18243A))
            .border(1.dp, Color(0xFF30435E), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(7.dp)
    ) {
        Box(
            Modifier.fillMaxWidth().height(tileHeight).clip(RoundedCornerShape(10.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color(0xFF214A68),
                            Color(0xFF30224F)
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            if (icon != null) {
                Image(icon, contentDescription = app.label, modifier = Modifier.size(if (compact) 66.dp else 74.dp), contentScale = ContentScale.Fit)
            } else {
                Text(app.label.take(1).uppercase(), color = GameCyan, fontSize = 34.sp, fontWeight = FontWeight.Black)
            }
            Box(
                Modifier.align(Alignment.BottomStart).padding(5.dp)
                    .clip(RoundedCornerShape(5.dp)).background(Color(0xCC070C18)).padding(horizontal = 5.dp, vertical = 3.dp)
            ) {
                Text("GAME", color = GameCyan, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            }
        }
        Text(
            app.label,
            color = GameText,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 7.dp, bottom = 5.dp)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("PLAY", color = GameGreen, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.weight(1f))
            Text("›", color = GameCyan, fontSize = 16.sp)
        }
    }
}

@Composable
private fun RecentGameRow(app: com.promax.mode.data.LaunchableApp, onLaunch: () -> Unit) {
    val context = LocalContext.current
    val icon = remember(app.packageName) { loadAppIcon(context, app.packageName) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp))
            .background(Color(0xFF151F32)).border(1.dp, Color(0xFF253751), RoundedCornerShape(13.dp))
            .clickable(onClick = onLaunch).padding(9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF253952)),
            contentAlignment = Alignment.Center
        ) {
            if (icon != null) Image(icon, contentDescription = app.label, modifier = Modifier.size(38.dp))
            else Text(app.label.take(1), color = GameCyan, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(app.label, color = GameText, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Ready to play", color = GameMuted, fontSize = 10.sp)
        }
        Box(
            Modifier.clip(RoundedCornerShape(18.dp)).background(GameCyan).padding(horizontal = 14.dp, vertical = 7.dp)
        ) {
            Text("Play", color = Color(0xFF07141A), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun EmptyGameLibrary(onOpenLibrary: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp)
            .clip(RoundedCornerShape(16.dp)).background(GameSurface).padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("＋", color = GameCyan, fontSize = 30.sp)
        Text("Add games to your Hub", color = GameText, fontWeight = FontWeight.Bold)
        Text("Choose installed games and launch them from one place.", color = GameMuted, fontSize = 11.sp)
        Text("ADD GAMES", color = GameCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp).clickable(onClick = onOpenLibrary))
    }
}

@Composable
private fun VoiceShortcutCard(onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(14.dp)).background(Color(0xFF17253A))
            .border(1.dp, Color(0xFF314765), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick).padding(13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("♫", color = GamePink, fontSize = 23.sp)
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text("Voice Studio", color = GameText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text("Voice presets and audio tools", color = GameMuted, fontSize = 10.sp)
        }
        Text("OPEN  ›", color = GameCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun PortraitNavigation(onGame: () -> Unit, onHub: () -> Unit, onProfile: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(70.dp).background(Color(0xFF080F1D))
            .padding(horizontal = 28.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onGame)) {
            Text("▣", color = GameCyan, fontSize = 19.sp)
            Text("Game", color = GameCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Box(
            Modifier.size(53.dp).clip(RoundedCornerShape(17.dp))
                .background(Brush.linearGradient(listOf(GamePink, Color(0xFF8B45F1))))
                .border(1.dp, Color(0xFFED8BFF), RoundedCornerShape(17.dp))
                .clickable(onClick = onHub),
            contentAlignment = Alignment.Center
        ) {
            Text("🎮", color = Color.White, fontSize = 24.sp)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onProfile)) {
            Text("◎", color = GameMuted, fontSize = 19.sp)
            Text("Profile", color = GameMuted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun GlobalVoiceSettingsPanel(onOpenVoiceStudio: () -> Unit, modifier: Modifier = Modifier, compact: Boolean = false) {
    val context = LocalContext.current
    var settings by remember { mutableStateOf(VoiceControlStore.load(context)) }
    Column(
        modifier.padding(start = if (compact) 5.dp else 8.dp, end = if (compact) 6.dp else 12.dp, top = if (compact) 28.dp else 56.dp, bottom = 12.dp)
            .clip(RoundedCornerShape(17.dp)).background(Color(0xFF18233A))
            .border(1.dp, Color(0xFF354767), RoundedCornerShape(17.dp)).padding(if (compact) 8.dp else 13.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Global Voice Settings", color = GameText, fontSize = if (compact) 10.sp else 13.sp, fontWeight = FontWeight.Bold, maxLines = 2, lineHeight = 12.sp)
                Text("Voice preset controls", color = GameMuted, fontSize = 9.sp)
            }
            Switch(
                checked = settings.enabled,
                onCheckedChange = {
                    settings = settings.copy(enabled = it)
                    VoiceControlStore.save(context, settings)
                }
            )
        }
        VoicePresetGrid(settings = settings, onChange = {
            settings = it
            VoiceControlStore.save(context, it)
        })
        Text("Open Voice Studio  ›", color = GameCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable(onClick = onOpenVoiceStudio))
    }
}

@Composable
private fun VoicePresetGrid(settings: VoiceControlSettings, onChange: (VoiceControlSettings) -> Unit) {
    val presets = listOf(
        Triple(VoiceEffect.ROBOT, "▣", "Robot"),
        Triple(VoiceEffect.ALIEN, "♟", "Alien"),
        Triple(VoiceEffect.DEMON, "♫", "Deep Voice"),
        Triple(VoiceEffect.HELIUM, "≋", "High Pitch")
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        presets.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (effect, glyph, title) ->
                    val chosen = settings.effect == effect
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(11.dp))
                            .background(if (chosen) Color(0xFF13465A) else Color(0xFF222F49))
                            .border(1.dp, if (chosen) GameCyan else Color(0xFF3A4B68), RoundedCornerShape(11.dp))
                            .clickable {
                                onChange(VoiceControlStore.withPreset(settings, effect))
                            }.padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(glyph, color = if (chosen) GameCyan else GamePink, fontSize = 21.sp)
                        Text(title, color = GameText, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
fun PromaxFloatingOverlayPanel(
    gameName: String,
    initialDndEnabled: Boolean,
    onDndChange: (Boolean) -> Boolean,
    onExitToHub: () -> Unit
) {
    val context = LocalContext.current
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val maxMusicVolume = remember(audioManager) {
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }
    var musicVolume by remember(audioManager) {
        mutableStateOf(
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                .toFloat() / maxMusicVolume.toFloat()
        )
    }
    var voiceSettings by remember { mutableStateOf(VoiceControlStore.load(context)) }
    var dndEnabled by remember { mutableStateOf(initialDndEnabled) }
    var metrics by remember { mutableStateOf(DeviceMetrics(null, 0, 0, null)) }
    var temperature by remember { mutableStateOf<Float?>(readBatteryTemperature(context)) }
    var monitorMode by remember { mutableStateOf("BALANCED") }

    LaunchedEffect(Unit) {
        val reader = DeviceMetricsReader(context)
        while (true) {
            val fresh = withContext(Dispatchers.IO) { reader.read() }
            metrics = fresh
            temperature = readBatteryTemperature(context)
            delay(2_000L)
        }
    }

    Column(
        Modifier.fillMaxWidth().heightIn(max = 590.dp).verticalScroll(rememberScrollState())
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xF20C1425))
            .border(1.dp, Color(0xFF5C7391), RoundedCornerShape(22.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(gameName, color = GameText, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("GAME ASSISTANT  •  ACTIVE", color = GameCyan, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            }
            Text("♫", color = GameCyan, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 8.dp))
            Text("×", color = GameMuted, fontSize = 22.sp, modifier = Modifier.clickable(onClick = onExitToHub))
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(Color(0xFF192740)).padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("VOICE CHANGER", color = GameCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("Select a saved voice preset", color = GameMuted, fontSize = 9.sp)
                }
                Switch(
                    checked = voiceSettings.enabled,
                    onCheckedChange = {
                        voiceSettings = voiceSettings.copy(enabled = it)
                        VoiceControlStore.save(context, voiceSettings)
                    }
                )
            }
            VoicePresetGrid(settings = voiceSettings, onChange = {
                voiceSettings = it
                VoiceControlStore.save(context, it)
            })
            Text("Preset settings are saved in Promax. Android does not let a normal app replace another game's microphone input.", color = GameMuted, fontSize = 8.sp, lineHeight = 11.sp)
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF17243A)).padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("PERFORMANCE MONITORING", color = GameText, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text("›", color = GameCyan, fontSize = 17.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf("BALANCED", "HIGH").forEach { mode ->
                    val selected = monitorMode == mode
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
                            .background(if (selected) Color(0xFF13516A) else Color(0xFF25344D))
                            .border(1.dp, if (selected) GameCyan else Color.Transparent, RoundedCornerShape(9.dp))
                            .clickable {
                                monitorMode = mode
                                context.getSharedPreferences("promax_settings", Context.MODE_PRIVATE)
                                    .edit().putBoolean("high_monitor_rate", mode == "HIGH").apply()
                            }.padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(mode, color = if (selected) GameCyan else GameMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Text("Changes Promax sampling frequency only; it cannot force another game's CPU/GPU governor.", color = GameMuted, fontSize = 8.sp, lineHeight = 11.sp)
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF17243A)).padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("SYSTEM TELEMETRY", color = GameText, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TelemetryCell("CPU", metrics.cpuPercent?.let { "%.0f%%".format(it) } ?: "—", Modifier.weight(1f))
                TelemetryCell("GPU", metrics.gpuPercent?.let { "%.0f%%".format(it) } ?: "N/A", Modifier.weight(1f))
                TelemetryCell("TEMP", temperature?.let { "%.1f°".format(it) } ?: "N/A", Modifier.weight(1f))
            }
            Text(
                if (metrics.ramTotalMb > 0) "RAM  " + metrics.ramUsedMb + " / " + metrics.ramTotalMb + " MB" else "RAM  Sampling unavailable",
                color = GameMuted,
                fontSize = 9.sp
            )
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF17243A)).padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Do Not Disturb", color = GameText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Text("Silence call interruptions", color = GameMuted, fontSize = 8.sp)
            }
            Switch(checked = dndEnabled, onCheckedChange = { requested ->
                val applied = onDndChange(requested)
                if (applied) dndEnabled = requested
            })
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF17243A))
                .padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("VOLUME", color = GameText, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text(
                        "${(musicVolume * 100f).toInt()}%",
                        color = GameCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Slider(
                    value = musicVolume,
                    onValueChange = { value ->
                        musicVolume = value
                        val streamValue = (value * maxMusicVolume).toInt().coerceIn(0, maxMusicVolume)
                        runCatching {
                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, streamValue, 0)
                        }
                    },
                    valueRange = 0f..1f
                )
            }
            Text("◖))", color = GameCyan, fontSize = 16.sp, modifier = Modifier.padding(start = 8.dp))
        }
        Button(
            onClick = onExitToHub,
            modifier = Modifier.fillMaxWidth().height(42.dp),
            shape = RoundedCornerShape(11.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF28344B), contentColor = GameText)
        ) {
            Text("EXIT TO HUB", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        }
    }
}

@Composable
private fun TelemetryCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(9.dp)).background(Color(0xFF22334D)).padding(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, color = GameMuted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
        Text(value, color = GameGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

private fun loadAppIcon(context: Context, packageName: String): ImageBitmap? {
    return runCatching {
        val drawable: Drawable = context.packageManager.getApplicationIcon(packageName)
        val size = 192
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(bitmap)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
        bitmap.asImageBitmap()
    }.getOrNull()
}

private fun readBatteryTemperature(context: Context): Float? {
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
    val raw = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1)
    return if (raw >= 0) raw / 10f else null
}
