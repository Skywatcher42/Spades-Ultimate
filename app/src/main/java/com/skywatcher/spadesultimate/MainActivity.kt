package com.skywatcher.spadesultimate

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xFFE0B35B),
                background = Color(0xFF071C1A),
                surface = Color(0xFF12312B)
            )) {
                SpadesHome()
            }
        }
    }
}

@Composable
private fun SpadesHome() {
    var round by remember { mutableIntStateOf(1) }
    var score by remember { mutableIntStateOf(0) }

    Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF071C1A)) {
        Column(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("SPADES ULTIMATE", color = Color(0xFFE0B35B), fontSize = 26.sp, fontWeight = FontWeight.Black)
            Text("OFFLINE • CLASSIC CARD TABLE", color = Color(0xFFB8C9C1), fontSize = 11.sp)
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("ROUND $round", color = Color.White, fontWeight = FontWeight.Bold)
                Text("YOUR SCORE  $score", color = Color(0xFFE0B35B), fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(18.dp))
            Card(
                modifier = Modifier.fillMaxWidth().weight(1f),
                shape = RoundedCornerShape(24.dp)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize().background(Color(0xFF14513F)).padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("♠", fontSize = 54.sp, color = Color.White)
                        Text("YOUR TABLE", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Text("4 players • 13 tricks • Spades are trump", color = Color(0xFFD4E7DC), fontSize = 12.sp)
                        Spacer(Modifier.height(26.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf("A♠", "K♥", "10♦", "7♣", "Q♠").forEach { card ->
                                Card(shape = RoundedCornerShape(10.dp)) {
                                    Text(card, modifier = Modifier.padding(horizontal = 9.dp, vertical = 18.dp),
                                        color = if (card.endsWith("♥") || card.endsWith("♦")) Color(0xFFB52B37) else Color(0xFF14231D),
                                        fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                        Text("Game preview", color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text("The playable deal, bidding and AI turns are the next development stage.",
                            color = Color(0xFFD4E7DC), fontSize = 12.sp)
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Button(onClick = { round++; score += 10 }, modifier = Modifier.fillMaxWidth()) {
                Text("START DEMO ROUND")
            }
            Spacer(Modifier.height(8.dp))
            Text("Initial build scaffold — not the complete Spades game", color = Color(0xFFB8C9C1), fontSize = 11.sp)
        }
    }
}
