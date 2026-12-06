package com.example.sublegends.state

import com.example.sublegends.client.SubClientTransport
import com.example.sublegends.client.TcpSubClientTransport
import com.example.sublegends.game.Direction
import com.example.sublegends.game.GamePhase
import com.example.sublegends.game.PlayerId
import com.example.sublegends.game.PlayerSnapshot
import com.example.sublegends.game.PlayerTileViewState
import com.example.sublegends.game.TurnAction
import com.example.sublegends.game.TurnSubmission
import com.example.sublegends.game.buildPlayerTileView
import com.example.sublegends.network.ClientMessage
import com.example.sublegends.network.DEFAULT_SERVER_PORT
import com.example.sublegends.network.ServerMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AndroidUiState(
    val hostInput: String = "",
    val portInput: String = DEFAULT_SERVER_PORT.toString(),
    val preferredPlayer: PlayerId? = null,
    val isConnecting: Boolean = false,
    val isScanningLan: Boolean = false,
    val snapshot: PlayerSnapshot? = null,
    val selectedDirection: Direction? = null,
    val selectedAction: TurnAction = TurnAction.MOVE,
    val errorMessage: String? = null,
) {
    val isConnected: Boolean get() = snapshot != null

    val tileView: PlayerTileViewState?
        get() = snapshot?.let { snap ->
            buildPlayerTileView(
                position = snap.position,
                facing = selectedDirection ?: snap.facing,
                gridSize = snap.gridSize,
            )
        }

    val canLockTurn: Boolean
        get() {
            val snap = snapshot ?: return false
            val direction = selectedDirection ?: return false
            if (snap.phase != GamePhase.IN_PROGRESS || snap.lockedIn) return false
            val view = tileView ?: return false
            if (selectedAction == TurnAction.MISSILE && !snap.canFireMissile) return false
            return selectedAction != TurnAction.MOVE || !view.hasWall(direction)
        }
}

class AndroidGameController(
    private val transport: SubClientTransport = TcpSubClientTransport(),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) {
    private val _uiState = MutableStateFlow(AndroidUiState())
    val uiState: StateFlow<AndroidUiState> = _uiState.asStateFlow()

    init {
        scope.launch {
            transport.incomingMessages.collect { message ->
                handleServerMessage(message)
            }
        }
        scope.launch {
            transport.connectionClosed.collect { reason ->
                _uiState.update { current ->
                    if (current.snapshot == null && !current.isConnecting) {
                        current
                    } else {
                        current.copy(
                            isConnecting = false,
                            snapshot = null,
                            selectedDirection = null,
                            selectedAction = TurnAction.MOVE,
                            errorMessage = reason ?: current.errorMessage ?: "Disconnected from desktop judge.",
                        )
                    }
                }
            }
        }
    }

    fun updateHostInput(value: String) {
        _uiState.update { it.copy(hostInput = value, errorMessage = null) }
    }

    fun updatePortInput(value: String) {
        _uiState.update { it.copy(portInput = value.filter(Char::isDigit).take(5), errorMessage = null) }
    }

    fun updatePreferredPlayer(playerId: PlayerId?) {
        _uiState.update { it.copy(preferredPlayer = playerId) }
    }

    fun setScanningLan(scanning: Boolean, discoveredHost: String? = null, discoveredPort: Int? = null, error: String? = null) {
        _uiState.update { current ->
            current.copy(
                isScanningLan = scanning,
                hostInput = discoveredHost ?: current.hostInput,
                portInput = discoveredPort?.toString() ?: current.portInput,
                errorMessage = error,
            )
        }
    }

    fun connect() {
        val state = _uiState.value
        val host = state.hostInput.trim()
        val port = state.portInput.toIntOrNull()
        if (host.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Enter the Desktop LAN IP address.") }
            return
        }
        if (port == null || port !in 1..65535) {
            _uiState.update { it.copy(errorMessage = "Enter a valid port (1-65535).") }
            return
        }

        _uiState.update { it.copy(isConnecting = true, errorMessage = null) }
        scope.launch {
            val result = transport.connect(host, port, state.preferredPlayer)
            result.onFailure { throwable ->
                _uiState.update {
                    it.copy(
                        isConnecting = false,
                        errorMessage = throwable.message ?: "Could not connect to $host:$port",
                    )
                }
            }
        }
    }

    fun disconnect() {
        transport.disconnect()
        _uiState.update {
            it.copy(
                isConnecting = false,
                snapshot = null,
                selectedDirection = null,
                selectedAction = TurnAction.MOVE,
                errorMessage = null,
            )
        }
    }

    fun selectDirection(direction: Direction) {
        val current = _uiState.value
        val snap = current.snapshot ?: return
        if (snap.lockedIn || snap.phase != GamePhase.IN_PROGRESS) return
        _uiState.update { it.copy(selectedDirection = direction, errorMessage = null) }
    }

    fun selectAction(action: TurnAction) {
        val current = _uiState.value
        val snap = current.snapshot ?: return
        if (snap.lockedIn || snap.phase != GamePhase.IN_PROGRESS) return
        _uiState.update { it.copy(selectedAction = action, errorMessage = null) }
    }

    fun lockInTurn() {
        val state = _uiState.value
        val snap = state.snapshot ?: return
        val direction = state.selectedDirection
        if (direction == null) {
            _uiState.update { it.copy(errorMessage = "Choose a direction first.") }
            return
        }
        if (snap.phase != GamePhase.IN_PROGRESS || snap.lockedIn) return

        if (state.selectedAction == TurnAction.MISSILE && !snap.canFireMissile) {
            _uiState.update {
                it.copy(errorMessage = "Missile cooldown: wait one turn before firing again.")
            }
            return
        }

        val tileView = buildPlayerTileView(snap.position, direction, snap.gridSize)
        if (state.selectedAction == TurnAction.MOVE && !tileView.canMoveInFacingDirection) {
            _uiState.update {
                it.copy(errorMessage = "Wall ahead (${direction.label}) — cannot move beyond the grid.")
            }
            return
        }

        val submission = TurnSubmission(
            playerId = snap.playerId,
            turnNumber = snap.turnNumber,
            reportedPosition = snap.position,
            direction = direction,
            action = state.selectedAction,
        )
        scope.launch {
            val sendResult = transport.send(ClientMessage.LockTurn(submission))
            sendResult.onFailure { throwable ->
                _uiState.update {
                    it.copy(errorMessage = throwable.message ?: "Failed to send turn to desktop judge.")
                }
            }
        }
    }

    fun close() {
        transport.disconnect()
        scope.cancel()
    }

    private fun handleServerMessage(message: ServerMessage) {
        when (message) {
            is ServerMessage.JoinAccepted -> {
                _uiState.update {
                    it.copy(
                        isConnecting = false,
                        snapshot = message.snapshot,
                        selectedDirection = null,
                        selectedAction = TurnAction.MOVE,
                        errorMessage = null,
                    )
                }
            }

            is ServerMessage.JoinRejected -> {
                transport.disconnect()
                _uiState.update {
                    it.copy(
                        isConnecting = false,
                        snapshot = null,
                        errorMessage = message.reason,
                    )
                }
            }

            is ServerMessage.StateSync -> {
                _uiState.update { current ->
                    val turnChanged = current.snapshot?.turnNumber != message.snapshot.turnNumber ||
                        current.snapshot?.phase != message.snapshot.phase
                    current.copy(
                        isConnecting = false,
                        snapshot = message.snapshot,
                        selectedDirection = if (turnChanged) null else current.selectedDirection,
                        selectedAction = if (turnChanged) TurnAction.MOVE else current.selectedAction,
                        errorMessage = null,
                    )
                }
            }

            is ServerMessage.ActionRejected -> {
                _uiState.update {
                    it.copy(
                        snapshot = message.snapshot,
                        errorMessage = message.reason,
                    )
                }
            }
        }
    }
}
