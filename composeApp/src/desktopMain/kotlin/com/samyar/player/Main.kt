package com.samyar.player

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.remember
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "SAMYAR PLAYER",
        icon = painterResource("icon.png"),
        state = rememberWindowState(size = DpSize(1360.dp, 860.dp))
    ) {
        window.minimumSize = java.awt.Dimension(1024, 680)
        val musicPlatform = remember { createMusicPlatform() }
        PlayerApp(musicPlatform)
    }
}
