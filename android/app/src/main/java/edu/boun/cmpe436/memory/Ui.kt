package edu.boun.cmpe436.memory

import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.unit.Dp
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { AudioToggles(game) }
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
            NavyButton("Create a room", { game.createRoom() }, Modifier.fillMaxWidth(), enabled = !game.busy)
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
            GoldButton("Join", { game.joinRoom() }, Modifier.width(130.dp), enabled = !game.busy, height = 42.dp)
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { AudioToggles(game) }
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
            GoldButton("Start match", { game.start() }, Modifier.fillMaxWidth(), height = 56.dp)
        } else {
            Text("Waiting for the host to start…", color = Navy)
        }
        QuietButton("Leave room", { game.leave() })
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
            Image(painterResource(R.drawable.ic_timer), contentDescription = "Time left", modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(6.dp))
            Text("${game.timeLeft}s", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Navy)
            Spacer(Modifier.weight(1f))
            Text(game.roomCode, color = Color.Gray, fontSize = 13.sp, letterSpacing = 2.sp)
            Spacer(Modifier.width(8.dp))
            AudioToggles(game)
            Spacer(Modifier.width(6.dp))
            QuietButton("Leave", { game.leave() }, small = true)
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
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Text("Match over", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Navy)
        Spacer(Modifier.height(12.dp))
        ranking.forEach { p ->
            // Same score = same place (two players with 7 points are both 1st).
            val place = 1 + ranking.count { it.score > p.score }
            val winner = place == 1
            Row(
                Modifier.fillMaxWidth()
                    .background(Color.White, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Every row starts with a badge of the same size, so numbers and cups line up.
                Box(
                    Modifier.size(38.dp)
                        .background(if (winner) Gold else Paper, CircleShape)
                        .border(2.dp, Navy, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (winner) Image(painterResource(R.drawable.ic_trophy), "Winner", Modifier.size(24.dp))
                    else Text("$place", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Navy)
                }
                Spacer(Modifier.width(12.dp))
                Box(Modifier.size(12.dp).background(Symbols.playerColor(game.colorIndexOf(p.id)), CircleShape))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (p.id == game.myId) "${p.name} (you)" else p.name,
                    fontSize = 19.sp, color = Color.Black, modifier = Modifier.weight(1f),
                )
                Text("${p.score}", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Navy)
            }
        }
        Spacer(Modifier.weight(1f))
        NavyButton("Back to lobby", { game.backToLobby() }, Modifier.fillMaxWidth(), height = 56.dp)
        QuietButton("Leave room", { game.leave() })
    }
}

// ---------------------------------------------------------------- buttons
// All buttons use the app palette: navy (main action), gold (join / start),
// and a quiet navy outline for leaving and small toggles.

private val ButtonShape = RoundedCornerShape(14.dp)

@Composable
private fun NavyButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, height: Dp = 52.dp,
) {
    Button(
        onClick = onClick, enabled = enabled, shape = ButtonShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = Navy, contentColor = Color.White,
            disabledContainerColor = Navy.copy(alpha = 0.4f), disabledContentColor = Color.White,
        ),
        modifier = modifier.height(height),
    ) { Text(text, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun GoldButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, height: Dp = 52.dp,
) {
    Button(
        onClick = onClick, enabled = enabled, shape = ButtonShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = Gold, contentColor = Navy,
            disabledContainerColor = Gold.copy(alpha = 0.4f), disabledContentColor = Navy,
        ),
        modifier = modifier.height(height),
    ) { Text(text, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, small: Boolean = false) {
    if (small) {
        // Small "Leave" in the game bar: a navy pill, same look as the round switches next to it.
        Button(
            onClick = onClick, shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = Color.White),
            contentPadding = PaddingValues(horizontal = 14.dp),
            modifier = modifier.height(38.dp),
        ) { Text(text, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
    } else {
        // "Leave room": white with a navy outline, so it stays below the main button.
        OutlinedButton(
            onClick = onClick, shape = ButtonShape,
            border = BorderStroke(2.dp, Navy),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = Navy),
            contentPadding = PaddingValues(horizontal = 20.dp),
            modifier = modifier.height(44.dp),
        ) { Text(text, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
    }
}

// Two round switches with our own icons (res/drawable/ic_music_* and ic_sound_*):
// on  = navy circle, white symbol, gold detail
// off = white circle with navy outline, faded symbol, crossed out
@Composable
private fun AudioToggles(game: Game) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        RoundToggle(game.sounds.musicOn, R.drawable.ic_music_on, R.drawable.ic_music_off, "Music") {
            game.sounds.toggleMusic()
        }
        RoundToggle(game.sounds.effectsOn, R.drawable.ic_sound_on, R.drawable.ic_sound_off, "Sound effects") {
            game.sounds.toggleEffects()
        }
    }
}

@Composable
private fun RoundToggle(on: Boolean, onIcon: Int, offIcon: Int, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(38.dp)
            .background(if (on) Navy else Color.White, CircleShape)
            .border(1.5.dp, if (on) Navy else Navy.copy(alpha = 0.45f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(if (on) onIcon else offIcon),
            contentDescription = "$label ${if (on) "on" else "off"}",
            modifier = Modifier.size(22.dp),
        )
    }
}
