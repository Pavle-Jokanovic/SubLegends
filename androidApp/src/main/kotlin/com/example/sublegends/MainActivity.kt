package com.example.sublegends

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import com.example.sublegends.client.discoverLanHost
import com.example.sublegends.state.AndroidGameController
import com.example.sublegends.ui.AndroidControllerScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var controller: AndroidGameController

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        controller = AndroidGameController()

        setContent {
            val uiState by controller.uiState.collectAsState()
            val scope = rememberCoroutineScope()

            AndroidControllerScreen(
                uiState = uiState,
                onHostChange = controller::updateHostInput,
                onPortChange = controller::updatePortInput,
                onPreferredPlayerChange = controller::updatePreferredPlayer,
                onScanLan = {
                    scope.launch {
                        controller.setScanningLan(scanning = true)
                        val found = discoverLanHost()
                        if (found != null) {
                            controller.setScanningLan(
                                scanning = false,
                                discoveredHost = found.hostAddress,
                                discoveredPort = found.port,
                            )
                        } else {
                            controller.setScanningLan(
                                scanning = false,
                                error = "No SubLegends desktop host found on LAN. Enter IP manually.",
                            )
                        }
                    }
                },
                onConnect = controller::connect,
                onDisconnect = controller::disconnect,
                onSelectDirection = controller::selectDirection,
                onSelectAction = controller::selectAction,
                onLockInTurn = controller::lockInTurn,
            )
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::controller.isInitialized) {
            controller.close()
        }
    }
}
