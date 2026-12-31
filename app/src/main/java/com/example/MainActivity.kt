package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.GeminiRouter
import com.example.ai.GroqRouter
import com.example.ai.MicBeepSilencer
import com.example.ai.MultiAgentOrchestrator
import com.example.ai.NetworkSpeedMonitor
import com.example.ai.TrendRadarService
import com.example.ai.VoiceQueueManager
import com.example.data.CreatorCrewDatabase
import com.example.data.LocalSettingsStore
import com.example.data.LocalStudioRepository
import com.example.data.TrendCacheStore
import com.example.ui.StudioScreen
import com.example.ui.StudioViewModel
import com.example.ui.theme.CreatorCrewTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CreatorCrewTheme {
                val studioViewModel: StudioViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY]) {
                                "APPLICATION_KEY missing from CreationExtras"
                            }
                            val db = CreatorCrewDatabase.getInstance(app)
                            val settingsStore = LocalSettingsStore(app)
                            val repository = LocalStudioRepository(db.studioDao(), settingsStore)
                            val geminiRouter = GeminiRouter(settingsStore)
                            val groqRouter = GroqRouter(settingsStore)
                            val beepSilencer = MicBeepSilencer(app)
                            val networkMonitor = NetworkSpeedMonitor(app)
                            val trendStore = TrendCacheStore(app)
                            val trendService = TrendRadarService(geminiRouter)
                            val voiceQueue = VoiceQueueManager(app, geminiRouter, beepSilencer)
                            StudioViewModel(
                                repository = repository,
                                orchestrator = MultiAgentOrchestrator(geminiRouter, groqRouter),
                                voiceQueue = voiceQueue,
                                beepSilencer = beepSilencer,
                                networkMonitor = networkMonitor,
                                trendStore = trendStore,
                                trendService = trendService
                            )
                        }
                    }
                )
                StudioScreen(viewModel = studioViewModel)
            }
        }
    }
}
