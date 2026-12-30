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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
                var pendingSamplerSlot by remember { mutableIntStateOf(0) }

                // Zero-permission Storage Access Framework audio picker (Google Play compliant)
                val audioPicker = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument(),
                ) { uri ->
                    if (uri != null) {
                        viewModel.importLocalTrack(uri)
                    }
                }

                // Zero-permission SAF picker for loading custom audio clips into Sampler pads 1..4
                val samplerPicker = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument(),
                ) { uri ->
                    if (uri != null) {
                        viewModel.loadCustomSampler(pendingSamplerSlot, uri)
                    }
                }

                ConsoleScreen(
                    state = state,
                    viewModel = viewModel,
                    onPickAudioFile = {
                        audioPicker.launch(arrayOf("audio/*"))
                    },
                    onPickSamplerFile = { slot ->
                        pendingSamplerSlot = slot
                        samplerPicker.launch(arrayOf("audio/*"))
                    },
                )
            }
        }
    }
}
