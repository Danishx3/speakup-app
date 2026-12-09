package com.speakup.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.speakup.app.data.local.UserPreferencesDataSource
import com.speakup.app.data.remote.BackendAuthInterceptor
import com.speakup.app.data.remote.DynamicBackendUrlInterceptor
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class SpeakUpApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var preferencesDataSource: UserPreferencesDataSource

    @Inject
    lateinit var urlInterceptor: DynamicBackendUrlInterceptor

    @Inject
    lateinit var authInterceptor: BackendAuthInterceptor

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            urlInterceptor.activeBaseUrl = preferencesDataSource.backendUrl.first()
            preferencesDataSource.userProfile.collect { profile ->
                authInterceptor.localUserId = profile.uid
            }
        }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
