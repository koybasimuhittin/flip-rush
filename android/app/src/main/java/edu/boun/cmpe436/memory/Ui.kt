package edu.boun.cmpe436.memory

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val Navy = Color(0xFF2B3A67)
private val Gold = Color(0xFFF2B84B)
private val Paper = Color(0xFFF6F1E7)
private val Danger = Color(0xFFC62828)

@Composable
fun App(game: Game) {
    MaterialTheme(colorScheme = lightColorScheme(primary = Navy, secondary = Gold, background = Paper)) {
        Surface(Modifier.fillMaxSize(), color = Paper) {
            Box(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                when (game.screen) {
                    Screen.HOME -> HomeScreen(game)
                    Screen.LOBBY -> LobbyScreen(game)
                    Screen.GAME -> GameScreen(game)
                    Screen.RESULT -> ResultScreen(game)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ home

@Composable
private fun HomeScreen(game: Game) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        Logo()
        Text("Flip Rush", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Navy)
        Text("No turns. Everyone flips at once.", color = Color.DarkGray, textAlign = TextAlign.Center)

        Section("YOU") {
            OutlinedTextField(
                value = game.name, onValueChange = { game.name = it.take(12) },
                label = { Text("Your name") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = game.server, onValueChange = { game.server = it },
                label = { Text("Server address (laptop IP)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Section("NEW GAME") {
            Button(
                onClick = { game.createRoom() }, enabled = !game.busy,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text("Create a room", fontSize = 17.sp) }
        }

        Section("JOIN A FRIEND") {
            OutlinedTextField(
                value = game.joinCode, onValueChange = { game.joinCode = it.uppercase().take(4) },
                placeholder = {
                    Text("CODE", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                        fontSize = 26.sp, letterSpacing = 8.sp, color = Color.LightGray)
                },
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(
                    fontSize = 26.sp, letterSpacing = 8.sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center, color = Navy,
                ),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                modifier = Modifier.width(220.dp),
            )
            Button(
                onClick = { game.joinRoom() }, enabled = !game.busy,
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Navy),
                modifier = Modifier.width(130.dp).height(42.dp),
            ) { Text("Join", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        }

        if (game.busy) Text("Connecting…", color = Navy)
        if (game.error.isNotEmpty()) Text(game.error, color = Danger, textAlign = TextAlign.Center)
    }
}

// Three small cards: face down, face up, face down.
@Composable
private fun Logo() {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        LogoCard("?", Navy, Gold, -8f)
        LogoCard("⭐", Color.White, Navy, 0f)
        LogoCard("?", Navy, Gold, 8f)
    }
}

@Composable
private fun LogoCard(text: String, bg: Color, fg: Color, angle: Float) {
    Box(
        Modifier.size(width = 46.dp, height = 60.dp).rotate(angle)
            .background(bg, RoundedCornerShape(8.dp))
            .border(2.dp, Navy, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 24.sp, color = fg, fontWeight = FontWeight.Bold) }
}

// A white rounded box with a small title, used to group the home screen.
@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(16.dp)).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.Gray,
            letterSpacing = 1.5.sp, modifier = Modifier.fillMaxWidth(),
        )
        content()
    }
}

// ----------------------------------------------------------------- lobby

@Composable
private fun LobbyScreen(game: Game) {
    BackHandler { game.leave() }
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Text("Room code", color = Color.Gray)
        Text(game.roomCode, fontSize = 56.sp, fontWeight = FontWeight.Bold, letterSpacing = 8.sp, color = Navy)
        Text("Share this code with your friends", color = Color.Gray)
        Spacer(Modifier.height(16.dp))

        game.players.forEachIndexed { i, p ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(Modifier.size(16.dp).background(Symbols.playerColor(i), CircleShape))
                Spacer(Modifier.width(12.dp))
                var label = p.name
                if (p.id == game.myId) label += " (you)"
                if (p.id == game.hostId) label += " · host"
                Text(label, fontSize = 20.sp)
            }
        }
        Text("${game.players.size} / 4 players", color = Color.Gray)
        Spacer(Modifier.weight(1f))

        if (game.status.isNotEmpty()) Text(game.status, color = Danger)
        if (game.isHost) {
            Button(onClick = { game.start() }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text("Start match", fontSize = 18.sp)
            }
        } else {
            Text("Waiting for the host to start…", color = Navy)
        }
        TextButton(onClick = { game.leave() }) { Text("Leave room") }
    }
}

// ------------------------------------------------------------------ game

@Composable
private fun GameScreen(game: Game) {
    BackHandler { game.leave() }
    // A clock for the lock / freeze / peek countdowns.
    var now by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = SystemClock.uptimeMillis()
            delay(100)
        }
    }
    val frozen = now < game.frozenUntil
    val locked = now < game.lockedUntil
    val peeking = now < game.peekUntil

    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("⏱ ${game.timeLeft}s", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Navy)
            Spacer(Modifier.weight(1f))
            Text("Room ${game.roomCode}", color = Color.Gray)
            TextButton(onClick = { game.leave() }) { Text("Leave") }
        }
        Scoreboard(game)

        val statusText = when {
            frozen -> "❄️ Frozen %.1fs".format((game.frozenUntil - now) / 1000.0)
            locked -> "🔒 Locked %.1fs".format((game.lockedUntil - now) / 1000.0)
            else -> game.status
        }
        Text(
            statusText, fontSize = 16.sp, maxLines = 1,
            color = if (frozen || locked) Danger else Color.DarkGray,
            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
        )

        // 24 cards shown as 6 rows of 4, stretched to fill the free space.
        val columns = 4
        val blocked = frozen || locked
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f).alpha(if (blocked) 0.6f else 1f),
        ) {
            for (r in 0 until (game.cards.size + columns - 1) / columns) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    for (c in 0 until columns) {
                        val i = r * columns + c
                        Box(Modifier.weight(1f).fillMaxSize()) {
                            if (i < game.cards.size)
                                CardTile(game, i, game.cards[i], if (peeking) game.peek[i] else null)
                        }
                    }
                }
            }
        }
        Text(
            "👁 see all cards   ❄️ freeze top rival   💰 steal from top rival",
            fontSize = 12.sp, color = Color.Gray, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Scoreboard(game: Game) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        game.players.forEachIndexed { i, p ->
            Box(
                Modifier.weight(1f)
                    .background(Symbols.playerColor(i), RoundedCornerShape(8.dp))
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "${if (p.id == game.myId) "You" else p.name} ${p.score}",
                    color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun CardTile(game: Game, index: Int, card: CardView, peekSymbol: String?) {
    val shape = RoundedCornerShape(10.dp)
    val base = Modifier.fillMaxSize()
    when {
        card.collectedBy != 0 -> Box(
            base.background(Symbols.playerColor(game.colorIndexOf(card.collectedBy)).copy(alpha = 0.25f), shape),
            contentAlignment = Alignment.Center,
        ) { Text(Symbols.emoji(card.symbol), fontSize = 26.sp, modifier = Modifier.alpha(0.35f)) }

        card.symbol != null -> Box(
            base.background(Color.White, shape)
                .border(4.dp, Symbols.playerColor(game.colorIndexOf(card.holder)), shape),
            contentAlignment = Alignment.Center,
        ) { Text(Symbols.emoji(card.symbol), fontSize = 32.sp) }

        else -> Box(
            base.background(if (peekSymbol != null) Navy.copy(alpha = 0.55f) else Navy, shape)
                .clickable { game.flip(index) },
            contentAlignment = Alignment.Center,
        ) {
            if (peekSymbol != null) Text(Symbols.emoji(peekSymbol), fontSize = 28.sp)
            else Text("?", fontSize = 26.sp, color = Gold, fontWeight = FontWeight.Bold)
        }
    }
}

// ---------------------------------------------------------------- result

@Composable
private fun ResultScreen(game: Game) {
    BackHandler { game.leave() }
    val ranking = game.players.sortedByDescending { it.score }
    val best = ranking.firstOrNull()?.score ?: 0
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Text("Match over", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Navy)
        Spacer(Modifier.height(12.dp))
        ranking.forEachIndexed { rank, p ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(if (p.score == best) "🏆" else "${rank + 1}.", fontSize = 24.sp, modifier = Modifier.width(48.dp))
                Box(Modifier.size(14.dp).background(Symbols.playerColor(game.colorIndexOf(p.id)), CircleShape))
                Spacer(Modifier.width(10.dp))
                Text(if (p.id == game.myId) "${p.name} (you)" else p.name, fontSize = 20.sp, modifier = Modifier.weight(1f))
                Text("${p.score}", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.weight(1f))
        Button(onClick = { game.backToLobby() }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Text("Back to lobby", fontSize = 18.sp)
        }
        TextButton(onClick = { game.leave() }) { Text("Leave room") }
    }
}
