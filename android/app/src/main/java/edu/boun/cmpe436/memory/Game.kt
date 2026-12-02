package edu.boun.cmpe436.memory

import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class Screen { HOME, LOBBY, GAME, RESULT }

data class PlayerInfo(val id: Int, val name: String, val score: Int)

// What the phone knows about one card. symbol == null means face down.
data class CardView(
    val symbol: String? = null,
    val holder: Int = 0,       // player holding it face up, 0 = nobody
    val collectedBy: Int = 0,  // player who found the pair, 0 = not found yet
)

// All state shown on screen. The phone never decides anything itself: it
// sends commands and applies the events the server sends back, in order.
// Every change happens on the UI thread (server lines are posted to it).
class Game(private val prefs: SharedPreferences, val sounds: Sounds) {
    private val ui = Handler(Looper.getMainLooper())
    private var conn: Connection? = null

    var screen by mutableStateOf(Screen.HOME)
    var name by mutableStateOf(prefs.getString("name", "") ?: "")
    var server by mutableStateOf(prefs.getString("server", "192.168.") ?: "")
    var joinCode by mutableStateOf("")
    var busy by mutableStateOf(false)
    var error by mutableStateOf("")

    var myId by mutableIntStateOf(0)
    var roomCode by mutableStateOf("")
    var hostId by mutableIntStateOf(0)
    var players by mutableStateOf(listOf<PlayerInfo>())

    val cards = mutableStateListOf<CardView>()
    var timeLeft by mutableIntStateOf(0)
    var status by mutableStateOf("")
    var lockedUntil by mutableLongStateOf(0L)  // SystemClock.uptimeMillis() based
    var frozenUntil by mutableLongStateOf(0L)
    var peekUntil by mutableLongStateOf(0L)
    var peek by mutableStateOf(mapOf<Int, String>())

    val isHost get() = myId != 0 && myId == hostId

    // ------------------------------------------------------------ actions

    fun createRoom() = connectAnd("CREATE")

    fun joinRoom() {
        val code = joinCode.trim().uppercase()
        if (code.length != 4) {
            error = "Room codes have 4 letters"
            return
        }
        connectAnd("JOIN $code")
    }

    fun start() = conn?.send("START")

    fun flip(index: Int) = conn?.send("FLIP $index")

    fun backToLobby() {
        status = ""
        screen = Screen.LOBBY
    }

    fun leave() {
        conn?.send("LEAVE")
        disconnect()
    }

    private fun connectAnd(command: String) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            error = "Enter your name"
            return
        }
        val (host, port) = parseServer(server.trim()) ?: run {
            error = "Server address looks wrong (example: 192.168.1.20)"
            return
        }
        prefs.edit().putString("name", cleanName).putString("server", server.trim()).apply()
        disconnect()
        error = ""
        busy = true
        lateinit var c: Connection
        c = Connection(
            host, port,
            onLine = { line -> ui.post { if (conn === c) handle(line) } },
            onClosed = { reason -> ui.post { if (conn === c) lostConnection(reason) } },
        )
        conn = c
        c.send("HELLO $cleanName")
        c.send(command)
    }

    private fun disconnect() {
        conn?.close()
        conn = null
        busy = false
        screen = Screen.HOME
        myId = 0
        roomCode = ""
        players = listOf()
    }

    private fun lostConnection(reason: String) {
        disconnect()
        error = reason
    }

    private fun parseServer(text: String): Pair<String, Int>? {
        if (text.isEmpty()) return null
        val parts = text.split(":")
        val port = if (parts.size > 1) parts[1].toIntOrNull() ?: return null else 5050
        return parts[0] to port
    }

    // ----------------------------------------------------- server events

    private fun handle(line: String) {
        val w = line.split(" ")
        when (w[0]) {
            "WELCOME" -> myId = w[1].toInt()
            "ROOM" -> {
                roomCode = w[1]
                hostId = w[2].toInt()
                busy = false
                if (screen == Screen.HOME) {
                    status = ""
                    screen = Screen.LOBBY
                }
            }
            "PLAYERS" -> players = parsePlayers(w.getOrElse(1) { "" })
            "STARTED" -> {
                val n = w[1].toInt() * w[2].toInt()
                cards.clear()
                repeat(n) { cards.add(CardView()) }
                timeLeft = w[3].toInt()
                lockedUntil = 0
                frozenUntil = 0
                peekUntil = 0
                status = "Go! Find pairs before the others do."
                screen = Screen.GAME
                sounds.play(Sfx.START)
            }
            "REVEAL" -> {
                val i = w[2].toInt()
                cards[i] = cards[i].copy(symbol = w[3], holder = w[4].toInt())
                // Sound rule: our own actions and things done to us are loud and clear,
                // rivals' events use other, quieter sounds. Rival flips make no sound.
                if (w[4].toInt() == myId) sounds.play(Sfx.FLIP)
            }
            "HIDE" -> for (k in 2 until w.size) {
                val i = w[k].toInt()
                cards[i] = CardView()
            }
            "MATCH" -> {
                val a = w[2].toInt()
                val b = w[3].toInt()
                val who = w[4].toInt()
                cards[a] = cards[a].copy(holder = 0, collectedBy = who)
                cards[b] = cards[b].copy(holder = 0, collectedBy = who)
                val power = Symbols.powerName(cards[a].symbol)
                status = if (power != null) "${nameOf(who)} used $power!" else "${nameOf(who)} found a pair"
                if (who == myId) sounds.play(Sfx.MATCH) else sounds.play(Sfx.RIVAL_MATCH, 0.8f)
            }
            "LOCK" -> if (w[2].toInt() == myId) {
                lockedUntil = SystemClock.uptimeMillis() + w[3].toLong()
                status = "Wrong pair! Wait a moment."
                sounds.play(Sfx.WRONG, 0.8f, delayMs = 350)
            }
            "FREEZE" -> {
                val who = w[2].toInt()
                if (who == myId) frozenUntil = SystemClock.uptimeMillis() + w[3].toLong()
                status = if (who == myId) "You are frozen!" else "${nameOf(who)} is frozen"
                sounds.play(Sfx.FREEZE, if (who == myId) 1f else 0.35f)
            }
            "STEAL" -> {
                val from = w[2].toInt()
                val to = w[3].toInt()
                status = "${nameOf(to)} stole a pair from ${nameOf(from)}"
                when (myId) {
                    to -> sounds.play(Sfx.STEAL)
                    from -> sounds.play(Sfx.STOLEN)
                    else -> sounds.play(Sfx.STEAL, 0.3f)
                }
            }
            "PEEK" -> {
                val map = HashMap<Int, String>()
                for (item in w.getOrElse(2) { "" }.split(",")) {
                    val kv = item.split(":")
                    if (kv.size == 2) map[kv[0].toInt()] = kv[1]
                }
                peek = map
                peekUntil = SystemClock.uptimeMillis() + w[1].toLong()
                status = "Peek! Remember fast."
                sounds.play(Sfx.PEEK)
            }
            "SCORE" -> {
                val scores = HashMap<Int, Int>()
                for (item in w.getOrElse(2) { "" }.split(",")) {
                    val kv = item.split(":")
                    if (kv.size == 2) scores[kv[0].toInt()] = kv[1].toInt()
                }
                players = players.map { it.copy(score = scores[it.id] ?: it.score) }
            }
            "TIME" -> timeLeft = w[1].toInt()
            "END" -> {
                players = parsePlayers(w.getOrElse(1) { "" })
                screen = Screen.RESULT
                sounds.play(Sfx.END)
            }
            "REJECT" -> status = when (w[2]) {
                "TAKEN" -> { sounds.play(Sfx.TAKEN); "Too late, someone else has that card" }
                "LOCKED" -> "Locked after a wrong pair"
                "FROZEN" -> "You are frozen"
                "BUSY" -> "You already have two cards open"
                else -> "Not now"
            }
            "ERROR" -> {
                val msg = errorText(w.getOrElse(1) { "" })
                if (roomCode.isEmpty()) lostConnection(msg) else status = msg
            }
        }
    }

    private fun parsePlayers(text: String): List<PlayerInfo> =
        text.split(",").filter { it.isNotEmpty() }.map {
            val p = it.split(":")
            PlayerInfo(p[0].toInt(), p[1], p[2].toInt())
        }

    fun nameOf(id: Int) = if (id == myId) "You" else players.find { it.id == id }?.name ?: "Someone"

    fun colorIndexOf(id: Int) = players.indexOfFirst { it.id == id }

    private fun errorText(code: String) = when (code) {
        "NO_SUCH_ROOM" -> "No room with that code"
        "ROOM_FULL" -> "That room is full"
        "MATCH_RUNNING" -> "A match is already running in that room"
        "NOT_HOST" -> "Only the host can do that"
        else -> if (code.startsWith("NEED_")) "Need at least ${code.split("_")[1]} players" else code
    }
}
