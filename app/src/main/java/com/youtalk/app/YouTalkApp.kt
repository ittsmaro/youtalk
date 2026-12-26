package com.youtalk.app

import android.app.Application
import android.content.Context
import com.youtalk.app.data.local.AppDatabase
import com.youtalk.app.data.prefs.UserPrefsRepository
import com.youtalk.app.data.repository.SessionRepository
import com.youtalk.app.network.GeminiDebriefClient
import com.youtalk.app.network.GeminiKeyValidator
import com.youtalk.app.network.GeminiLiveClient

/** Manual dependency container: one instance per process, no DI framework. */
class AppContainer(context: Context) {
    val prefs: UserPrefsRepository = UserPrefsRepository.create(context)
    private val database = AppDatabase.get(context)
    val sessions: SessionRepository = SessionRepository(database.debriefDao(), prefs)
    val keyValidator: GeminiKeyValidator = GeminiKeyValidator()
    val debriefClient: GeminiDebriefClient = GeminiDebriefClient()
    val liveClient: GeminiLiveClient = GeminiLiveClient()
}

class YouTalkApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    companion object {
        fun container(context: Context): AppContainer =
            (context.applicationContext as YouTalkApp).container
    }
}
