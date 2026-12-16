package com.lena.study

import android.app.Application
import com.lena.study.core.DataRepository
import com.lena.study.core.KokoroTtsEngine
import com.lena.study.core.Live2dModelManager
import com.lena.study.core.SfxManager
import com.lena.study.core.StateRepository
import com.lena.study.core.StoryArtPackManager
import com.lena.study.core.TtsManager
import com.lena.study.core.VoiceSecretStore
import com.lena.study.ui.components.clearLive2dRigCache

class LenaApp : Application() {
    lateinit var dataRepo: DataRepository
        private set
    lateinit var stateRepo: StateRepository
        private set
    lateinit var voiceSecrets: VoiceSecretStore
        private set
    lateinit var kokoro: KokoroTtsEngine
        private set
    lateinit var storyArtPacks: StoryArtPackManager
        private set
    lateinit var live2dModels: Live2dModelManager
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
        kokoro = KokoroTtsEngine(this)
        storyArtPacks = StoryArtPackManager(this)
        live2dModels = Live2dModelManager(this, deferLoad = true)
        tts = TtsManager(this, kokoro)
        sfx = SfxManager()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN) {
            dataRepo.trimSecondaryCaches()
        }
        // 仅在真正内存吃紧或进入后台回收级时异步/非阻塞释放 Kokoro 与 Live2D 位图缓存（防 ANR 与 LMK）
        if (level >= TRIM_MEMORY_BACKGROUND || level == TRIM_MEMORY_RUNNING_CRITICAL) {
            clearLive2dRigCache()
            kokoro.tryReleaseEngine()
        }
    }

    override fun onTerminate() {
        tts.shutdown()
        kokoro.releaseEngine()
        sfx.release()
        super.onTerminate()
    }
}
