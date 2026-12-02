package edu.boun.cmpe436.memory

import androidx.compose.ui.graphics.Color

// Server symbol -> emoji, and one color per player (in join order).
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

    val playerColors = listOf(
        Color(0xFFE4572E),
        Color(0xFF29A36A),
        Color(0xFF3F7CEC),
        Color(0xFFB45FD6),
    )

    fun playerColor(index: Int) = if (index < 0) Color.Gray else playerColors[index % playerColors.size]
}
