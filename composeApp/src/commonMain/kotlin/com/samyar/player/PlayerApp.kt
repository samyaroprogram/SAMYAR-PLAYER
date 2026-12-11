package com.samyar.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import kotlinx.coroutines.delay
import kotlin.math.sqrt

private val Ink = Color(0xFF080A12)
private val Sidebar = Color(0xFF0D101B)
private val Panel = Color(0xFF141A29)
private val PanelRaised = Color(0xFF1A2234)
private val Purple = Color(0xFF9270FF)
private val Cyan = Color(0xFF51D7F5)
private val TextMuted = Color(0xFF8995AC)
private val Border = Color(0xFF252E42)

private enum class PlayerPage(val title: String, val icon: String) {
    Home("Home", "⌂"), Library("Library", "▤"), Favorites("Favorites", "♥"), Search("Search", "⌕"),
    Queue("Queue", "≡"), NowPlaying("Now Playing", "♫"), More("More", "•••"),
    Equalizer("Equalizer", "▥"), Settings("Settings", "⚙")
}

@Composable
fun PlayerApp(platform: MusicPlatform) {
    var page by remember { mutableStateOf(PlayerPage.Home) }
    var tracks by remember { mutableStateOf(emptyList<MusicTrack>()) }
    var current by remember { mutableStateOf<MusicTrack?>(null) }
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableStateOf(0L) }
    var duration by remember { mutableStateOf(0L) }
    var search by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var eqEnabled by remember { mutableStateOf(platform.isEqualizerEnabled()) }
    var eqBands by remember { mutableStateOf(platform.equalizerBandsDb()) }
    var levels by remember { mutableStateOf(List(24) { 0f }) }

    fun scan() {
        if (scanning) return
        scanning = true
        error = null
        platform.chooseMusicFolder(
            onResult = { found -> tracks = found; scanning = false },
            onError = { message -> error = message; scanning = false }
        )
    }

    LaunchedEffect(platform) {
        // Android's MediaStore is the persistent source of truth. Rebuild the in-memory
        // list on every launch; newly downloaded audio is refreshed by the platform observer.
        scan()
        while (true) {
            current = platform.currentTrack()
            playing = platform.isPlaying()
            position = platform.positionMs()
            duration = platform.durationMs()
            eqEnabled = platform.isEqualizerEnabled()
            if (platform.supportsEqualizer()) eqBands = platform.equalizerBandsDb()
            if (platform.supportsVisualizer()) levels = platform.visualizerLevels()
            delay(300)
        }
    }
    DisposableEffect(platform) {
        onDispose { platform.release() }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Ink, surface = Panel, primary = Purple, secondary = Cyan,
        onBackground = Color.White, onSurface = Color.White
    )) {
        Surface(Modifier.fillMaxSize(), color = Ink) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val desktop = maxWidth >= 850.dp
                if (desktop) {
                    Row(Modifier.fillMaxSize()) {
                        SidebarNavigation(page, { page = it }, Modifier.width(238.dp))
                        Column(Modifier.weight(1f).fillMaxSize()) {
                            TopBar(page, tracks.size, { page = PlayerPage.Search }, mobile = false)
                            PlayerContent(
                                page, tracks, current, playing, position, duration, search,
                                { search = it }, { page = it },
                                { track -> error = null; platform.play(track) { error = it }; page = PlayerPage.NowPlaying },
                                ::scan, scanning, error, platform, eqEnabled, eqBands, levels,
                                { enabled -> platform.setEqualizerEnabled(enabled); eqEnabled = enabled },
                                { index, value -> platform.setEqualizerBand(index, value); eqBands = platform.equalizerBandsDb() },
                                mobile = false
                            )
                            DesktopMiniPlayer(current, playing, position, duration, { page = PlayerPage.NowPlaying }, platform)
                        }
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        TopBar(page, tracks.size, { page = PlayerPage.Search }, mobile = true)
                        PlayerContent(
                            page, tracks, current, playing, position, duration, search,
                            { search = it }, { page = it },
                            { track -> error = null; platform.play(track) { error = it }; page = PlayerPage.NowPlaying },
                            ::scan, scanning, error, platform, eqEnabled, eqBands, levels,
                            { enabled -> platform.setEqualizerEnabled(enabled); eqEnabled = enabled },
                            { index, value -> platform.setEqualizerBand(index, value); eqBands = platform.equalizerBandsDb() },
                            mobile = true
                        )
                        MobileMiniPlayer(current, playing, position, duration, { page = PlayerPage.NowPlaying }, platform)
                        MobileNavigation(page, { page = it })
                    }
                }
            }
        }
    }
}

@Composable
private fun SidebarNavigation(page: PlayerPage, navigate: (PlayerPage) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().background(Sidebar).padding(horizontal = 18.dp, vertical = 24.dp)) {
        BrandMark()
        Spacer(Modifier.height(42.dp))
        Eyebrow("WORKSPACE")
        Spacer(Modifier.height(12.dp))
        listOf(PlayerPage.Home, PlayerPage.Library, PlayerPage.Favorites, PlayerPage.Search, PlayerPage.Queue).forEach {
            NavigationItem(it, page == it) { navigate(it) }
        }
        Spacer(Modifier.height(30.dp))
        Eyebrow("YOUR EXPERIENCE")
        Spacer(Modifier.height(12.dp))
        listOf(PlayerPage.NowPlaying, PlayerPage.Equalizer, PlayerPage.Settings).forEach {
            NavigationItem(it, page == it) { navigate(it) }
        }
        Spacer(Modifier.weight(1f))
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel).padding(14.dp)) {
            Column {
                Text("MADE FOR YOUR MUSIC", color = Cyan, fontSize = 9.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text("Your library. Your rules.", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("Offline by design", color = TextMuted, fontSize = 10.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("SAMYAR PLAYER  ·  0.2.0", color = TextMuted, fontSize = 9.sp)
    }
}

@Composable
private fun BrandMark() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(15.dp)).background(Brush.linearGradient(listOf(Purple, Cyan))), contentAlignment = Alignment.Center) {
            Text("S", fontSize = 27.sp, fontWeight = FontWeight.Black, color = Color.White)
        }
        Spacer(Modifier.width(11.dp))
        Column {
            Text("SAMYAR", fontSize = 15.sp, fontWeight = FontWeight.Black, letterSpacing = 1.4.sp)
            Text("PLAYER", fontSize = 9.sp, color = Cyan, letterSpacing = 3.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun NavigationItem(item: PlayerPage, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(12.dp))
            .background(if (selected) Color(0xFF28213F) else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 13.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(item.icon, color = if (selected) Cyan else TextMuted, fontSize = 17.sp)
        Spacer(Modifier.width(13.dp))
        Text(item.title, color = if (selected) Color.White else TextMuted, fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
        if (selected) {
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(5.dp).clip(CircleShape).background(Cyan))
        }
    }
}

@Composable
private fun TopBar(page: PlayerPage, trackCount: Int, onSearch: () -> Unit, mobile: Boolean) {
    Row(Modifier.fillMaxWidth().background(Ink).padding(horizontal = if (mobile) 16.dp else 28.dp, vertical = if (mobile) 12.dp else 17.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(if (mobile) "SAMYAR PLAYER" else page.title.uppercase(), color = TextMuted, fontSize = 9.sp, letterSpacing = 2.sp)
            Text(if (mobile) page.title else "Feel every beat.", fontSize = if (mobile) 19.sp else 17.sp, fontWeight = FontWeight.Bold)
        }
        Box(Modifier.clip(RoundedCornerShape(12.dp)).background(Panel).clickable(onClick = onSearch)
            .padding(horizontal = if (mobile) 13.dp else 16.dp, vertical = 10.dp)) {
            Text(if (mobile) "⌕" else "⌕   Search your music", color = TextMuted, fontSize = if (mobile) 21.sp else 11.sp)
        }
        if (!mobile) {
            Spacer(Modifier.width(18.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text("LOCAL LIBRARY", color = TextMuted, fontSize = 8.sp, letterSpacing = 1.sp)
                Text("$trackCount tracks", color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun PlayerContent(
    page: PlayerPage, tracks: List<MusicTrack>, current: MusicTrack?, playing: Boolean,
    position: Long, duration: Long, search: String, onSearch: (String) -> Unit,
    navigate: (PlayerPage) -> Unit, onPlay: (MusicTrack) -> Unit, onScan: () -> Unit,
    scanning: Boolean, error: String?, platform: MusicPlatform, eqEnabled: Boolean,
    eqBands: List<Float>, levels: List<Float>, onEqEnabled: (Boolean) -> Unit,
    onEqBand: (Int, Float) -> Unit, mobile: Boolean
) {
    Column(Modifier.fillMaxSize().padding(horizontal = if (mobile) 16.dp else 28.dp, vertical = if (mobile) 8.dp else 12.dp)) {
        when (page) {
            PlayerPage.Home -> HomePage(tracks, current, playing, levels, onScan, scanning, onPlay, navigate, mobile)
            PlayerPage.Library -> LibraryPage(tracks, current, onScan, scanning, onPlay, mobile)
            PlayerPage.Favorites -> FavoritesPage(tracks, current, platform, onPlay, mobile)
            PlayerPage.Search -> SearchPage(tracks, current, search, onSearch, onPlay, mobile)
            PlayerPage.Queue -> QueuePage(tracks, current, onPlay, mobile)
            PlayerPage.NowPlaying -> NowPlayingPage(current, playing, position, duration, levels, platform, mobile) { navigate(PlayerPage.Equalizer) }
            PlayerPage.Equalizer -> EqualizerPage(platform.supportsEqualizer(), eqEnabled, eqBands, levels, onEqEnabled, onEqBand)
            PlayerPage.Settings -> SettingsPage(platform.supportsEqualizer(), platform.supportsVisualizer(), mobile)
            PlayerPage.More -> MorePage(navigate, platform.supportsEqualizer(), platform.supportsVisualizer())
        }
        if (error != null) {
            Spacer(Modifier.height(10.dp))
            Text(error, color = Color(0xFFFF9A9A), fontSize = 11.sp)
        }
    }
}

@Composable
private fun HomePage(
    tracks: List<MusicTrack>, current: MusicTrack?, playing: Boolean, levels: List<Float>,
    onScan: () -> Unit, scanning: Boolean, onPlay: (MusicTrack) -> Unit, navigate: (PlayerPage) -> Unit, mobile: Boolean
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Eyebrow("YOUR PERSONAL SOUNDTRACK")
                Spacer(Modifier.height(6.dp))
                Text("Welcome back.", fontSize = if (mobile) 25.sp else 31.sp, fontWeight = FontWeight.Black)
                Text("Everything you love, in one place.", color = TextMuted, fontSize = 12.sp)
            }
            Pill("●  OFFLINE READY", Cyan)
        }
        Spacer(Modifier.height(22.dp))
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(25.dp)).background(
            Brush.linearGradient(listOf(Color(0xFF392568), Color(0xFF192E50), Color(0xFF102B38)))
        ).padding(if (mobile) 18.dp else 26.dp)) {
            if (mobile) {
                Column {
                    Box(Modifier.size(58.dp).clip(RoundedCornerShape(17.dp)).background(Brush.linearGradient(listOf(Purple, Cyan))), contentAlignment = Alignment.Center) {
                        Text("S", fontSize = 39.sp, fontWeight = FontWeight.Black)
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("THE SOUND OF YOU", color = Color(0xFFD8D0FF), fontSize = 9.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(7.dp))
                    Text("Your music. No limits.", fontSize = 27.sp, lineHeight = 31.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.height(7.dp))
                    Text("Your personal offline music library.", color = Color(0xFFD1D8E8), fontSize = 11.sp)
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = onScan, enabled = !scanning, colors = ButtonDefaults.buttonColors(containerColor = Purple, contentColor = Color.White)) {
                        Text(if (scanning) "Scanning…" else if (tracks.isEmpty()) "Scan music library" else "Refresh library")
                    }
                }
            } else Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("THE SOUND OF YOU", color = Color(0xFFD8D0FF), fontSize = 9.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(9.dp))
                    Text("Your music.\nNo limits.", fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.height(9.dp))
                    Text("A beautiful home for every track in your collection.", color = Color(0xFFD1D8E8), fontSize = 11.sp)
                    Spacer(Modifier.height(17.dp))
                    Button(onClick = onScan, enabled = !scanning, colors = ButtonDefaults.buttonColors(containerColor = Purple, contentColor = Color.White)) {
                        Text(if (scanning) "Scanning…" else if (tracks.isEmpty()) "＋  Import music" else "＋  Add music")
                    }
                }
                Spacer(Modifier.width(18.dp))
                Column(Modifier.width(190.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(116.dp).clip(RoundedCornerShape(27.dp)).background(Brush.linearGradient(listOf(Purple, Cyan, Color(0xFF253E78)))), contentAlignment = Alignment.Center) {
                        Text("S", fontSize = 74.sp, fontWeight = FontWeight.Black, color = Color.White.copy(alpha = 0.95f))
                    }
                    Spacer(Modifier.height(15.dp))
                    AudioBars(levels, Modifier.fillMaxWidth().height(43.dp))
                    Text(if (playing) "NOW PLAYING" else "READY WHEN YOU ARE", color = Color.White.copy(alpha = 0.72f), fontSize = 8.sp, letterSpacing = 1.5.sp)
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(if (mobile) 6.dp else 12.dp)) {
            StatCard("YOUR TRACKS", tracks.size.toString(), "Indexed locally", Modifier.weight(1f))
            StatCard("NOW PLAYING", if (current == null) "—" else "01", current?.title ?: "Nothing playing", Modifier.weight(1f))
            StatCard("YOUR DEVICE", "LOCAL", "Private by design", Modifier.weight(1f))
        }
        Spacer(Modifier.height(24.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Recently in your library", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("Pick up where the music begins", color = TextMuted, fontSize = 10.sp)
            }
            Text("VIEW ALL  →", color = Cyan, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { navigate(PlayerPage.Library) }.padding(8.dp))
        }
        Spacer(Modifier.height(9.dp))
        if (tracks.isEmpty()) EmptyLibraryCard(onScan, scanning, mobile)
        else tracks.take(5).forEachIndexed { index, track -> TrackRow(index + 1, track, current?.id == track.id, onPlay, compact = mobile) }
    }
}

@Composable
private fun LibraryPage(tracks: List<MusicTrack>, current: MusicTrack?, onScan: () -> Unit, scanning: Boolean, onPlay: (MusicTrack) -> Unit, mobile: Boolean) {
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Your collection", fontSize = 27.sp, fontWeight = FontWeight.Black)
                Text("${tracks.size} tracks in your device library", color = TextMuted, fontSize = 11.sp)
            }
            Button(onClick = onScan, enabled = !scanning, colors = ButtonDefaults.buttonColors(containerColor = Purple)) {
                Text(if (scanning) "Scanning…" else if (mobile) "↻  Scan" else "＋  Add folder")
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth().background(Panel).padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text("#", color = TextMuted, modifier = Modifier.width(34.dp), fontSize = 9.sp)
            Text("TITLE", color = TextMuted, modifier = Modifier.weight(1f), fontSize = 9.sp, letterSpacing = 1.sp)
            if (!mobile) {
                Text("ALBUM", color = TextMuted, modifier = Modifier.weight(0.7f), fontSize = 9.sp, letterSpacing = 1.sp)
                Text("LENGTH", color = TextMuted, fontSize = 9.sp, letterSpacing = 1.sp)
            }
        }
        if (tracks.isEmpty()) EmptyLibraryCard(onScan, scanning, mobile)
        else LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            itemsIndexed(tracks, key = { _, track -> track.id }) { index, track -> TrackRow(index + 1, track, current?.id == track.id, onPlay, compact = mobile) }
        }
    }
}

@Composable
private fun SearchPage(tracks: List<MusicTrack>, current: MusicTrack?, search: String, onSearch: (String) -> Unit, onPlay: (MusicTrack) -> Unit, mobile: Boolean) {
    Column(Modifier.fillMaxSize()) {
        Text("Find your next favorite.", fontSize = 27.sp, fontWeight = FontWeight.Black)
        Text("Search titles, artists and albums in your local library.", color = TextMuted, fontSize = 11.sp)
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(value = search, onValueChange = onSearch, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search your music…") }, singleLine = true, shape = RoundedCornerShape(14.dp))
        Spacer(Modifier.height(12.dp))
        val filtered = tracks.filter { it.title.contains(search, true) || it.artist.contains(search, true) || it.album.contains(search, true) }
        Text("${filtered.size} RESULTS", color = TextMuted, fontSize = 9.sp, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(8.dp))
        if (filtered.isEmpty()) Text(if (tracks.isEmpty()) "Import a music folder to search your library." else "No tracks match this search.", color = TextMuted, fontSize = 12.sp)
        else LazyColumn(Modifier.weight(1f)) { itemsIndexed(filtered, key = { _, track -> track.id }) { index, track -> TrackRow(index + 1, track, current?.id == track.id, onPlay, compact = mobile) } }
    }
}

@Composable
private fun QueuePage(tracks: List<MusicTrack>, current: MusicTrack?, onPlay: (MusicTrack) -> Unit, mobile: Boolean) {
    Column(Modifier.fillMaxSize()) {
        Text("Up next", fontSize = 27.sp, fontWeight = FontWeight.Black)
        Text("The current playback list from your indexed library.", color = TextMuted, fontSize = 11.sp)
        Spacer(Modifier.height(16.dp))
        if (tracks.isEmpty()) Text("Your queue is empty. Add music from your library.", color = TextMuted, fontSize = 12.sp)
        else LazyColumn(Modifier.weight(1f)) { itemsIndexed(tracks, key = { _, track -> track.id }) { index, track -> TrackRow(index + 1, track, current?.id == track.id, onPlay, compact = mobile) } }
    }
}

@Composable
private fun FavoritesPage(tracks: List<MusicTrack>, current: MusicTrack?, platform: MusicPlatform, onPlay: (MusicTrack) -> Unit, mobile: Boolean) {
    var favoriteIds by remember(platform) { mutableStateOf(platform.favoriteTrackIds()) }
    Column(Modifier.fillMaxSize()) {
        Text("Your favorites", fontSize = 27.sp, fontWeight = FontWeight.Black)
        Text("A personal collection saved on this device.", color = TextMuted, fontSize = 11.sp)
        Spacer(Modifier.height(16.dp))
        val favorites = tracks.filter { it.id in favoriteIds }
        if (favorites.isEmpty()) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel).padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("♥", color = Purple, fontSize = 34.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("No favorites yet", fontWeight = FontWeight.Bold)
                    Text("Open a track in Now Playing and tap the heart to save it here.", color = TextMuted, fontSize = 10.sp)
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Text("${favorites.size} SAVED TRACKS", color = Cyan, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
            LazyColumn(Modifier.weight(1f)) {
                itemsIndexed(favorites, key = { _, track -> track.id }) { index, track ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { TrackRow(index + 1, track, current?.id == track.id, onPlay, compact = mobile) }
                        Text("♥", color = Color(0xFFFF7CA8), fontSize = 17.sp,
                            modifier = Modifier.clickable { platform.setFavorite(track, false); favoriteIds = platform.favoriteTrackIds() }.padding(10.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun NowPlayingPage(track: MusicTrack?, playing: Boolean, position: Long, duration: Long, levels: List<Float>, platform: MusicPlatform, mobile: Boolean, onOpenEqualizer: () -> Unit) {
    var shuffle by remember(platform) { mutableStateOf(platform.isShuffleEnabled()) }
    var repeat by remember(platform) { mutableStateOf(platform.repeatMode()) }
    var favorite by remember(track?.id) { mutableStateOf(track?.let { it.id in platform.favoriteTrackIds() } ?: false) }
    if (mobile) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Eyebrow("NOW PLAYING")
            Spacer(Modifier.height(12.dp))
            AlbumArtwork(Modifier.fillMaxWidth(0.78f).aspectRatio(1f))
            Spacer(Modifier.height(17.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(track?.title ?: "Nothing playing", fontSize = 19.sp, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(track?.artist ?: "Choose a track from your library", color = TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (track != null) Text(if (favorite) "♥" else "♡", color = Color(0xFFFF7CA8), fontSize = 27.sp,
                    modifier = Modifier.clickable { favorite = !favorite; platform.setFavorite(track, favorite) }.padding(9.dp))
            }
            Spacer(Modifier.height(13.dp))
            PlaybackTimeline(position, duration, Modifier.fillMaxWidth()) { platform.seekTo(it) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (shuffle) "⇄  Shuffle" else "⇄  Shuffle off", color = if (shuffle) Cyan else TextMuted, fontSize = 11.sp,
                    modifier = Modifier.clickable { shuffle = !shuffle; platform.setShuffleEnabled(shuffle) }.padding(8.dp))
                Text("↻  ${when (repeat) { RepeatMode.OFF -> "Repeat off"; RepeatMode.ALL -> "Repeat all"; RepeatMode.ONE -> "Repeat one" }}",
                    color = if (repeat == RepeatMode.OFF) TextMuted else Cyan, fontSize = 11.sp,
                    modifier = Modifier.clickable { repeat = when (repeat) { RepeatMode.OFF -> RepeatMode.ALL; RepeatMode.ALL -> RepeatMode.ONE; RepeatMode.ONE -> RepeatMode.OFF }; platform.setRepeatMode(repeat) }.padding(8.dp))
            }
            Spacer(Modifier.height(7.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(35.dp)) {
                PlayerControl("⏮", false) { platform.previous() }
                Box(Modifier.size(66.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Purple, Color(0xFF6550D8))))
                    .clickable(enabled = track != null) { platform.togglePlayback() }, contentAlignment = Alignment.Center) {
                    Text(if (playing) "Ⅱ" else "▶", fontSize = 27.sp, color = Color.White)
                }
                PlayerControl("⏭", false) { platform.next() }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Panel).clickable(onClick = onOpenEqualizer).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("▥", color = Cyan, fontSize = 20.sp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Equalizer & audio", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(if (platform.supportsEqualizer()) "Open audio controls" else "Equalizer unavailable on this device", color = TextMuted, fontSize = 10.sp)
                }
                Text("›", color = Cyan, fontSize = 22.sp)
            }
            Spacer(Modifier.height(12.dp))
            AudioBars(levels, Modifier.fillMaxWidth().height(38.dp))
            track?.let {
                Spacer(Modifier.height(8.dp))
                Text("${it.album}  ·  ${it.format}", color = TextMuted, fontSize = 10.sp)
            }
        }
    } else Row(Modifier.fillMaxSize().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1.1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Eyebrow("NOW PLAYING")
            Spacer(Modifier.height(16.dp))
            AlbumArtwork(Modifier.fillMaxWidth(0.78f).height(260.dp))
            Spacer(Modifier.height(20.dp))
            Text(track?.title ?: "Nothing playing", fontSize = 21.sp, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(track?.artist ?: "Choose a track from your library", color = TextMuted, fontSize = 12.sp)
                if (track != null) Text(if (favorite) "♥" else "♡", color = Color(0xFFFF7CA8), fontSize = 21.sp,
                    modifier = Modifier.clickable { favorite = !favorite; platform.setFavorite(track, favorite) }.padding(horizontal = 5.dp))
            }
            Spacer(Modifier.height(18.dp))
            PlaybackTimeline(position, duration, Modifier.fillMaxWidth()) { platform.seekTo(it) }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (shuffle) "⇄  SHUFFLE ON" else "⇄  SHUFFLE OFF", color = if (shuffle) Cyan else TextMuted,
                    fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                        shuffle = !shuffle
                        platform.setShuffleEnabled(shuffle)
                    }.padding(horizontal = 10.dp, vertical = 8.dp))
                Text("↻  REPEAT ${when (repeat) { RepeatMode.OFF -> "OFF"; RepeatMode.ALL -> "ALL"; RepeatMode.ONE -> "ONE" }}",
                    color = if (repeat == RepeatMode.OFF) TextMuted else Cyan, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                        repeat = when (repeat) { RepeatMode.OFF -> RepeatMode.ALL; RepeatMode.ALL -> RepeatMode.ONE; RepeatMode.ONE -> RepeatMode.OFF }
                        platform.setRepeatMode(repeat)
                    }.padding(horizontal = 10.dp, vertical = 8.dp))
            }
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                PlayerControl("⏮", false) { platform.previous() }
                Box(Modifier.size(62.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Purple, Color(0xFF6550D8))))
                    .clickable(enabled = track != null) { platform.togglePlayback() }, contentAlignment = Alignment.Center) {
                    Text(if (playing) "Ⅱ" else "▶", fontSize = 25.sp, color = Color.White)
                }
                PlayerControl("⏭", false) { platform.next() }
            }
        }
        Column(Modifier.weight(0.9f).clip(RoundedCornerShape(22.dp)).background(Panel).padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("AUDIO VISUALIZER", color = TextMuted, fontSize = 9.sp, letterSpacing = 1.5.sp)
                    Text("Feel the rhythm", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
                Pill(if (platform.supportsVisualizer()) "LIVE SIGNAL" else "UNAVAILABLE", if (platform.supportsVisualizer()) Cyan else TextMuted)
            }
            Spacer(Modifier.height(20.dp))
            AudioBars(levels, Modifier.fillMaxWidth().height(150.dp))
            Spacer(Modifier.height(20.dp))
            Text("TRACK DETAILS", color = TextMuted, fontSize = 9.sp, letterSpacing = 1.5.sp)
            Spacer(Modifier.height(10.dp))
            DetailLine("Album", track?.album ?: "—")
            DetailLine("Format", track?.format ?: "—")
            DetailLine("Duration", if (duration > 0) formatTime(duration) else "—")
            Spacer(Modifier.height(18.dp))
            Text("AUDIO", color = TextMuted, fontSize = 9.sp, letterSpacing = 1.5.sp)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PanelRaised)
                .clickable(onClick = onOpenEqualizer).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("▥", color = Cyan, fontSize = 18.sp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Equalizer", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text(if (platform.supportsEqualizer()) "Desktop DSP available" else "Not supported on this platform", color = TextMuted, fontSize = 9.sp)
                }
            }
        }
    }
}

@Composable
private fun EqualizerPage(
    supported: Boolean, enabled: Boolean, bands: List<Float>, levels: List<Float>,
    onEnabled: (Boolean) -> Unit, onBand: (Int, Float) -> Unit
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Shape your sound.", fontSize = 27.sp, fontWeight = FontWeight.Black)
                Text("A real-time 5-band software equalizer.", color = TextMuted, fontSize = 11.sp)
            }
            Pill(if (supported) "DSP AVAILABLE" else "NOT SUPPORTED", if (supported) Cyan else TextMuted)
        }
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Panel).padding(18.dp)) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("LIVE AUDIO RESPONSE", color = TextMuted, fontSize = 9.sp, letterSpacing = 1.5.sp)
                        Text("Signal visualizer", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                    Pill(if (supported) "5 BANDS" else "DISABLED", Cyan)
                }
                Spacer(Modifier.height(12.dp))
                AudioBars(levels, Modifier.fillMaxWidth().height(70.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
        if (!supported) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel).padding(20.dp)) {
                Text("This platform does not expose a supported equalizer yet. The controls are disabled instead of showing sliders that do nothing.", color = TextMuted, fontSize = 12.sp)
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Equalizer", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text("Adjust gain from −12 dB to +12 dB", color = TextMuted, fontSize = 10.sp)
                }
                Button(onClick = { onEnabled(!enabled) }, colors = ButtonDefaults.buttonColors(containerColor = if (enabled) Purple else PanelRaised)) {
                    Text(if (enabled) "ON" else "OFF")
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel).padding(18.dp)) {
                Column {
                    val labels = listOf("60 Hz", "250 Hz", "1 kHz", "4 kHz", "10 kHz")
                    labels.forEachIndexed { index, label ->
                        val value = bands.getOrElse(index) { 0f }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(label, color = TextMuted, fontSize = 10.sp, modifier = Modifier.width(58.dp))
                            Slider(value = value, onValueChange = { onBand(index, it) }, valueRange = -12f..12f,
                                enabled = enabled, modifier = Modifier.weight(1f))
                            Text("${if (value > 0) "+" else ""}${value.toInt()} dB", color = Color.White, fontSize = 10.sp, modifier = Modifier.width(48.dp))
                        }
                    }
                    Spacer(Modifier.height(5.dp))
                    Text("The equalizer processes decoded PCM audio locally on Windows. No microphone or network access is used.", color = TextMuted, fontSize = 9.sp)
                }
            }
        }
    }
}

@Composable
private fun SettingsPage(equalizer: Boolean, visualizer: Boolean, mobile: Boolean) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text("Your player, your way.", fontSize = 27.sp, fontWeight = FontWeight.Black)
        Text("A few details about this build.", color = TextMuted, fontSize = 11.sp)
        Spacer(Modifier.height(18.dp))
        SettingCard("APPEARANCE", "Midnight Studio", "Deep charcoal surfaces with violet and electric-blue accents.")
        SettingCard("LIBRARY", "Local-first audio", if (mobile) "Your device audio library is refreshed automatically, including newly indexed downloads." else "Only folders you choose are scanned. Your music stays on this device.")
        SettingCard("AUDIO ENGINE", "Platform playback", "Audio decoding and output are handled by the platform engine.")
        SettingCard("EQUALIZER", if (equalizer) "5-band DSP available" else "Not available", if (equalizer) "Software EQ is applied to decoded desktop PCM." else "No equalizer controls are exposed on this platform.")
        SettingCard("VISUALIZER", if (visualizer) "Live signal" else "Not available", "Uses playback samples only. No microphone capture.")
        SettingCard("PRIVACY", "Offline by design", "No account, tracking SDK, cloud library or hosted backend.")
    }
}

@Composable
private fun MorePage(navigate: (PlayerPage) -> Unit, equalizer: Boolean, visualizer: Boolean) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text("More from SAMYAR", fontSize = 25.sp, fontWeight = FontWeight.Black)
        Text("All player tools and controls in one place.", color = TextMuted, fontSize = 11.sp)
        Spacer(Modifier.height(16.dp))
        MoreNavigationCard("≡", "Play queue", "See the tracks lined up next", PlayerPage.Queue, navigate)
        MoreNavigationCard("♫", "Now playing", "Playback controls, shuffle and repeat", PlayerPage.NowPlaying, navigate)
        MoreNavigationCard("▥", "Equalizer", if (equalizer) "Audio controls available" else "Not supported by this Android audio engine", PlayerPage.Equalizer, navigate)
        MoreNavigationCard("⚙", "Settings", "Library, audio and privacy information", PlayerPage.Settings, navigate)
        Spacer(Modifier.height(10.dp))
        SettingCard("AUDIO VISUALIZER", if (visualizer) "Playback signal available" else "Not supported", "The visualizer uses playback data only. It never records from the microphone.")
        SettingCard("SAMYAR CONNECT", "Coming in a later update", "Device pairing and local-network control are not enabled in this build.")
    }
}

@Composable
private fun MoreNavigationCard(icon: String, title: String, detail: String, page: PlayerPage, navigate: (PlayerPage) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(15.dp)).background(Panel)
        .clickable { navigate(page) }.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(icon, color = Cyan, fontSize = 22.sp)
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(detail, color = TextMuted, fontSize = 10.sp)
        }
        Text("›", color = Cyan, fontSize = 23.sp)
    }
}

@Composable
private fun TrackRow(index: Int, track: MusicTrack, selected: Boolean, onPlay: (MusicTrack) -> Unit, compact: Boolean = false) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (selected) Color(0xFF1C2135) else Color.Transparent)
        .clickable { onPlay(track) }.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(index.toString().padStart(2, '0'), color = if (selected) Cyan else TextMuted, fontSize = 10.sp, modifier = Modifier.width(34.dp))
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(Brush.linearGradient(listOf(Purple, Color(0xFF173C58)))), contentAlignment = Alignment.Center) {
            Text("♫", color = Color.White, fontSize = 20.sp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title, color = if (selected) Cyan else Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artist, color = TextMuted, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (!compact) {
            Text(track.album, color = TextMuted, fontSize = 9.sp, modifier = Modifier.weight(0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (track.durationMs > 0) formatTime(track.durationMs) else track.format, color = TextMuted, fontSize = 9.sp)
        } else Text(if (track.durationMs > 0) formatTime(track.durationMs) else track.format, color = TextMuted, fontSize = 9.sp)
    }
}

@Composable
private fun DesktopMiniPlayer(track: MusicTrack?, playing: Boolean, position: Long, duration: Long, onOpen: () -> Unit, platform: MusicPlatform) {
    if (track == null) return
    Column(Modifier.fillMaxWidth().background(Color(0xFF0F1420))) {
        Box(Modifier.fillMaxWidth().height(2.dp).background(Border)) {
            Box(Modifier.fillMaxWidth(if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f).height(2.dp).background(Brush.horizontalGradient(listOf(Purple, Cyan))))
        }
        Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 20.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(9.dp)).background(Brush.linearGradient(listOf(Purple, Cyan))), contentAlignment = Alignment.Center) { Text("♫", color = Color.White) }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(track.title, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.artist, color = TextMuted, fontSize = 9.sp)
            }
            PlayerControl("⏮", false) { platform.previous() }
            Spacer(Modifier.width(10.dp))
            Box(Modifier.size(35.dp).clip(CircleShape).background(Purple).clickable { platform.togglePlayback() }, contentAlignment = Alignment.Center) {
                Text(if (playing) "Ⅱ" else "▶", color = Color.White, fontSize = 14.sp)
            }
            Spacer(Modifier.width(10.dp))
            PlayerControl("⏭", false) { platform.next() }
            Spacer(Modifier.width(12.dp))
            Text("${formatTime(position)} / ${formatTime(duration)}", color = TextMuted, fontSize = 9.sp)
        }
    }
}

@Composable
private fun MobileMiniPlayer(track: MusicTrack?, playing: Boolean, position: Long, duration: Long, onOpen: () -> Unit, platform: MusicPlatform) {
    if (track == null) return
    Column(Modifier.fillMaxWidth().background(Color(0xFF111827))) {
        Box(Modifier.fillMaxWidth().height(2.dp).background(Border)) {
            Box(Modifier.fillMaxWidth(if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f)
                .height(2.dp).background(Brush.horizontalGradient(listOf(Purple, Cyan))))
        }
        Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 13.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(9.dp)).background(Brush.linearGradient(listOf(Purple, Cyan))), contentAlignment = Alignment.Center) {
                Text("♫", color = Color.White, fontSize = 18.sp)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(track.title, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.artist, color = TextMuted, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            PlayerControl("⏮", false) { platform.previous() }
            Box(Modifier.size(34.dp).clip(CircleShape).background(Purple).clickable { platform.togglePlayback() }, contentAlignment = Alignment.Center) {
                Text(if (playing) "Ⅱ" else "▶", color = Color.White, fontSize = 14.sp)
            }
            PlayerControl("⏭", false) { platform.next() }
        }
    }
}

@Composable
private fun MobileNavigation(page: PlayerPage, navigate: (PlayerPage) -> Unit) {
    val items = listOf(PlayerPage.Home, PlayerPage.Library, PlayerPage.Favorites, PlayerPage.Search, PlayerPage.More)
    Row(Modifier.fillMaxWidth().background(Sidebar).padding(horizontal = 4.dp, vertical = 5.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        items.forEach { item ->
            val selected = page == item || (item == PlayerPage.More && page in listOf(PlayerPage.Queue, PlayerPage.NowPlaying, PlayerPage.Equalizer, PlayerPage.Settings))
            Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { navigate(item) }.padding(vertical = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(item.icon, color = if (selected) Cyan else TextMuted, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(item.title, color = if (selected) Color.White else TextMuted, fontSize = 9.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun PlaybackTimeline(position: Long, duration: Long, modifier: Modifier = Modifier, onSeek: (Long) -> Unit) {
    var previewPosition by remember { mutableStateOf(position.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(position, dragging) {
        if (!dragging) previewPosition = position.toFloat()
    }
    Column(modifier) {
        val max = duration.coerceAtLeast(1L).toFloat()
        Slider(
            value = previewPosition.coerceIn(0f, max),
            onValueChange = { previewPosition = it; dragging = true },
            onValueChangeFinished = { if (dragging) { dragging = false; onSeek(previewPosition.toLong()) } },
            valueRange = 0f..max,
            enabled = duration > 0
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatTime(position), color = TextMuted, fontSize = 9.sp)
            Text(formatTime(duration), color = TextMuted, fontSize = 9.sp)
        }
    }
}

@Composable
private fun PlayerControl(label: String, active: Boolean, onClick: () -> Unit) {
    Text(label, color = if (active) Cyan else Color.White, fontSize = 21.sp,
        modifier = Modifier.clip(CircleShape).clickable(onClick = onClick).padding(8.dp))
}

@Composable
private fun AlbumArtwork(modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(Color(0xFF7A55E8), Color(0xFF1D8EAA), Color(0xFF17223D)))), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val side = size.minDimension
            drawCircle(brush = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.24f), Color.Transparent), center = Offset(size.width * 0.72f, size.height * 0.22f), radius = side * 0.72f), radius = side * 0.72f, center = Offset(size.width * 0.72f, size.height * 0.22f))
            drawCircle(color = Color.White.copy(alpha = 0.10f), radius = side * 0.36f, center = Offset(size.width * 0.50f, size.height * 0.50f), style = Stroke(width = side * 0.012f))
            drawCircle(color = Color.White.copy(alpha = 0.08f), radius = side * 0.46f, center = Offset(size.width * 0.50f, size.height * 0.50f), style = Stroke(width = side * 0.006f))
            drawArc(color = Cyan.copy(alpha = 0.55f), startAngle = -42f, sweepAngle = 115f, useCenter = false, topLeft = Offset(size.width * 0.12f, size.height * 0.12f), size = Size(side * 0.76f, side * 0.76f), style = Stroke(width = side * 0.018f))
            drawArc(color = Color.White.copy(alpha = 0.30f), startAngle = 145f, sweepAngle = 110f, useCenter = false, topLeft = Offset(size.width * 0.20f, size.height * 0.20f), size = Size(side * 0.60f, side * 0.60f), style = Stroke(width = side * 0.009f))
        }
        Text("S", color = Color.White.copy(alpha = 0.95f), fontSize = 126.sp, fontWeight = FontWeight.Black)
        Box(Modifier.align(Alignment.BottomEnd).padding(17.dp).size(54.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
            Text("♫", color = Color.White, fontSize = 26.sp)
        }
    }
}

@Composable
private fun AudioBars(levels: List<Float>, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val count = levels.size.coerceAtLeast(1)
        val gap = 3.dp.toPx()
        val width = ((size.width - gap * (count - 1)) / count).coerceAtLeast(1f)
        levels.forEachIndexed { index, level ->
            val visualLevel = (sqrt(level.coerceIn(0f, 1f)) * 1.45f).coerceIn(0f, 1f)
            val height = (visualLevel * size.height * 0.92f).coerceAtLeast(3.dp.toPx())
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(Cyan, Purple)),
                topLeft = Offset(index * (width + gap), (size.height - height) / 2f),
                size = Size(width, height),
                cornerRadius = CornerRadius(width / 2f, width / 2f)
            )
        }
    }
}

@Composable
private fun EmptyLibraryCard(onScan: () -> Unit, scanning: Boolean, mobile: Boolean = false) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel).padding(26.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("♫", color = Purple, fontSize = 38.sp)
            Spacer(Modifier.height(8.dp))
            Text("Your music starts here", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(if (mobile) "SAMYAR PLAYER will find audio files on this device." else "Choose a folder and SAMYAR PLAYER will index its audio files.", color = TextMuted, fontSize = 10.sp)
            Spacer(Modifier.height(12.dp))
            Button(onClick = onScan, enabled = !scanning, colors = ButtonDefaults.buttonColors(containerColor = Purple)) {
                Text(if (scanning) "Scanning…" else if (mobile) "Scan music library" else "Choose music folder")
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, detail: String, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(Panel).padding(15.dp)) {
        Text(label, color = TextMuted, fontSize = 8.sp, letterSpacing = 1.2.sp)
        Spacer(Modifier.height(7.dp))
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Black, color = Cyan, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(detail, color = TextMuted, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SettingCard(label: String, title: String, detail: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(15.dp)).background(Panel).padding(16.dp)) {
        Text(label, color = Cyan, fontSize = 8.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(5.dp))
        Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(detail, color = TextMuted, fontSize = 10.sp)
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = TextMuted, fontSize = 10.sp, modifier = Modifier.weight(1f))
        Text(value, color = Color.White, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Eyebrow(text: String) {
    Text(text, color = TextMuted, fontSize = 9.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun Pill(text: String, color: Color) {
    Box(Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 7.dp)) {
        Text(text, color = color, fontSize = 8.sp, letterSpacing = 0.8.sp, fontWeight = FontWeight.Bold)
    }
}

private fun formatTime(milliseconds: Long): String {
    val seconds = (milliseconds.coerceAtLeast(0) / 1000).toInt()
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}
