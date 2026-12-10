package com.example

import android.app.Application
import com.example.control.AndroidControlEngine
import com.example.data.JaniDatabase
import com.example.data.JaniRepository
import com.example.data.SecureConfigStore
import com.example.intelligence.ConnectedAiClient
import com.example.intelligence.InternetEngine
import com.example.intelligence.JaniIntelligenceEngine
import com.example.voice.VoiceEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

class JaniApplication : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    lateinit var database: JaniDatabase
        private set
    lateinit var repository: JaniRepository
        private set
    lateinit var configStore: SecureConfigStore
        private set
    lateinit var controlEngine: AndroidControlEngine
        private set
    lateinit var internetEngine: InternetEngine
        private set
    lateinit var aiClient: ConnectedAiClient
        private set
    lateinit var intelligenceEngine: JaniIntelligenceEngine
        private set
    lateinit var voiceEngine: VoiceEngine
        private set

    private val _spokenEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val spokenEvents = _spokenEvents.asSharedFlow()

    override fun onCreate() {
        super.onCreate()
        database = JaniDatabase.getInstance(this)
        repository = JaniRepository(database)
        configStore = SecureConfigStore(this)
        controlEngine = AndroidControlEngine(this)
        internetEngine = InternetEngine(this)
        aiClient = ConnectedAiClient()
        intelligenceEngine = JaniIntelligenceEngine(internetEngine, aiClient)
        voiceEngine = VoiceEngine(this) { transcript ->
            appScope.launch { _spokenEvents.emit(transcript) }
        }
    }
}
