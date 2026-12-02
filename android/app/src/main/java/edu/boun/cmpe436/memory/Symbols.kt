package edu.boun.cmpe436.memory

import androidx.compose.ui.graphics.Color

// How server symbols are drawn. The server only knows names like "A" or "PEEK".
object Symbols {
    private val emoji = mapOf(
        "A" to "🍎", "B" to "🐱", "C" to "🌙", "D" to "⭐", "E" to "🎈",
        "F" to "🍕", "G" to "🚀", "H" to "🎵", "I" to "🌵",
        "PEEK" to "👁", "FREEZE" to "❄️", "STEAL" to "💰",
    )

    fun emoji(symbol: String?) = emoji[symbol] ?: "?"

    fun powerName(symbol: String?) = when (symbol) {
        "PEEK" -> "PEEK"
        "FREEZE" -> "FREEZE"
        "STEAL" -> "STEAL"
        else -> null
    }

    // One color per player, in the order they joined the room.
    val playerColors = listOf(
        Color(0xFFE4572E), // red
        Color(0xFF29A36A), // green
        Color(0xFF3F7CEC), // blue
        Color(0xFFB45FD6), // purple
    )

    fun playerColor(index: Int) = if (index < 0) Color.Gray else playerColors[index % playerColors.size]
}
