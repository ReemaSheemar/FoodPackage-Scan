package com.akshi.app

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import com.akshi.app.data.AkshiDatabase
import com.akshi.app.data.AppLanguage
import com.akshi.app.data.AppSettings
import com.akshi.app.data.ProductRepository
import com.akshi.app.data.SettingsRepository
import com.akshi.app.speech.Haptics
import com.akshi.app.speech.Listener
import com.akshi.app.speech.Speaker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AkshiApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.start()
    }
}

/** Everything the screens share. Built once per app launch. */
class AppContainer(val app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val db = AkshiDatabase.create(app)
    val settingsRepo = SettingsRepository(app)
    val products = ProductRepository(app, db)
    val favourites = db.favourites()
    val speaker = Speaker(app)
    val listener = Listener(app)
    val haptics = Haptics(app)
    val taps = com.akshi.app.speech.TapInput()

    val settings: StateFlow<AppSettings?> = settingsRepo.settings
        .stateIn(scope, SharingStarted.Eagerly, null)

    fun start() {
        // Blind users can't see the sheet: every time the microphone opens there is a beep and a short vibration.
        listener.onMicOpened = { haptics.tick() }
        var problemsSpoken = 0
        listener.onProblem = { problem ->
            haptics.problem()
            if (problemsSpoken++ < 3) speaker.say(
                text(
                    if (problem == Listener.Problem.NO_PERMISSION) R.string.voice_no_permission
                    else R.string.voice_unavailable
                ),
                interrupt = false,
            )
        }
        scope.launch { products.seedIfEmpty() }
        scope.launch {
            settingsRepo.settings.collect { s ->
                speaker.setLanguage(s.language.locale)
                speaker.setRate(s.speechRate)
                haptics.enabled = s.vibration
            }
        }
        // Refresh the offline product database at most once a week, only when online.
        scope.launch {
            val s = settingsRepo.settings.first()
            if (System.currentTimeMillis() - s.lastProductSync > 7L * 24 * 3600 * 1000 && products.isOnline()) {
                val saved = products.syncIndianProducts()
                if (saved > 0) settingsRepo.setLastSync(System.currentTimeMillis())
            }
        }
    }

    /** Text in the chosen app language, for speech built outside of Compose. */
    fun strings(language: AppLanguage): Context {
        val config = Configuration(app.resources.configuration)
        config.setLocale(language.locale)
        return app.createConfigurationContext(config)
    }

    fun currentLanguage(): AppLanguage = settings.value?.language ?: AppLanguage.ENGLISH
    fun text(id: Int, vararg args: Any): String = strings(currentLanguage()).getString(id, *args)
}

val Context.container: AppContainer get() = (applicationContext as AkshiApp).container
