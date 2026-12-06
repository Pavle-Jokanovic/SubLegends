package com.example.sublegends.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sublegends.game.Direction
import com.example.sublegends.game.GamePhase
import com.example.sublegends.game.GameWinner
import com.example.sublegends.game.PlayerId
import com.example.sublegends.game.PlayerSnapshot
import com.example.sublegends.game.PlayerTileViewState
import com.example.sublegends.game.TurnAction
import com.example.sublegends.state.AndroidUiState

@Composable
fun AndroidControllerScreen(
    uiState: AndroidUiState,
    onHostChange: (String) -> Unit,
    onPortChange: (String) -> Unit,
    onPreferredPlayerChange: (PlayerId?) -> Unit,
    onScanLan: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onSelectDirection: (Direction) -> Unit,
    onSelectAction: (TurnAction) -> Unit,
    onLockInTurn: () -> Unit,
) {
    SubLegendsTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = SubPalette.Abyss,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(16.dp),
            ) {
                val snapshot = uiState.snapshot
                val tileView = uiState.tileView
                if (snapshot == null || tileView == null) {
                    ConnectScreen(
                        uiState = uiState,
                        onHostChange = onHostChange,
                        onPortChange = onPortChange,
                        onPreferredPlayerChange = onPreferredPlayerChange,
                        onScanLan = onScanLan,
                        onConnect = onConnect,
                    )
                } else {
                    SubmarineBridgeScreen(
                        uiState = uiState,
                        snapshot = snapshot,
                        tileView = tileView,
                        onDisconnect = onDisconnect,
                        onSelectDirection = onSelectDirection,
                        onSelectAction = onSelectAction,
                        onLockInTurn = onLockInTurn,
                    )
                }
            }
        }
    }
}

@Composable
private fun ConnectScreen(
    uiState: AndroidUiState,
    onHostChange: (String) -> Unit,
    onPortChange: (String) -> Unit,
    onPreferredPlayerChange: (PlayerId?) -> Unit,
    onScanLan: () -> Unit,
    onConnect: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "SUBLEGENDS",
            color = SubPalette.TextPrimary,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 3.sp,
        )
        Text(
            text = "Submarine Helm Controller",
            color = SubPalette.SonarGlow,
            fontSize = 14.sp,
        )
        Spacer(modifier = Modifier.height(24.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SubPalette.DeepSlate, RoundedCornerShape(16.dp))
                .border(1.dp, SubPalette.PanelBorder, RoundedCornerShape(16.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = uiState.hostInput,
                onValueChange = onHostChange,
                label = { Text("Desktop Host IP") },
                placeholder = { Text("e.g. 192.168.1.10 or 10.0.2.2") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = uiState.portInput,
                    onValueChange = onPortChange,
                    label = { Text("Port") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                    onClick = onScanLan,
                    enabled = !uiState.isScanningLan && !uiState.isConnecting,
                ) {
                    Text(if (uiState.isScanningLan) "Scanning..." else "Find Host")
                }
            }

            Text(
                text = "Submarine Slot",
                color = SubPalette.TextMuted,
                fontSize = 13.sp,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val options: List<Pair<PlayerId?, String>> = listOf(
                    null to "Auto",
                    PlayerId.PLAYER_1 to "Player 1",
                    PlayerId.PLAYER_2 to "Player 2",
                )
                options.forEach { (slot, label) ->
                    FilterChip(
                        selected = uiState.preferredPlayer == slot,
                        onClick = { onPreferredPlayerChange(slot) },
                        label = { Text(label) },
                    )
                }
            }

            uiState.errorMessage?.let { error ->
                Text(
                    text = error,
                    color = SubPalette.HitRed,
                    fontSize = 13.sp,
                )
            }

            Button(
                onClick = onConnect,
                enabled = !uiState.isConnecting,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SubPalette.SonarGlow),
            ) {
                Text(
                    text = if (uiState.isConnecting) "Connecting..." else "Connect to Desktop Judge",
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun SubmarineBridgeScreen(
    uiState: AndroidUiState,
    snapshot: PlayerSnapshot,
    tileView: PlayerTileViewState,
    onDisconnect: () -> Unit,
    onSelectDirection: (Direction) -> Unit,
    onSelectAction: (TurnAction) -> Unit,
    onLockInTurn: () -> Unit,
) {
    val accent = playerAccentColor(snapshot.playerId)
    val controlsEnabled = snapshot.phase == GamePhase.IN_PROGRESS && !snapshot.lockedIn

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SubPalette.DeepSlate, RoundedCornerShape(14.dp))
                .border(1.dp, SubPalette.PanelBorder, RoundedCornerShape(14.dp))
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusBadge(snapshot.playerId.label, accent)
                    StatusBadge("Turn ${snapshot.turnNumber}", SubPalette.SonarGlow)
                }
                Text(
                    text = when {
                        !snapshot.opponentConnected -> "Opponent: Offline"
                        snapshot.opponentLockedIn -> "Opponent: Locked In"
                        else -> "Opponent: Planning"
                    },
                    color = SubPalette.TextMuted,
                    fontSize = 12.sp,
                )
            }
            OutlinedButton(onClick = onDisconnect) {
                Text("Leave")
            }
        }

        if (snapshot.winner != null) {
            MatchResultBanner(playerId = snapshot.playerId, winner = snapshot.winner!!)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SubPalette.Panel, RoundedCornerShape(12.dp))
                .border(1.dp, SubPalette.PanelBorder, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = snapshot.statusMessage,
                color = SubPalette.TextPrimary,
                fontSize = 13.sp,
            )
            snapshot.sonarDetectedOpponent?.let { spotted ->
                Text(
                    text = "SONAR CONTACT: Enemy submarine at ${spotted.formatLabel()}!",
                    color = SubPalette.SonarGlow,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                )
            }
        }

        LocalTileViewCard(
            playerId = snapshot.playerId,
            tileView = tileView,
            hasChosenDirection = uiState.selectedDirection != null,
        )

        DirectionCompass(
            selectedDirection = uiState.selectedDirection,
            tileView = tileView,
            enabled = controlsEnabled,
            onSelectDirection = onSelectDirection,
        )

        ActionButtonsRow(
            selectedAction = uiState.selectedAction,
            selectedDirection = uiState.selectedDirection,
            tileView = tileView,
            canFireMissile = snapshot.canFireMissile,
            enabled = controlsEnabled,
            onSelectAction = onSelectAction,
        )

        uiState.errorMessage?.let { error ->
            Text(
                text = error,
                color = SubPalette.HitRed,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        val lockLabel = when {
            snapshot.phase == GamePhase.WAITING_FOR_PLAYERS -> "WAITING FOR SECOND PLAYER..."
            snapshot.phase == GamePhase.GAME_OVER -> "MATCH ENDED — WAITING FOR NEW MATCH"
            snapshot.lockedIn -> "TURN LOCKED IN — WAITING FOR OPPONENT"
            uiState.selectedDirection == null -> "CHOOSE A DIRECTION TO LOCK IN"
            else -> "LOCK IN ${uiState.selectedAction.label.uppercase()} (${uiState.selectedDirection!!.label.uppercase()})"
        }

        Button(
            onClick = onLockInTurn,
            enabled = uiState.canLockTurn,
            modifier = Modifier.fillMaxWidth().height(54.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (snapshot.lockedIn) SubPalette.ReadyGreen else accent,
                disabledContainerColor = SubPalette.Panel,
            ),
        ) {
            Text(
                text = lockLabel,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = if (uiState.canLockTurn) Color(0xFF041421) else SubPalette.TextMuted,
            )
        }
    }
}

@Composable
private fun LocalTileViewCard(
    playerId: PlayerId,
    tileView: PlayerTileViewState,
    hasChosenDirection: Boolean,
) {
    val accent = playerAccentColor(playerId)
    val headingWater = headingWaterColor(tileView.facing)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SubPalette.DeepSlate, RoundedCornerShape(16.dp))
            .border(1.dp, SubPalette.PanelBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "TILE VIEW: ${tileView.position.formatLabel()}",
                color = SubPalette.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
            )
            Text(
                text = if (hasChosenDirection) {
                    "Aiming: ${tileView.facing.label}"
                } else {
                    "Facing: ${tileView.facing.label}"
                },
                color = accent,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
            )
        }

        TileEdgeBanner(label = "NORTH", isWall = tileView.hasWall(Direction.NORTH), modifier = Modifier.fillMaxWidth())

        Row(
            modifier = Modifier.fillMaxWidth().height(136.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TileEdgeSidebar(label = "W", isWall = tileView.hasWall(Direction.WEST))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .background(headingWater, RoundedCornerShape(12.dp))
                    .border(
                        width = 2.dp,
                        color = if (!tileView.canMoveInFacingDirection) SubPalette.WallHazard else accent.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(12.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                SubmarineGlyph(
                    direction = tileView.facing,
                    hullColor = accent,
                    modifier = Modifier.size(76.dp),
                )
            }

            TileEdgeSidebar(label = "E", isWall = tileView.hasWall(Direction.EAST))
        }

        TileEdgeBanner(label = "SOUTH", isWall = tileView.hasWall(Direction.SOUTH), modifier = Modifier.fillMaxWidth())

        if (!tileView.canMoveInFacingDirection) {
            Text(
                text = "GRID EDGE WALL AHEAD (${tileView.facing.label}) — Cannot move past boundary",
                color = SubPalette.WallHazard,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
        }
    }
}

internal fun headingWaterColor(direction: Direction) = when (direction) {
    Direction.NORTH -> SubPalette.NorthWater
    Direction.EAST -> SubPalette.EastWater
    Direction.SOUTH -> SubPalette.SouthWater
    Direction.WEST -> SubPalette.WestWater
}

@Composable
private fun TileEdgeBanner(label: String, isWall: Boolean, modifier: Modifier = Modifier) {
    val bg = if (isWall) SubPalette.WallHazard.copy(alpha = 0.28f) else SubPalette.SonarTile.copy(alpha = 0.35f)
    val border = if (isWall) SubPalette.WallHazard else SubPalette.SonarGlow.copy(alpha = 0.35f)
    Box(
        modifier = modifier
            .height(26.dp)
            .background(bg, RoundedCornerShape(6.dp))
            .border(1.dp, border, RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (isWall) "$label: WALL" else "$label: OPEN SEA",
            color = if (isWall) SubPalette.WallHazard else SubPalette.TextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun TileEdgeSidebar(label: String, isWall: Boolean) {
    val bg = if (isWall) SubPalette.WallHazard.copy(alpha = 0.28f) else SubPalette.SonarTile.copy(alpha = 0.35f)
    val border = if (isWall) SubPalette.WallHazard else SubPalette.SonarGlow.copy(alpha = 0.35f)
    Box(
        modifier = Modifier
            .width(34.dp)
            .fillMaxSize()
            .background(bg, RoundedCornerShape(6.dp))
            .border(1.dp, border, RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (isWall) "$label\nWALL" else "$label\nSEA",
            color = if (isWall) SubPalette.WallHazard else SubPalette.TextMuted,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            lineHeight = 12.sp,
        )
    }
}

@Composable
private fun DirectionCompass(
    selectedDirection: Direction?,
    tileView: PlayerTileViewState,
    enabled: Boolean,
    onSelectDirection: (Direction) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SubPalette.DeepSlate, RoundedCornerShape(14.dp))
            .border(1.dp, SubPalette.PanelBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "1. CHOOSE DIRECTION",
            color = SubPalette.TextMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )

        DirectionButton(
            direction = Direction.NORTH,
            selected = selectedDirection == Direction.NORTH,
            isWall = tileView.hasWall(Direction.NORTH),
            enabled = enabled,
            onClick = { onSelectDirection(Direction.NORTH) },
            modifier = Modifier.fillMaxWidth(0.48f),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DirectionButton(
                direction = Direction.WEST,
                selected = selectedDirection == Direction.WEST,
                isWall = tileView.hasWall(Direction.WEST),
                enabled = enabled,
                onClick = { onSelectDirection(Direction.WEST) },
                modifier = Modifier.weight(1f),
            )
            DirectionButton(
                direction = Direction.EAST,
                selected = selectedDirection == Direction.EAST,
                isWall = tileView.hasWall(Direction.EAST),
                enabled = enabled,
                onClick = { onSelectDirection(Direction.EAST) },
                modifier = Modifier.weight(1f),
            )
        }

        DirectionButton(
            direction = Direction.SOUTH,
            selected = selectedDirection == Direction.SOUTH,
            isWall = tileView.hasWall(Direction.SOUTH),
            enabled = enabled,
            onClick = { onSelectDirection(Direction.SOUTH) },
            modifier = Modifier.fillMaxWidth(0.48f),
        )
    }
}

@Composable
private fun DirectionButton(
    direction: Direction,
    selected: Boolean,
    isWall: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor = when {
        selected -> SubPalette.Player1Color
        isWall -> SubPalette.WallHazard.copy(alpha = 0.22f)
        else -> SubPalette.Panel
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(44.dp),
        colors = ButtonDefaults.buttonColors(containerColor = containerColor),
    ) {
        Text(
            text = if (isWall) "${direction.label} (Wall)" else direction.label,
            color = if (selected) Color(0xFF041421) else SubPalette.TextPrimary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

@Composable
private fun ActionButtonsRow(
    selectedAction: TurnAction,
    selectedDirection: Direction?,
    tileView: PlayerTileViewState,
    canFireMissile: Boolean,
    enabled: Boolean,
    onSelectAction: (TurnAction) -> Unit,
) {
    val moveBlocked = selectedDirection != null && tileView.hasWall(selectedDirection)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SubPalette.DeepSlate, RoundedCornerShape(14.dp))
            .border(1.dp, SubPalette.PanelBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "2. CHOOSE ACTION",
            color = SubPalette.TextMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ActionOptionButton(
                label = if (moveBlocked) "Move (Wall)" else "Move",
                selected = selectedAction == TurnAction.MOVE,
                accent = SubPalette.Player1Color,
                enabled = enabled,
                onClick = { onSelectAction(TurnAction.MOVE) },
                modifier = Modifier.weight(1f),
            )
            ActionOptionButton(
                label = if (canFireMissile) "Missile" else "Missile (Cooldown)",
                selected = selectedAction == TurnAction.MISSILE,
                accent = SubPalette.MissileGlow,
                enabled = enabled && canFireMissile,
                onClick = { onSelectAction(TurnAction.MISSILE) },
                modifier = Modifier.weight(1f),
            )
            ActionOptionButton(
                label = "Sonar",
                selected = selectedAction == TurnAction.SONAR,
                accent = SubPalette.SonarGlow,
                enabled = enabled,
                onClick = { onSelectAction(TurnAction.SONAR) },
                modifier = Modifier.weight(1f),
            )
        }
        if (!canFireMissile) {
            Text(
                text = "Missile recharges after you complete one turn.",
                color = SubPalette.TextMuted,
                fontSize = 11.sp,
            )
        }
    }
}

@Composable
private fun ActionOptionButton(
    label: String,
    selected: Boolean,
    accent: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(48.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) accent else SubPalette.Panel,
        ),
    ) {
        Text(
            text = label,
            color = if (selected) Color(0xFF041421) else SubPalette.TextPrimary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun MatchResultBanner(playerId: PlayerId, winner: GameWinner) {
    val (text, color) = when (winner) {
        GameWinner.DRAW -> "MUTUAL HIT — DRAW!" to SubPalette.MissileGlow
        GameWinner.PLAYER_1 -> if (playerId == PlayerId.PLAYER_1) {
            "VICTORY — YOU SUNK THE ENEMY!" to SubPalette.ReadyGreen
        } else {
            "DEFEAT — YOU WERE HIT BY A MISSILE" to SubPalette.HitRed
        }
        GameWinner.PLAYER_2 -> if (playerId == PlayerId.PLAYER_2) {
            "VICTORY — YOU SUNK THE ENEMY!" to SubPalette.ReadyGreen
        } else {
            "DEFEAT — YOU WERE HIT BY A MISSILE" to SubPalette.HitRed
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(color.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
            .border(1.5.dp, color, RoundedCornerShape(12.dp))
            .padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = color,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
    }
}
