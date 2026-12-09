package edu.boun.cmpe436.memory

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent

class MainActivity : ComponentActivity() {
    private lateinit var game: Game
    private lateinit var sounds: Sounds

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("memory", MODE_PRIVATE)
        sounds = Sounds(this, prefs)
        val room = Intent(this, RoomService::class.java)
        game = Game(prefs, sounds, onRoom = { inRoom -> if (inRoom) startService(room) else stopService(room) })
        setContent { App(game) }
    }

    override fun onResume() {
        super.onResume()
        sounds.onResume()
    }

    override fun onPause() {
        sounds.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        if (isFinishing) game.leave()
        sounds.release()
        super.onDestroy()
    }
}
