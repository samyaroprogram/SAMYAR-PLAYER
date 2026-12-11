package com.samyar.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Background = Color(0xFF090A12)
private val Panel = Color(0xFF151727)
private val PanelAlt = Color(0xFF1C2034)
private val Violet = Color(0xFF8B5CF6)
private val Blue = Color(0xFF38BDF8)
private val Muted = Color(0xFF9CA3B8)

private enum class Page(val label: String) {
    Home("Home"), Library("Library"), Search("Search"),
    NowPlaying("Now Playing"), Settings("Settings")
}

private data class DemoTrack(
    val title: String,
    val artist: String,
    val album: String,
    val duration: String,
    val color: Color
)

private val demoTracks = listOf(
    DemoTrack("Midnight Signals", "Samyar Radio", "After Dark", "3:42", Color(0xFF7546D8)),
    DemoTrack("Neon Skyline", "The Violet Echo", "City Lights", "4:08", Color(0xFF2563A6)),
    DemoTrack("Quiet Orbit", "Nova Avenue", "Somewhere", "2:58", Color(0xFF087E83)),
    DemoTrack("Blue Hour", "Northbound", "Blue Hour", "3:31", Color(0xFF344A9A))
)

@Composable
fun App() {
    var page by remember { mutableStateOf(Page.Home) }
    var selectedTrack by remember { mutableStateOf(demoTracks.first()) }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Background,
            surface = Panel,
            primary = Violet,
            secondary = Blue,
            onBackground = Color.White,
            onSurface = Color.White
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Background
        ) {
            androidx.compose.foundation.layout.BoxWithConstraints {
                val desktop = maxWidth >= 700.dp
                if (desktop) {
                    Row(Modifier.fillMaxSize()) {
                        Sidebar(page = page, onNavigate = { page = it })
                        Column(Modifier.weight(1f).fillMaxSize()) {
                            MainContent(
                                page = page,
                                selectedTrack = selectedTrack,
                                onSelectTrack = {
                                    selectedTrack = it
                                    page = Page.NowPlaying
                                },
                                onNavigate = { page = it }
                            )
                            MiniPlayer(
                                track = selectedTrack,
                                onOpen = { page = Page.NowPlaying }
                            )
                        }
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        MainContent(
                            page = page,
                            selectedTrack = selectedTrack,
                            onSelectTrack = {
                                selectedTrack = it
                                page = Page.NowPlaying
                            },
                            onNavigate = { page = it }
                        )
                        MiniPlayer(
                            track = selectedTrack,
                            onOpen = { page = Page.NowPlaying }
                        )
                        BottomNavigation(page = page, onNavigate = { page = it })
                    }
                }
            }
        }
    }
}

@Composable
private fun Sidebar(page: Page, onNavigate: (Page) -> Unit) {
    Column(
        Modifier.width(220.dp).fillMaxSize()
            .background(Color(0xFF0E1020))
            .padding(18.dp)
    ) {
        Brand()
        Spacer(Modifier.height(36.dp))
        Page.entries.forEach { item ->
            NavItem(item, selected = page == item, onClick = { onNavigate(item) })
        }
        Spacer(Modifier.weight(1f))
        Text("OFFLINE FIRST  •  VERSION 0.1", color = Muted, fontSize = 10.sp)
    }
}

@Composable
private fun MainContent(
    page: Page,
    selectedTrack: DemoTrack,
    onSelectTrack: (DemoTrack) -> Unit,
    onNavigate: (Page) -> Unit
) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 18.dp)
    ) {
        if (page != Page.NowPlaying) {
            Brand()
            Spacer(Modifier.height(24.dp))
        }
        when (page) {
            Page.Home -> HomeScreen(onSelectTrack, onNavigate)
            Page.Library -> LibraryScreen(onSelectTrack)
            Page.Search -> SearchScreen(onSelectTrack)
            Page.NowPlaying -> NowPlayingScreen(selectedTrack)
            Page.Settings -> SettingsScreen()
        }
    }
}

@Composable
private fun Brand() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(38.dp).background(
                Brush.linearGradient(listOf(Violet, Blue)),
                RoundedCornerShape(13.dp)
            ),
            contentAlignment = Alignment.Center
        ) {
            Text("S", fontSize = 23.sp, fontWeight = FontWeight.Black, color = Color.White)
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text("SAMYAR PLAYER", fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Text("FEEL EVERY BEAT", color = Muted, fontSize = 9.sp, letterSpacing = 2.sp)
        }
    }
}

@Composable
private fun PageTitle(title: String, subtitle: String) {
    Text(title, fontSize = 28.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(4.dp))
    Text(subtitle, color = Muted, fontSize = 13.sp)
    Spacer(Modifier.height(20.dp))
}

@Composable
private fun HomeScreen(
    onSelectTrack: (DemoTrack) -> Unit,
    onNavigate: (Page) -> Unit
) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            PageTitle("Your sound. Your space.", "Your music stays yours.")
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = PanelAlt)
            ) {
                Box(
                    Modifier.fillMaxWidth()
                        .background(Brush.linearGradient(listOf(Color(0xFF38206F), Color(0xFF123C5C))))
                        .padding(22.dp)
                ) {
                    Column {
                        Text("MADE FOR YOUR MUSIC", color = Color(0xFFD9CCFF), fontSize = 10.sp, letterSpacing = 2.sp)
                        Spacer(Modifier.height(10.dp))
                        Text("Every beat,\nbeautifully played.", fontSize = 27.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = { onNavigate(Page.Library) },
                            colors = ButtonDefaults.buttonColors(containerColor = Violet)
                        ) { Text("Open Library") }
                    }
                }
            }
        }
        item { SectionHeader("Recently played", "YOUR LIBRARY") }
        items(demoTracks.take(3)) { track ->
            TrackRow(track, onClick = { onSelectTrack(track) })
        }
        item {
            Text(
                "Demo content is shown until your local music library is connected.",
                color = Muted,
                fontSize = 11.sp,
                modifier = Modifier.padding(vertical = 12.dp)
            )
        }
    }
}

@Composable
private fun LibraryScreen(onSelectTrack: (DemoTrack) -> Unit) {
    Column {
        PageTitle("Your Library", "Music stored on this device")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallPill("Songs")
            SmallPill("Albums")
            SmallPill("Artists")
            SmallPill("Playlists")
        }
        Spacer(Modifier.height(18.dp))
        demoTracks.forEach { TrackRow(it, onClick = { onSelectTrack(it) }) }
        Spacer(Modifier.height(12.dp))
        Text("Local file scanning will be implemented in Phase 2.", color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun SearchScreen(onSelectTrack: (DemoTrack) -> Unit) {
    Column {
        PageTitle("Search", "Find music in your collection")
        Card(
            colors = CardDefaults.cardColors(containerColor = PanelAlt),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text("⌕   Search songs, artists, albums…", color = Muted, modifier = Modifier.fillMaxWidth().padding(17.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text("SUGGESTED", color = Muted, fontSize = 10.sp, letterSpacing = 2.sp)
        Spacer(Modifier.height(10.dp))
        demoTracks.forEach { TrackRow(it, onClick = { onSelectTrack(it) }) }
        Text("Search functionality will be connected to the local index in Phase 2.", color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun NowPlayingScreen(track: DemoTrack) {
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        PageTitle("Now Playing", "A little more room for the music")
        AlbumArt(track, Modifier.size(220.dp))
        Spacer(Modifier.height(25.dp))
        Text(track.title, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Text(track.artist, color = Muted)
        Spacer(Modifier.height(24.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("1:24", color = Muted, fontSize = 11.sp)
            Box(
                Modifier.weight(1f).padding(horizontal = 12.dp).height(5.dp)
                    .background(PanelAlt, CircleShape)
            ) {
                Box(Modifier.fillMaxWidth(0.38f).height(5.dp).background(Violet, CircleShape))
            }
            Text(track.duration, color = Muted, fontSize = 11.sp)
        }
        Spacer(Modifier.height(25.dp))
        Text("◀       ▶       ▶", fontSize = 27.sp, color = Color.White)
        Spacer(Modifier.height(12.dp))
        Text("Playback engine will be added in Phase 2.", color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun SettingsScreen() {
    Column {
        PageTitle("Settings", "Make SAMYAR PLAYER yours")
        SettingRow("Appearance", "Premium Dark · Violet / Blue")
        SettingRow("Audio", "Audio options will be available in a later phase")
        SettingRow("Privacy", "Local-first · No account required")
        SettingRow("Storage", "Device storage management")
        SettingRow("About", "SAMYAR PLAYER 0.1.0")
    }
}

@Composable
private fun MiniPlayer(track: DemoTrack, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Color(0xFF17192A))
            .clickable(onClick = onOpen).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumArt(track, Modifier.size(42.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Text(track.artist, color = Muted, fontSize = 11.sp)
        }
        Text("▶", color = Color.White, fontSize = 20.sp)
    }
}

@Composable
private fun BottomNavigation(page: Page, onNavigate: (Page) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Color(0xFF0E1020)).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        listOf(Page.Home, Page.Library, Page.Search, Page.Settings).forEach {
            Column(
                Modifier.clickable { onNavigate(it) }.padding(5.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    when (it) {
                        Page.Home -> "⌂"
                        Page.Library -> "▤"
                        Page.Search -> "⌕"
                        else -> "⚙"
                    },
                    color = if (page == it) Violet else Muted,
                    fontSize = 19.sp
                )
                Text(it.label, color = if (page == it) Color.White else Muted, fontSize = 9.sp)
            }
        }
    }
}

@Composable
private fun NavItem(item: Page, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp)
            .background(if (selected) Color(0xFF282044) else Color.Transparent, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(if (selected) "●" else "○", color = if (selected) Violet else Muted)
        Spacer(Modifier.width(12.dp))
        Text(item.label, color = if (selected) Color.White else Muted, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
private fun TrackRow(track: DemoTrack, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumArt(track, Modifier.size(48.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(track.artist, color = Muted, fontSize = 11.sp)
        }
        Text(track.duration, color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun AlbumArt(track: DemoTrack, modifier: Modifier = Modifier) {
    Box(
        modifier.background(
            Brush.linearGradient(listOf(track.color, Color(0xFF151727))),
            RoundedCornerShape(14.dp)
        ),
        contentAlignment = Alignment.Center
    ) {
        Text("♪", fontSize = 30.sp, color = Color.White.copy(alpha = 0.9f))
    }
}

@Composable
private fun SectionHeader(title: String, eyebrow: String) {
    Column {
        Text(eyebrow, color = Muted, fontSize = 9.sp, letterSpacing = 2.sp)
        Text(title, fontSize = 19.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SmallPill(label: String) {
    Box(
        Modifier.background(PanelAlt, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(label, fontSize = 11.sp, color = Color.White)
    }
}

@Composable
private fun SettingRow(title: String, description: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 13.dp)) {
        Text(title, fontWeight = FontWeight.SemiBold)
        Text(description, color = Muted, fontSize = 11.sp)
    }
}
