package com.unravel.feature.racemode.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.unravel.core.designsystem.accessibility.unravelAccessibleClick
import com.unravel.core.designsystem.theme.UnravelTheme
import com.unravel.core.engine.model.ExperienceLens

/**
 * Curated beginner-friendly comparison matchup presets launchable directly from [RaceGuideSheet] (WP-98 / JC-60).
 */
data class CuratedRaceMatchupTip(
    val matchupId: String,
    val title: String,
    val plainWhy: String
)

object CuratedRaceGuideMatchups {
    val ALL: List<CuratedRaceMatchupTip> = listOf(
        CuratedRaceMatchupTip(
            matchupId = "bubble_vs_quick",
            title = "Bubble Sort vs QuickSort",
            plainWhy = "Watch why splitting with a divider finishes far faster than checking every neighbor pair."
        ),
        CuratedRaceMatchupTip(
            matchupId = "bfs_vs_dfs",
            title = "Ripple Search (BFS) vs Deep Hallway (DFS)",
            plainWhy = "Compare expanding evenly ring-by-ring against diving straight down one corridor first."
        ),
        CuratedRaceMatchupTip(
            matchupId = "dijkstra_vs_astar",
            title = "All-Roads (Dijkstra) vs Guided Compass (A*)",
            plainWhy = "See how aiming toward the goal skips exploring dead-end directions."
        )
    )
}

/**
 * WP-98 / JC-60: Always-available Side-by-Side Compare Guide Sheet openable unlimited times
 * from `[? Guide]` in the `RaceModeScreen` Top Bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RaceGuideSheet(
    experienceLens: ExperienceLens,
    onLaunchMatchup: (matchupId: String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEveryday = experienceLens == ExperienceLens.EVERYDAY

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.canvasVoid,
        contentColor = colors.textPrimary,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (isEveryday) "SIDE-BY-SIDE COMPARE GUIDE" else "RACE MODE BENCHMARK GUIDE",
                    style = typography.captionAccessible.copy(
                        color = colors.electricVioletBright,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = "See why smarter strategies finish in fewer steps",
                    style = typography.titleMedium.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            GuideCard(
                badge = "1 · IDENTICAL PUZZLE, LOCKSTEP TICKS",
                body = "Both strategies receive the exact same starting puzzle and advance 1 step together on every tick. You can watch in real time how one strategy avoids wasted work.",
                accent = colors.electricVioletBright
            )

            GuideCard(
                badge = "2 · READING THE SCOREBOARD",
                body = if (isEveryday) {
                    "• Checks = how many items or map squares were inspected.\n• Changes = how many swaps or moves were made.\n• Finished First = the summary at the end explains why the winner needed fewer steps."
                } else {
                    "• CMP (Checks) = total comparisons/inspections performed.\n• MUT (Changes) = total swaps/writes/mutations performed.\n• DIVERGED = triggered when comparison delta exceeds threshold; summary explains the asymptotic cause."
                },
                accent = colors.neonMint
            )

            Text(
                text = "3 · BEST MATCHUPS TO TRY",
                style = typography.captionAccessible.copy(
                    color = colors.coralFlame,
                    fontWeight = FontWeight.Bold
                )
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CuratedRaceGuideMatchups.ALL.forEach { tip ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceGlass)
                            .border(1.dp, colors.surfaceGlassBorder, RoundedCornerShape(12.dp))
                            .unravelAccessibleClick(
                                contentDescription = "Launch matchup ${tip.title}: ${tip.plainWhy}",
                                role = Role.Button,
                                onClick = {
                                    onLaunchMatchup(tip.matchupId)
                                    onDismiss()
                                }
                            )
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "▶ ${tip.title}",
                                style = typography.storyCardHeadline.copy(
                                    color = colors.neonMint,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            Text(
                                text = tip.plainWhy,
                                style = typography.storyCardBody.copy(color = colors.textPrimary)
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.neonMint)
                    .unravelAccessibleClick(
                        contentDescription = "Close compare guide",
                        role = Role.Button,
                        onClick = onDismiss
                    )
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Back to Compare",
                    style = typography.pillLabelAccessible.copy(
                        color = colors.canvasVoid,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }
}

@Composable
private fun GuideCard(
    badge: String,
    body: String,
    accent: Color
) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceGlass)
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = badge,
                style = typography.captionAccessible.copy(color = accent, fontWeight = FontWeight.Bold)
            )
            Text(
                text = body,
                style = typography.storyCardBody.copy(color = colors.textPrimary)
            )
        }
    }
}
