package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.screens.ConsoleScreen
import com.example.ui.theme.InpulseDeckTheme
import com.example.viewmodel.DjViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: DjViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        setContent {
            InpulseDeckTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()

                // Zero-permission Storage Access Framework audio picker (Google Play compliant)
                val audioPicker = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument(),
                ) { uri ->
                    if (uri != null) {
                        viewModel.importLocalTrack(uri)
                    }
                }

                ConsoleScreen(
                    state = state,
                    viewModel = viewModel,
                    onPickAudioFile = {
                        audioPicker.launch(arrayOf("audio/*"))
                    },
                )
            }
        }
    }
}
