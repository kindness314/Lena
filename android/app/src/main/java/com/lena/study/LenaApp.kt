package com.lena.study

import android.app.Application
import com.lena.study.core.DataRepository
import com.lena.study.core.SfxManager
import com.lena.study.core.StateRepository
import com.lena.study.core.TtsManager
import com.lena.study.core.VoiceSecretStore

class LenaApp : Application() {
    lateinit var dataRepo: DataRepository
        private set
    lateinit var stateRepo: StateRepository
        private set
    lateinit var voiceSecrets: VoiceSecretStore
        private set
    lateinit var tts: TtsManager
        private set
    lateinit var sfx: SfxManager
        private set

    override fun onCreate() {
        super.onCreate()
        dataRepo = DataRepository(this)
        stateRepo = StateRepository(this)
        voiceSecrets = VoiceSecretStore(this)
        tts = TtsManager(this)
        sfx = SfxManager()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN) {
            dataRepo.trimSecondaryCaches()
        }
    }

    override fun onTerminate() {
        tts.shutdown()
        sfx.release()
        super.onTerminate()
    }
}
