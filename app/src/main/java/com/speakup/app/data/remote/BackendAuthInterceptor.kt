package com.speakup.app.data.remote

import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.speakup.app.BuildConfig
import okhttp3.Interceptor
import okhttp3.Response
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackendAuthInterceptor @Inject constructor(
    private val firebaseAuth: FirebaseAuth
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val builder = original.newBuilder()

        val fbUser = firebaseAuth.currentUser
        if (fbUser != null) {
            val token = runCatching {
                Tasks.await(fbUser.getIdToken(false), 5, TimeUnit.SECONDS).token
            }.getOrNull()
            if (!token.isNullOrBlank()) {
                builder.header("Authorization", "Bearer $token")
            }
        } else if (BuildConfig.DEBUG) {
            builder.header("X-Dev-User-Id", "android-demo-user")
        }

        return chain.proceed(builder.build())
    }
}
