package com.samyar.player

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent

class MainActivity : ComponentActivity() {
    private lateinit var musicPlatform: MusicPlatform

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        musicPlatform = createMusicPlatform(this@MainActivity)
        setContent { PlayerApp(musicPlatform) }
    }

    @Deprecated("Deprecated in Android API; retained for the platform permission callback")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 8123 && grantResults.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            musicPlatform.refreshLibrary()
        }
    }
}
