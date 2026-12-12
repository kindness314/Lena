package com.lena.study

import android.app.Application
import com.lena.study.core.DataRepository
import com.lena.study.core.StateRepository
import com.lena.study.core.TtsManager

class LenaApp : Application() {
    lateinit var dataRepo: DataRepository
        private set
    lateinit var stateRepo: StateRepository
        private set
    lateinit var tts: TtsManager
        private set

    override fun onCreate() {
        super.onCreate()
        dataRepo = DataRepository(this)
        stateRepo = StateRepository(this)
        tts = TtsManager(this)
    }

    override fun onTerminate() {
        tts.shutdown()
        super.onTerminate()
    }
}
