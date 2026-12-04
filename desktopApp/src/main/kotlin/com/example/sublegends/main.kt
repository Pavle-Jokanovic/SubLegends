package com.example.sublegends

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.example.sublegends.network.DEFAULT_SERVER_PORT
import com.example.sublegends.server.SubLegendsServer
import com.example.sublegends.ui.DesktopJudgeScreen

fun main() = application {
    var activePort by remember { mutableStateOf(DEFAULT_SERVER_PORT) }
    var singlePlayerMode by remember { mutableStateOf(false) }
    val server = remember(activePort, singlePlayerMode) {
        SubLegendsServer(requestedPort = activePort, singlePlayerMode = singlePlayerMode)
    }

    DisposableEffect(server) {
        server.start()
        onDispose { server.close() }
    }

    val boardState by server.boardState.collectAsState()
    val serverStatus by server.status.collectAsState()

    Window(
        onCloseRequest = {
            server.close()
            exitApplication()
        },
        title = "SubLegends — Judge Console",
        state = rememberWindowState(width = 1120.dp, height = 780.dp),
    ) {
        DesktopJudgeScreen(
            boardState = boardState,
            serverStatus = serverStatus,
            initialPort = activePort,
            singlePlayerMode = singlePlayerMode,
            onRestartServer = { newPort -> activePort = newPort },
            onGameModeChange = { singlePlayerMode = it },
            onResetMatch = { server.resetMatch() },
        )
    }
}
