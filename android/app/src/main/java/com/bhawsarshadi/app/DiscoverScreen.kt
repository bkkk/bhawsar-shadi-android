package com.bhawsarshadi.app

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal data class SwipeDecisionRecord(
    val profileId: String,
    val displayName: String,
    val decision: SwipeDecision
)
internal enum class SwipeDecision { INTERESTED, UNINTERESTED }

private data class DemoProfile(
    val id: String, val name: String, val age: Int, val height: String,
    val city: String, val education: String, val occupation: String,
    val community: String, val about: String
)

private val demoProfiles = listOf(
    DemoProfile(
        id = "demo-1", name = "Demo Profile A", age = 27, height = "5 ft 4 in",
        city = "Pune", education = "Postgraduate", occupation = "Technology",
        community = "Bhawsar",
        about = "Placeholder profile content for UI development. Real profiles must come from the secured discovery RPC."
    ),
    DemoProfile(
        id = "demo-2", name = "Demo Profile B", age = 29, height = "5 ft 6 in",
        city = "Latur", education = "Graduate", occupation = "Business",
        community = "Bhawsar",
        about = "Sample details only. This is not a registered or real person."
    )
)

@Composable
internal fun DiscoverScreen(
    decisions: List<SwipeDecisionRecord>,
    onDecision: (SwipeDecisionRecord) -> Unit
) {
    var currentIndex by remember { mutableIntStateOf(0) }
    var expanded by remember { mutableStateOf(false) }
    val profile = demoProfiles.getOrNull(currentIndex)

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column {
            Text("Bhawsar Shadi", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(
                "Find your match within the Bhawsar community",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (profile == null) {
            Card(modifier = Modifier.fillMaxWidth().weight(1f)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("You have viewed the demo cards.")
                }
            }
        } else {
            Card(
                modifier = Modifier.fillMaxWidth().weight(1f),
                shape = RoundedCornerShape(24.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(300.dp).background(
                            Brush.verticalGradient(listOf(Color(0xFFE9D9CE), Color(0xFFB98972)))
                        ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("PHOTO PREVIEW", fontWeight = FontWeight.SemiBold, color = Color(0xFF4D3328))
                    }
                    Column(Modifier.padding(18.dp)) {
                        Text(profile.name + ", " + profile.age, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text(profile.height + "  •  " + profile.city)
                        Text(profile.education + "  •  " + profile.occupation)
                        Text(profile.community, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = { expanded = !expanded }) {
                            Text(if (expanded) "Hide full profile" else "View full profile")
                        }
                        AnimatedVisibility(visible = expanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("About", fontWeight = FontWeight.Bold)
                                Text(profile.about)
                                Text("Education: " + profile.education)
                                Text("Occupation: " + profile.occupation)
                                Text("Location: " + profile.city)
                                Text("Community: " + profile.community)
                                Text(
                                    "Contact details will remain private and will not be returned by discovery APIs.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDecision(SwipeDecisionRecord(profile.id, profile.name, SwipeDecision.UNINTERESTED))
                        currentIndex++
                        expanded = false
                    }
                ) { Text("Uninterested") }
                Button(
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDecision(SwipeDecisionRecord(profile.id, profile.name, SwipeDecision.INTERESTED))
                        currentIndex++
                        expanded = false
                    }
                ) { Text("Interested") }
            }
        }
    }
}

@Composable
internal fun DecisionsScreen(
    decisions: List<SwipeDecisionRecord>,
    onChangeDecision: (SwipeDecisionRecord) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("My decisions", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(
            "Only your own decisions are shown here. The other person cannot see a one-sided like.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (decisions.isEmpty()) {
            Text("No decisions yet. Profiles you like or pass will appear here.")
        } else {
            decisions.forEach { record ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(record.displayName, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (record.decision == SwipeDecision.INTERESTED) "Interested" else "Uninterested",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = {
                                val next = if (record.decision == SwipeDecision.INTERESTED) {
                                    SwipeDecision.UNINTERESTED
                                } else SwipeDecision.INTERESTED
                                onChangeDecision(record.copy(decision = next))
                            }
                        ) {
                            Text(if (record.decision == SwipeDecision.INTERESTED) "Withdraw" else "Like")
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlaceholderScreen(message: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(message, style = MaterialTheme.typography.titleMedium)
    }
}
