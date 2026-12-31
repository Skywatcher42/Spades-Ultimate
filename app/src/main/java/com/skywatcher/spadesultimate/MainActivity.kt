package com.skywatcher.spadesultimate

import android.os.Bundle
import android.content.Context
import android.media.AudioManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.ToneGenerator
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

private val Felt = Color(0xFF0B3028)
private val FeltLight = Color(0xFF14513F)
private val Gold = Color(0xFFE2B65E)
private val Cream = Color(0xFFF7F1E5)
private val Muted = Color(0xFFB7C9C0)
private val RedInk = Color(0xFFB32636)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Gold, secondary = Color(0xFF9BC7A7),
                    background = Felt, surface = Color(0xFF153D32),
                    onSurface = Cream
                )
            ) { SpadesGame() }
        }
    }
}

private class AmbientMusic {
    private val sampleRate = 22050
    private val samples: ShortArray = createLoop()
    private val track: AudioTrack = AudioTrack.Builder()
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
        )
        .setAudioFormat(
            AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
        )
        .setBufferSizeInBytes(samples.size * 2)
        .setTransferMode(AudioTrack.MODE_STATIC)
        .build()

    init {
        track.write(samples, 0, samples.size)
        track.setLoopPoints(0, samples.size, -1)
        track.setVolume(0.18f)
    }

    fun play() {
        if (track.playState != AudioTrack.PLAYSTATE_PLAYING) track.play()
    }

    fun pause() {
        if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.pause()
    }

    fun release() {
        track.stop()
        track.release()
    }

    private fun createLoop(): ShortArray {
        val melody = doubleArrayOf(
            261.63, 329.63, 392.00, 329.63, 293.66, 349.23, 440.00, 349.23,
            261.63, 329.63, 392.00, 493.88, 440.00, 392.00, 329.63, 261.63
        )
        val samplesPerNote = (sampleRate * 0.34).toInt()
        val output = ShortArray(samplesPerNote * melody.size)
        for (noteIndex in melody.indices) {
            val frequency = melody[noteIndex]
            for (i in 0 until samplesPerNote) {
                val t = i.toDouble() / sampleRate
                val envelope = minOf(1.0, t * 18.0) * exp(-t * 2.1)
                val fundamental = sin(2.0 * PI * frequency * t)
                val harmonic = sin(2.0 * PI * frequency * 2.0 * t) * 0.22
                val value = ( (fundamental + harmonic) * envelope * 4200.0 ).toInt()
                output[noteIndex * samplesPerNote + i] = value.coerceIn(-32768, 32767).toShort()
            }
        }
        return output
    }
}

private enum class Suit(val symbol: String, val isRed: Boolean) {
    CLUBS("♣", false), DIAMONDS("♦", true), HEARTS("♥", true), SPADES("♠", false)
}
private data class PlayingCard(val suit: Suit, val rank: Int) {
    val face: String get() = when (rank) {
        14 -> "A"; 13 -> "K"; 12 -> "Q"; 11 -> "J"; else -> rank.toString()
    }
    val label: String get() = face + suit.symbol
}
private data class Played(val player: Int, val card: PlayingCard)
private enum class Stage { BIDDING, PLAYING, ROUND_OVER, MATCH_OVER }
private enum class GameMode { PARTNERSHIP, INDIVIDUAL }
private data class MatchState(
    val round: Int,
    val hands: List<List<PlayingCard>>,
    val bids: List<Int?>,
    val tricks: List<Int>,
    val scores: List<Int>,
    val bags: List<Int>,
    val trick: List<Played>,
    val current: Int,
    val spadesBroken: Boolean,
    val stage: Stage,
    val message: String,
    val lastWinner: Int?,
    val roundWinner: Int?,
    val mode: GameMode,
    val blindNil: List<Boolean>,
    val individualScores: List<Int>,
    val individualBags: List<Int>
)

private fun newMatch(round: Int = 1, scores: List<Int> = listOf(0, 0), bags: List<Int> = listOf(0, 0), mode: GameMode = GameMode.PARTNERSHIP, individualScores: List<Int> = listOf(0,0,0,0), individualBags: List<Int> = listOf(0,0,0,0)): MatchState {
    val deck = Suit.values().flatMap { suit -> (2..14).map { PlayingCard(suit, it) } }.shuffled()
    val hands = (0..3).map { p -> deck.subList(p * 13, p * 13 + 13).sortedWith(compareBy<PlayingCard>({ it.suit.ordinal }, { it.rank })) }
    val bids = MutableList<Int?>(4) { null }
    for (p in 1..3) bids[p] = estimateBid(hands[p])
    return MatchState(round, hands, bids, listOf(0, 0, 0, 0), scores, bags, emptyList(), 0, false,
        Stage.BIDDING, "Choose your bid. Your partner is North.", null, null, mode, listOf(false,false,false,false), individualScores, individualBags)
}
private fun estimateBid(hand: List<PlayingCard>): Int {
    val spades = hand.count { it.suit == Suit.SPADES }
    val high = hand.count { it.rank == 14 } + hand.count { it.rank == 13 && it.suit == Suit.SPADES } +
        hand.count { it.rank == 13 && it.suit != Suit.SPADES } * 0.65 +
        hand.count { it.rank == 12 && it.suit == Suit.SPADES } * 0.65
    return (high + maxOf(0, spades - 3) * 0.45).toInt().coerceIn(1, 7)
}
private fun legalCards(hand: List<PlayingCard>, trick: List<Played>, broken: Boolean): List<PlayingCard> {
    if (hand.isEmpty()) return emptyList()
    if (trick.isEmpty()) {
        val nonSpades = hand.filter { it.suit != Suit.SPADES }
        return if (!broken && nonSpades.isNotEmpty()) nonSpades else hand
    }
    val lead = trick.first().card.suit
    val follow = hand.filter { it.suit == lead }
    return if (follow.isNotEmpty()) follow else hand
}
private fun winningPlay(plays: List<Played>): Played {
    val lead = plays.first().card.suit
    return plays.maxWithOrNull(compareBy<Played>(
        { if (it.card.suit == Suit.SPADES) 2 else if (it.card.suit == lead) 1 else 0 },
        { it.card.rank }
    ))!!
}
private fun aiCard(hand: List<PlayingCard>, trick: List<Played>, broken: Boolean, player: Int): PlayingCard {
    val legal = legalCards(hand, trick, broken)
    if (trick.isEmpty()) {
        val ace = legal.filter { it.rank == 14 }
        return ace.firstOrNull() ?: legal.minWithOrNull(compareBy<PlayingCard>({ if (it.suit == Suit.SPADES) 1 else 0 }, { it.rank }))!!
    }
    val currentWinner = winningPlay(trick)
    val partnerWinning = currentWinner.player % 2 == player % 2
    val lead = trick.first().card.suit
    val canBeat = legal.filter { c ->
        val candidate = trick + Played(player, c)
        winningPlay(candidate).player == player
    }
    return if (partnerWinning) {
        legal.minWithOrNull(compareBy<PlayingCard>({ if (it.suit == Suit.SPADES) 1 else 0 }, { it.rank }))!!
    } else if (canBeat.isNotEmpty()) {
        canBeat.minWithOrNull(compareBy<PlayingCard>({ if (it.suit == Suit.SPADES) 1 else 0 }, { it.rank }))!!
    } else {
        legal.minWithOrNull(compareBy<PlayingCard>({ if (it.suit == lead) 0 else 1 }, { it.rank }))!!
    }
}
private fun play(state: MatchState, player: Int, card: PlayingCard): MatchState {
    val hand = state.hands[player]
    if (card !in legalCards(hand, state.trick, state.spadesBroken)) return state
    val hands = state.hands.toMutableList()
    hands[player] = hand - card
    val plays = state.trick + Played(player, card)
    val broken = state.spadesBroken || card.suit == Suit.SPADES
    if (plays.size < 4) {
        return state.copy(hands = hands, trick = plays, current = (player + 1) % 4, spadesBroken = broken,
            message = listOf("South", "West", "North", "East")[player] + " played " + card.label)
    }
    val winner = winningPlay(plays).player
    val tricks = state.tricks.toMutableList()
    tricks[winner] = tricks[winner] + 1
    val completed = tricks.sum()
    if (completed == 13) {
        val bids = state.bids.map { it ?: 0 }
        val newScores = state.scores.toMutableList()
        val newBags = state.bags.toMutableList()
        for (team in 0..1) {
            val members = if (team == 0) listOf(0, 2) else listOf(1, 3)
            val contract = members.map { if (bids[it] == 0) 0 else bids[it] }.sum()
            val taken = members.map { tricks[it] }.sum()
            var delta = if (contract == 0) 0 else if (taken >= contract) contract * 10 + (taken - contract) else -contract * 10
            val nilBonus = members.map { p ->
                if (bids[p] == 0) {
                    if (tricks[p] == 0) {
                        if (state.blindNil[p]) 200 else 100
                    } else {
                        if (state.blindNil[p]) -200 else -100
                    }
                } else 0
            }.sum()
            delta += nilBonus
            val over = if (contract > 0 && taken >= contract) taken - contract else 0
            newBags[team] += over
            if (newBags[team] >= 10) {
                delta -= (newBags[team] / 10) * 100
                newBags[team] %= 10
            }
            newScores[team] += delta
        }
        val newIndividualScores = state.individualScores.toMutableList()
        val newIndividualBags = state.individualBags.toMutableList()
        if (state.mode == GameMode.INDIVIDUAL) {
            for (p in 0..3) {
                val bid = bids[p]
                val takenByPlayer = tricks[p]
                val blind = state.blindNil[p]
                val delta = if (bid == 0) {
                    if (takenByPlayer == 0) { if (blind) 200 else 100 } else { if (blind) -200 else -100 }
                } else if (takenByPlayer >= bid) bid * 10 + (takenByPlayer - bid) else -bid * 10
                newIndividualScores[p] += delta
                val over = if (bid > 0 && takenByPlayer >= bid) takenByPlayer - bid else 0
                newIndividualBags[p] += over
                if (newIndividualBags[p] >= 10) {
                    newIndividualScores[p] -= (newIndividualBags[p] / 10) * 100
                    newIndividualBags[p] %= 10
                }
            }
        }
        val winnerTeam = if (state.mode == GameMode.PARTNERSHIP) {
            if (newScores[0] >= newScores[1]) 0 else 1
        } else {
            newIndividualScores.indices.maxByOrNull { newIndividualScores[it] } ?: 0
        }
        val matchComplete = if (state.mode == GameMode.PARTNERSHIP) maxOf(newScores[0], newScores[1]) >= 500
            else (newIndividualScores.maxOrNull() ?: 0) >= 500
        return state.copy(hands = hands, tricks = tricks, trick = emptyList(), spadesBroken = broken,
            stage = if (matchComplete) Stage.MATCH_OVER else Stage.ROUND_OVER, scores = newScores, bags = newBags, lastWinner = winner,
            individualScores = newIndividualScores, individualBags = newIndividualBags,
            roundWinner = winnerTeam, message = "All 13 tricks are complete.")
    }
    return state.copy(hands = hands, tricks = tricks, trick = emptyList(), current = winner,
        spadesBroken = broken, lastWinner = winner,
        message = listOf("South", "West", "North", "East")[winner] + " wins the trick.")
}

private fun resetSavedScores(prefs: android.content.SharedPreferences, mode: String) {
    val e = prefs.edit().putString("mode", mode).putInt("round", 1)
        .putInt("team_you", 0).putInt("team_opponents", 0)
        .putInt("bags_you", 0).putInt("bags_opponents", 0)
    for (i in 0..3) e.putInt("individual_score_$i", 0).putInt("individual_bags_$i", 0)
    e.apply()
}

@Composable
private fun SpadesGame() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("spades_ultimate", Context.MODE_PRIVATE) }
    var game by remember {
        mutableStateOf(
            newMatch(
                round = prefs.getInt("round", 1),
                scores = listOf(prefs.getInt("team_you", 0), prefs.getInt("team_opponents", 0)),
                bags = listOf(prefs.getInt("bags_you", 0), prefs.getInt("bags_opponents", 0)),
                mode = if (prefs.getString("mode", "PARTNERSHIP") == "INDIVIDUAL") GameMode.INDIVIDUAL else GameMode.PARTNERSHIP,
                individualScores = (0..3).map { prefs.getInt("individual_score_$it", 0) },
                individualBags = (0..3).map { prefs.getInt("individual_bags_$it", 0) }
            )
        )
    }
    var showRules by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showStats by remember { mutableStateOf(false) }
    var soundEnabled by remember { mutableStateOf(prefs.getBoolean("sound", true)) }
    var musicEnabled by remember { mutableStateOf(prefs.getBoolean("music", false)) }
    val music = remember { AmbientMusic() }
    DisposableEffect(Unit) { onDispose { music.release() } }
    LaunchedEffect(musicEnabled) { if (musicEnabled) music.play() else music.pause() }
    var humanAvatar by remember { mutableStateOf(prefs.getString("avatar", "🧑") ?: "🧑") }
    val tone = remember { ToneGenerator(AudioManager.STREAM_MUSIC, 55) }
    DisposableEffect(Unit) { onDispose { tone.release() } }
    val playSound: () -> Unit = { if (soundEnabled) tone.startTone(ToneGenerator.TONE_PROP_BEEP, 70) }
    LaunchedEffect(game.stage, game.round, game.scores, game.individualScores, game.bags, game.individualBags) {
        if (game.stage == Stage.ROUND_OVER || game.stage == Stage.MATCH_OVER) {
            val editor = prefs.edit()
                .putInt("round", game.round)
                .putInt("team_you", game.scores[0]).putInt("team_opponents", game.scores[1])
                .putInt("bags_you", game.bags[0]).putInt("bags_opponents", game.bags[1])
                .putString("mode", game.mode.name)
                .putInt("hands_played", prefs.getInt("hands_played", 0) + 1)
                .putInt("matches_won", prefs.getInt("matches_won", 0) + if (game.stage == Stage.MATCH_OVER && game.roundWinner == 0) 1 else 0)
            for (i in 0..3) {
                editor.putInt("individual_score_$i", game.individualScores[i])
                editor.putInt("individual_bags_$i", game.individualBags[i])
            }
            editor.apply()
        }
    }
    val names = listOf("YOU · SOUTH", "WEST · AI", "PARTNER · NORTH", "EAST · AI")
    val totalTricks = game.tricks.sum() + game.trick.size / 4
    val humanTurn = game.stage == Stage.PLAYING && game.current == 0

    LaunchedEffect(game.stage, game.current, game.trick.size) {
        if (game.stage == Stage.PLAYING && game.current != 0) {
            delay(520)
            val p = game.current
            val card = aiCard(game.hands[p], game.trick, game.spadesBroken, p)
            game = play(game, p, card)
        }
    }

    Surface(Modifier.fillMaxSize(), color = Felt) {
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("SPADES", color = Gold, fontSize = 25.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                    Text("ULTIMATE  ·  OFFLINE TABLE", color = Muted, fontSize = 9.sp, letterSpacing = 1.5.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    OutlinedButton(onClick = { showSettings = true }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)) { Text("MODE", fontSize = 10.sp) }
                    OutlinedButton(onClick = { showStats = true }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)) { Text("STATS", fontSize = 10.sp) }
                    OutlinedButton(onClick = { showRules = true }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)) { Text("RULES", fontSize = 10.sp) }
                    OutlinedButton(onClick = {
                        game = newMatch(mode = game.mode)
                        val e = prefs.edit().putInt("round", 1).putInt("team_you", 0).putInt("team_opponents", 0).putInt("bags_you", 0).putInt("bags_opponents", 0)
                        for (i in 0..3) { e.putInt("individual_score_$i", 0).putInt("individual_bags_$i", 0) }
                        e.apply()
                    }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)) { Text("NEW", fontSize = 10.sp) }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                ScorePill("ROUND " + game.round, Gold)
                if (game.mode == GameMode.PARTNERSHIP) {
                    ScorePill("YOU + PARTNER  " + game.scores[0], Cream)
                    ScorePill("OPPONENTS  " + game.scores[1], Cream)
                } else {
                    val leader = game.individualScores.indices.maxByOrNull { game.individualScores[it] } ?: 0
                    ScorePill("INDIVIDUAL", Cream)
                    ScorePill("LEADER  " + listOf("YOU", "WEST", "NORTH", "EAST")[leader], Gold)
                }
            }
            Spacer(Modifier.height(8.dp))
            PlayerPanel("👨 WEST  ·  AI", game.bids[1], game.tricks[1], game.current == 1, game.hands[1].size)
            Spacer(Modifier.height(4.dp))
            PlayerPanel("👩 NORTH  ·  YOUR PARTNER", game.bids[2], game.tricks[2], game.current == 2, game.hands[2].size)
            Spacer(Modifier.height(5.dp))
            Card(
                modifier = Modifier.fillMaxWidth().weight(1f),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = FeltLight),
                border = BorderStroke(1.dp, Color(0xFF39745C))
            ) {
                Column(Modifier.fillMaxSize().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween) {
                    Text(if (game.spadesBroken) "♠ SPADES BROKEN" else "♠ SPADES NOT BROKEN",
                        color = if (game.spadesBroken) Gold else Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        PlayedCardBox(game.trick.firstOrNull { it.player == 1 }, "WEST")
                        PlayedCardBox(game.trick.firstOrNull { it.player == 2 }, "NORTH")
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        PlayedCardBox(game.trick.firstOrNull { it.player == 0 }, "YOU")
                        PlayedCardBox(game.trick.firstOrNull { it.player == 3 }, "EAST")
                    }
                    Text(game.message, color = Cream, fontSize = 11.sp, textAlign = TextAlign.Center)
                    Text("TRICKS WON  " + game.tricks.joinToString("  ·  "), color = Muted, fontSize = 10.sp)
                }
            }
            Spacer(Modifier.height(5.dp))
            PlayerPanel("👨 EAST  ·  AI", game.bids[3], game.tricks[3], game.current == 3, game.hands[3].size)
            Spacer(Modifier.height(5.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(humanAvatar + "  YOUR HAND  ·  " + game.hands[0].size + " CARDS", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(if (humanTurn) "YOUR TURN" else if (game.stage == Stage.BIDDING) "BIDDING" else "WAITING", color = Muted, fontSize = 10.sp)
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                game.hands[0].forEach { card ->
                    val legal = humanTurn && card in legalCards(game.hands[0], game.trick, game.spadesBroken)
                    PlayingCardView(card, legal) { if (legal) { playSound(); game = play(game, 0, card) } }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                when (game.stage) {
                    Stage.BIDDING -> "Choose your bid to begin the hand."
                    Stage.PLAYING -> if (humanTurn) "Tap a legal card to play." else "The computer is thinking…"
                    Stage.ROUND_OVER, Stage.MATCH_OVER -> "Hand complete · review the score below."
                },
                color = Muted, fontSize = 10.sp, modifier = Modifier.align(Alignment.CenterHorizontally)
            )
            if (game.stage == Stage.ROUND_OVER || game.stage == Stage.MATCH_OVER) {
                Spacer(Modifier.height(6.dp))
                Button(onClick = { game = newMatch(game.round + 1, game.scores, game.bags, game.mode, game.individualScores, game.individualBags) }, modifier = Modifier.fillMaxWidth()) {
                    Text("DEAL NEXT HAND")
                }
            }
        }
    }

    if (game.stage == Stage.BIDDING && game.bids[0] == null) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("MAKE YOUR BID", color = Gold, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("How many tricks do you expect to win? Bid 0 for Nil.", color = Cream)
                    Spacer(Modifier.height(12.dp))
                    (0..13).chunked(7).forEach { line ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            line.forEach { bid ->
                                OutlinedButton(
                                    onClick = { playSound(); game = game.copy(bids = game.bids.toMutableList().also { it[0] = bid },
                                        blindNil = game.blindNil.toMutableList().also { it[0] = false }, stage = Stage.PLAYING, current = 0, message = "You bid " + bid + ". Play a card.") },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(0.dp)
                                ) { Text(bid.toString(), fontWeight = FontWeight.Bold) }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { playSound(); game = game.copy(bids = game.bids.toMutableList().also { it[0] = 0 },
                            blindNil = game.blindNil.toMutableList().also { it[0] = true },
                            stage = Stage.PLAYING, current = 0, message = "You declared Blind Nil. Play a card.") },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("BLIND NIL  ·  200 POINTS", color = Gold, fontWeight = FontWeight.Bold) }
                }
            },
            confirmButton = {},
            containerColor = Color(0xFF153D32)
        )
    }

    if (showStats) {
        AlertDialog(
            onDismissRequest = { showStats = false },
            title = { Text("CAREER STATISTICS", color = Gold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Completed hands: " + prefs.getInt("hands_played", 0), color = Cream)
                    Text("Matches won: " + prefs.getInt("matches_won", 0), color = Cream)
                    Text("Partnership score: " + prefs.getInt("team_you", 0) + " – " + prefs.getInt("team_opponents", 0), color = Cream)
                    Text("Individual scores: " + (0..3).map { prefs.getInt("individual_score_$it", 0) }.joinToString(" / "), color = Cream)
                    Text("Sound effects: " + if (soundEnabled) "ON" else "OFF", color = Muted)
                    Text("Background music: " + if (musicEnabled) "ON" else "OFF", color = Muted)
                    OutlinedButton(onClick = {
                        soundEnabled = !soundEnabled
                        prefs.edit().putBoolean("sound", soundEnabled).apply()
                    }, modifier = Modifier.fillMaxWidth()) { Text(if (soundEnabled) "TURN SOUND OFF" else "TURN SOUND ON") }
                    OutlinedButton(onClick = { musicEnabled = !musicEnabled; prefs.edit().putBoolean("music", musicEnabled).apply() }, modifier = Modifier.fillMaxWidth()) { Text(if (musicEnabled) "TURN MUSIC OFF" else "TURN MUSIC ON") }
                    Text("Your game scores are saved on this device.", color = Muted, fontSize = 11.sp)
                }
            },
            confirmButton = { TextButton(onClick = { showStats = false }) { Text("CLOSE") } },
            containerColor = Color(0xFF153D32)
        )
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text("GAME MODE", color = Gold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Choose how you want to play. Starting a new mode resets the current hand and score.", color = Cream)
                    Text("YOUR AVATAR", color = Gold, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("🧑", "👨", "👩", "🧔").forEach { avatar ->
                            OutlinedButton(onClick = {
                                humanAvatar = avatar
                                prefs.edit().putString("avatar", avatar).apply()
                            }) { Text(avatar, fontSize = 20.sp) }
                        }
                    }
                    Button(onClick = { game = newMatch(mode = GameMode.PARTNERSHIP); resetSavedScores(prefs, "PARTNERSHIP"); showSettings = false }, modifier = Modifier.fillMaxWidth()) { Text("PARTNERSHIP · 2 VS 2") }
                    OutlinedButton(onClick = { game = newMatch(mode = GameMode.INDIVIDUAL); resetSavedScores(prefs, "INDIVIDUAL"); showSettings = false }, modifier = Modifier.fillMaxWidth()) { Text("INDIVIDUAL · EVERY PLAYER FOR THEMSELVES") }
                }
            },
            confirmButton = { TextButton(onClick = { showSettings = false }) { Text("CLOSE") } },
            containerColor = Color(0xFF153D32)
        )
    }

    if (game.stage == Stage.ROUND_OVER || game.stage == Stage.MATCH_OVER) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(if (game.stage == Stage.MATCH_OVER) "MATCH COMPLETE" else "HAND COMPLETE", color = Gold, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("Your team: " + game.tricks[0] + " + " + game.tricks[2] + " tricks  |  bid " +
                        ((game.bids[0] ?: 0) + (game.bids[2] ?: 0)), color = Cream)
                    Text("Opponents: " + game.tricks[1] + " + " + game.tricks[3] + " tricks  |  bid " +
                        ((game.bids[1] ?: 0) + (game.bids[3] ?: 0)), color = Cream)
                    Spacer(Modifier.height(10.dp))
                    if (game.mode == GameMode.PARTNERSHIP) {
                        Text("TEAM SCORE  " + game.scores[0] + "     OPPONENTS  " + game.scores[1],
                            color = Gold, fontWeight = FontWeight.Bold)
                        Text("Bags: " + game.bags[0] + " – " + game.bags[1], color = Muted)
                        Text(if (game.roundWinner == 0) "Your partnership leads this hand." else "The opponents lead this hand.", color = Cream)
                    } else {
                        Text(listOf("YOU", "WEST", "NORTH", "EAST").mapIndexed { i, n ->
                            n + "  " + game.individualScores[i] + " pts  ·  " + game.individualBags[i] + " bags"
                        }.joinToString("\n"), color = Gold, fontWeight = FontWeight.Bold)
                        Text("Top scorer: " + listOf("YOU", "WEST", "NORTH", "EAST")[game.roundWinner ?: 0], color = Cream)
                    }
                    if (game.stage == Stage.MATCH_OVER) {
                        Text("500-point match target reached.", color = Gold, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (game.stage == Stage.MATCH_OVER) {
                        game = newMatch(mode = game.mode)
                        resetSavedScores(prefs, game.mode.name)
                    } else {
                        game = newMatch(game.round + 1, game.scores, game.bags, game.mode, game.individualScores, game.individualBags)
                    }
                }) { Text(if (game.stage == Stage.MATCH_OVER) "NEW MATCH" else "NEXT HAND") }
            },
            containerColor = Color(0xFF153D32)
        )
    }
    if (showRules) {
        AlertDialog(
            onDismissRequest = { showRules = false },
            title = { Text("HOW TO PLAY SPADES", color = Gold) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Text(
                        "• Four players form two partnerships. You and North play together.\n\n" +
                        "• Each player receives 13 cards and bids the number of tricks they expect to take. A bid of 0 is Nil.\n\n" +
                        "• Follow the suit led whenever possible. If you cannot follow, you may play another suit.\n\n" +
                        "• Spades are trump. They cannot be led until broken, unless your hand contains only spades.\n\n" +
                        "• Highest card of the led suit wins, unless a spade is played; then the highest spade wins. Winner leads next.\n\n" +
                        "• Make your partnership contract for 10 points per bid trick, plus one point per overtrick (bag). Miss it and lose 10 points per bid trick.\n\n" +
                        "• Each successful Nil earns 100 points; a failed Nil loses 100. Blind Nil earns or loses 200 points. Every 10 bags costs 100 points.\n\n" +
                        "• Partnership mode is 2 vs 2. Individual mode scores each player separately.",
                        color = Cream, fontSize = 13.sp
                    )
                }
            },
            confirmButton = { Button(onClick = { showRules = false }) { Text("GOT IT") } },
            containerColor = Color(0xFF153D32)
        )
    }
}

@Composable
private fun ScorePill(label: String, color: Color) {
    Surface(color = Color(0xFF174438), shape = RoundedCornerShape(30.dp), border = BorderStroke(1.dp, Color(0xFF386B58))) {
        Text(label, modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp), color = color, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}
@Composable
private fun PlayerPanel(name: String, bid: Int?, tricks: Int, active: Boolean, cards: Int) {
    Surface(
        color = if (active) Color(0xFF245744) else Color(0xFF123A30),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(if (active) 1.5.dp else 0.5.dp, if (active) Gold else Color(0xFF285B48))
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text(name, color = if (active) Gold else Cream, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text("BID " + (bid?.toString() ?: "—") + "   TRICKS " + tricks + "   CARDS " + cards,
                color = Muted, fontSize = 9.sp)
        }
    }
}
@Composable
private fun PlayedCardBox(played: Played?, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (played == null) {
            Surface(
                modifier = Modifier.size(width = 54.dp, height = 72.dp),
                color = Color(0x223FFFFFF), shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, Color(0x557FC1A0))
            ) { Box(contentAlignment = Alignment.Center) { Text("·", color = Muted, fontSize = 25.sp) } }
        } else {
            PlayingCardView(played.card, false, compact = true) {}
        }
        Text(label, color = Muted, fontSize = 8.sp)
    }
}
@Composable
private fun PlayingCardView(card: PlayingCard, enabled: Boolean, compact: Boolean = false, onClick: () -> Unit) {
    val ink = if (card.suit.isRed) RedInk else Color(0xFF17231E)
    Surface(
        modifier = Modifier
            .size(width = if (compact) 54.dp else 48.dp, height = if (compact) 72.dp else 70.dp)
            .clickable(enabled = enabled, onClick = onClick),
        color = if (enabled) Cream else Cream.copy(alpha = 0.94f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(if (enabled) 2.dp else 0.7.dp, if (enabled) Gold else Color(0xFFB6B1A6)),
        shadowElevation = if (enabled) 5.dp else 1.dp
    ) {
        Column(Modifier.fillMaxSize().padding(4.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(card.face + card.suit.symbol, color = ink, fontSize = if (compact) 13.sp else 12.sp, fontWeight = FontWeight.Black)
            Text(card.suit.symbol, color = ink, fontSize = if (compact) 22.sp else 20.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
            Text(card.face, color = ink, fontSize = 9.sp, modifier = Modifier.align(Alignment.End))
        }
    }
}
