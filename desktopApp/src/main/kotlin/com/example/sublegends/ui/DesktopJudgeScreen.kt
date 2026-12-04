package com.example.sublegends.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sublegends.game.GamePhase
import com.example.sublegends.game.GameWinner
import com.example.sublegends.game.GridPosition
import com.example.sublegends.game.JudgeBoardState
import com.example.sublegends.game.PlayerId
import com.example.sublegends.game.SubmarineState
import com.example.sublegends.game.TileRevealSource
import com.example.sublegends.server.ServerStatus

@Composable
fun DesktopJudgeScreen(
    boardState: JudgeBoardState,
    serverStatus: ServerStatus,
    initialPort: Int,
    singlePlayerMode: Boolean,
    onRestartServer: (Int) -> Unit,
    onGameModeChange: (Boolean) -> Unit,
    onResetMatch: () -> Unit,
) {
    SubLegendsTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = SubPalette.Abyss,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                TopHeaderBar(
                    boardState = boardState,
                    serverStatus = serverStatus,
                    initialPort = initialPort,
                    singlePlayerMode = singlePlayerMode,
                    onRestartServer = onRestartServer,
                    onGameModeChange = onGameModeChange,
                    onResetMatch = onResetMatch,
                )

                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    TacticalBoardPanel(
                        boardState = boardState,
                        modifier = Modifier.weight(1.45f).fillMaxHeight(),
                    )

                    SideIntelPanel(
                        boardState = boardState,
                        singlePlayerMode = singlePlayerMode,
                        modifier = Modifier.weight(0.85f).fillMaxHeight(),
                    )
                }
            }
        }
    }
}

@Composable
private fun TopHeaderBar(
    boardState: JudgeBoardState,
    serverStatus: ServerStatus,
    initialPort: Int,
    singlePlayerMode: Boolean,
    onRestartServer: (Int) -> Unit,
    onGameModeChange: (Boolean) -> Unit,
    onResetMatch: () -> Unit,
) {
    var portInput by remember(initialPort) { mutableStateOf(initialPort.toString()) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SubPalette.DeepSlate, RoundedCornerShape(14.dp))
            .border(1.dp, SubPalette.PanelBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "SUBLEGENDS",
                    color = SubPalette.TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp,
                )
                StatusBadge(
                    text = when (boardState.phase) {
                        GamePhase.WAITING_FOR_PLAYERS -> "WAITING FOR PLAYERS"
                        GamePhase.IN_PROGRESS -> "TURN ${boardState.turnNumber}"
                        GamePhase.GAME_OVER -> "MATCH COMPLETE"
                    },
                    accent = when (boardState.phase) {
                        GamePhase.WAITING_FOR_PLAYERS -> SubPalette.TextMuted
                        GamePhase.IN_PROGRESS -> SubPalette.SonarGlow
                        GamePhase.GAME_OVER -> SubPalette.MissileGlow
                    },
                )
            }

            when (serverStatus) {
                is ServerStatus.Listening -> Text(
                    text = "LAN Host: ${serverStatus.localAddresses.joinToString(", ")}  |  Open Port: ${serverStatus.port}",
                    color = SubPalette.SonarGlow,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                )

                is ServerStatus.Failed -> Text(
                    text = "Server Error: ${serverStatus.message}",
                    color = SubPalette.HitRed,
                    fontSize = 13.sp,
                )

                ServerStatus.Stopped -> Text(
                    text = "Server stopped",
                    color = SubPalette.TextMuted,
                    fontSize = 13.sp,
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = { onGameModeChange(!singlePlayerMode) },
                colors = ButtonDefaults.buttonColors(containerColor = SubPalette.Panel),
            ) {
                Text(
                    if (singlePlayerMode) "Switch to 2 Players" else "Play vs AI",
                    color = SubPalette.TextPrimary,
                )
            }
            OutlinedTextField(
                value = portInput,
                onValueChange = { portInput = it.filter(Char::isDigit).take(5) },
                label = { Text("Port") },
                singleLine = true,
                modifier = Modifier.width(104.dp),
            )
            Button(
                onClick = {
                    val parsed = portInput.toIntOrNull()
                    if (parsed != null && parsed in 1..65535) {
                        onRestartServer(parsed)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = SubPalette.Panel),
            ) {
                Text("Rebind", color = SubPalette.TextPrimary)
            }
            Button(
                onClick = onResetMatch,
                colors = ButtonDefaults.buttonColors(containerColor = SubPalette.Player1Color),
            ) {
                Text("New Match", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun TacticalBoardPanel(
    boardState: JudgeBoardState,
    modifier: Modifier = Modifier,
) {
    val visibleSubByPos = remember(boardState) {
        boardState.visibleSubmarines().associateBy { it.position }
    }

    Column(
        modifier = modifier
            .background(SubPalette.DeepSlate, RoundedCornerShape(14.dp))
            .border(1.dp, SubPalette.PanelBorder, RoundedCornerShape(14.dp))
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "9x9 TACTICAL OCEAN GRID",
                color = SubPalette.TextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
            )
            Text(
                text = if (boardState.phase == GamePhase.GAME_OVER) {
                    "Full Grid Revealed"
                } else {
                    "Tiles revealed: ${boardState.visibleTiles.size}/81"
                },
                color = SubPalette.TextMuted,
                fontSize = 13.sp,
            )
        }

        BoxWithConstraints(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            val boardExtent = minOf(maxWidth, maxHeight)
            Column(
                modifier = Modifier.size(boardExtent),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // Column numbers header
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (col in 0 until boardState.gridSize) {
                        Text(
                            text = "${col + 1}",
                            color = SubPalette.TextMuted,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                for (row in 0 until boardState.gridSize) {
                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${row + 1}",
                            color = SubPalette.TextMuted,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(20.dp),
                        )
                        for (col in 0 until boardState.gridSize) {
                            val pos = GridPosition(row, col)
                            val revealSources = boardState.visibleTiles[pos]
                            val revealedSub = visibleSubByPos[pos]
                            GridCell(
                                revealSources = revealSources,
                                revealedSub = revealedSub,
                                revealAll = boardState.phase == GamePhase.GAME_OVER,
                                modifier = Modifier.weight(1f).aspectRatio(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GridCell(
    revealSources: Set<TileRevealSource>?,
    revealedSub: SubmarineState?,
    revealAll: Boolean,
    modifier: Modifier = Modifier,
) {
    val isRevealed = revealSources != null || revealAll
    val bgColor = when {
        revealSources == null && !revealAll -> SubPalette.FogTile
        revealSources == null && revealAll -> SubPalette.Panel.copy(alpha = 0.45f)
        TileRevealSource.MISSILE_PATH in revealSources!! -> SubPalette.MissileTile
        TileRevealSource.FIRER_POSITION in revealSources -> SubPalette.FirerTile
        TileRevealSource.SONAR in revealSources -> SubPalette.SonarTile
        else -> SubPalette.Panel
    }

    val borderColor = when {
        revealSources == null -> SubPalette.PanelBorder.copy(alpha = 0.45f)
        TileRevealSource.MISSILE_PATH in revealSources -> SubPalette.MissileGlow
        TileRevealSource.FIRER_POSITION in revealSources -> SubPalette.Player1Color
        TileRevealSource.SONAR in revealSources -> SubPalette.SonarGlow
        else -> SubPalette.PanelBorder
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .border(if (revealSources != null) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (revealedSub != null) {
            val accent = playerAccentColor(revealedSub.playerId)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                SubmarineGlyph(
                    direction = revealedSub.facing,
                    hullColor = accent,
                    modifier = Modifier.size(26.dp),
                )
                Text(
                    text = revealedSub.playerId.shortLabel,
                    color = accent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        } else if (!isRevealed) {
            Box(
                modifier = Modifier
                    .size(4.dp)
                    .background(SubPalette.PanelBorder.copy(alpha = 0.4f), CircleShape),
            )
        }
    }
}

@Composable
private fun SideIntelPanel(
    boardState: JudgeBoardState,
    singlePlayerMode: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (boardState.winner != null) {
            WinnerBanner(winner = boardState.winner!!)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SubPalette.DeepSlate, RoundedCornerShape(14.dp))
                .border(1.dp, SubPalette.PanelBorder, RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "FLEET STATUS",
                color = SubPalette.TextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
            )
            PlayerId.entries.forEach { playerId ->
                PlayerStatusCard(
                    playerId = playerId,
                    displayName = if (singlePlayerMode && playerId == PlayerId.PLAYER_2) {
                        "Player 2 (AI)"
                    } else {
                        playerId.label
                    },
                    connected = playerId in boardState.connectedPlayers,
                    lockedIn = playerId in boardState.lockedPlayers,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SubPalette.DeepSlate, RoundedCornerShape(14.dp))
                .border(1.dp, SubPalette.PanelBorder, RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "SENSOR LEGEND",
                color = SubPalette.TextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
            )
            LegendItem("Hidden Ocean (Fog)", SubPalette.FogTile, SubPalette.PanelBorder)
            LegendItem("Sonar Sweep (3x3)", SubPalette.SonarTile, SubPalette.SonarGlow)
            LegendItem("Missile Wake", SubPalette.MissileTile, SubPalette.MissileGlow)
            LegendItem("Weapon / Sonar Origin", SubPalette.FirerTile, SubPalette.Player1Color)
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(SubPalette.DeepSlate, RoundedCornerShape(14.dp))
                .border(1.dp, SubPalette.PanelBorder, RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "JUDGE LOG",
                color = SubPalette.TextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
            )
            if (boardState.publicLog.isEmpty()) {
                Text(
                    text = "Awaiting ${if (singlePlayerMode) "your phone" else "both phones"} to connect to the open port...",
                    color = SubPalette.TextMuted,
                    fontSize = 13.sp,
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(boardState.publicLog) { entry ->
                        Text(
                            text = entry,
                            color = SubPalette.TextPrimary,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SubPalette.Panel.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                .padding(8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WinnerBanner(winner: GameWinner) {
    val (title, color) = when (winner) {
        GameWinner.PLAYER_1 -> "PLAYER 1 WINS BY DIRECT HIT!" to SubPalette.Player1Color
        GameWinner.PLAYER_2 -> "PLAYER 2 WINS BY DIRECT HIT!" to SubPalette.Player2Color
        GameWinner.DRAW -> "MUTUAL DESTRUCTION — DRAW!" to SubPalette.MissileGlow
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(color.copy(alpha = 0.18f), RoundedCornerShape(14.dp))
            .border(1.5.dp, color, RoundedCornerShape(14.dp))
            .padding(14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = title,
            color = color,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun PlayerStatusCard(
    playerId: PlayerId,
    displayName: String,
    connected: Boolean,
    lockedIn: Boolean,
) {
    val accent = playerAccentColor(playerId)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SubPalette.Panel, RoundedCornerShape(10.dp))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(if (connected) SubPalette.ReadyGreen else SubPalette.TextMuted, CircleShape),
            )
            Text(
                text = displayName,
                color = accent,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
            )
        }
        StatusBadge(
            text = when {
                !connected -> "Offline"
                lockedIn -> "Locked In"
                else -> "Planning"
            },
            accent = when {
                !connected -> SubPalette.TextMuted
                lockedIn -> SubPalette.ReadyGreen
                else -> accent
            },
        )
    }
}

@Composable
private fun LegendItem(label: String, fill: Color, border: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .background(fill, RoundedCornerShape(4.dp))
                .border(1.dp, border, RoundedCornerShape(4.dp)),
        )
        Text(text = label, color = SubPalette.TextMuted, fontSize = 12.sp)
    }
}
