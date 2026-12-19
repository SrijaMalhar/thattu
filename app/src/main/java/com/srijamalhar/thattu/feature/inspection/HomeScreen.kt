package com.srijamalhar.thattu.feature.inspection

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.ui.components.MutedText
import com.srijamalhar.thattu.ui.components.SectionCard
import com.srijamalhar.thattu.ui.navigation.Routes
import com.srijamalhar.thattu.ui.theme.Brand

private data class Entry(val route: String, val title: String, val line: String)

private val entries = listOf(
    Entry(Routes.TILE, "Tap test", "Find hollow tiles by sound and paint them on a map"),
    Entry(Routes.SLOPE, "Floor slope", "Check that bathroom and balcony floors fall to the drain"),
    Entry(Routes.PONDING, "Ponding test", "Pour water and see whether it reaches the drain"),
    Entry(Routes.CRACK, "Crack width", "Measure a crack in millimetres against a coin or ruler"),
    Entry(Routes.TIMELINE, "Property health", "Re-scans over time: repairs, growing cracks, new defects"),
    Entry(Routes.TENANCY, "Move-in vs move-out", "Prove which damage was already there, to protect your deposit"),
    Entry(Routes.VAULT, "Evidence vault", "Every finding, hash-chained and sealed with a QR code"),
    Entry(Routes.RERA, "RERA clock", "Track the builder's 30 days and draft the notice"),
    Entry(Routes.RECORD_TAPS, "Record taps", "Collect labelled solid and hollow taps to train the tap model"),
)

@Composable
fun HomeScreen(onOpen: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Brand.Background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = "Tikki the gecko",
                modifier = Modifier.size(84.dp).clip(CircleShape).background(Brand.SurfaceHigh),
            )
            Column(Modifier.padding(start = 12.dp)) {
                Text("Thattu", style = MaterialTheme.typography.displaySmall)
                Text("Tap. Prove. Fix.", color = Brand.Yellow, style = MaterialTheme.typography.titleMedium)
            }
        }
        MutedText("Your phone becomes a home inspector that hears what's behind your walls. Everything runs on this phone.")
        for (e in entries) {
            SectionCard(Modifier.clickable { onOpen(e.route) }) {
                Text(e.title, style = MaterialTheme.typography.titleMedium)
                MutedText(e.line)
            }
        }
    }
}
