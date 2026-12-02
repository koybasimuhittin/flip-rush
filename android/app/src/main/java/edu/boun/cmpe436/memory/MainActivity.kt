package edu.boun.cmpe436.memory

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent

class MainActivity : ComponentActivity() {
    private lateinit var game: Game

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        game = Game(getSharedPreferences("memory", MODE_PRIVATE))
        setContent { App(game) }
    }

    override fun onDestroy() {
        if (isFinishing) game.leave()
        super.onDestroy()
    }
}
