package com.speakup.app.data.remote

import com.speakup.app.BuildConfig
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DynamicBackendUrlInterceptor @Inject constructor() : Interceptor {

    @Volatile
    var activeBaseUrl: String = BuildConfig.BACKEND_BASE_URL

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val targetBase = activeBaseUrl.trim().let { if (it.endsWith("/")) it else "$it/" }.toHttpUrlOrNull()
        if (targetBase == null) {
            return chain.proceed(original)
        }

        val defaultBase = BuildConfig.BACKEND_BASE_URL.toHttpUrlOrNull()
        val origPath = original.url.encodedPath
        val basePathPrefix = targetBase.encodedPath.trimEnd('/')
        val defaultPrefix = defaultBase?.encodedPath?.trimEnd('/').orEmpty()
        val relativePath = if (defaultPrefix.isNotEmpty() && origPath.startsWith(defaultPrefix)) {
            origPath.removePrefix(defaultPrefix)
        } else {
            origPath
        }

        val newUrl = original.url.newBuilder()
            .scheme(targetBase.scheme)
            .host(targetBase.host)
            .port(targetBase.port)
            .encodedPath(basePathPrefix + relativePath)
            .build()

        return chain.proceed(original.newBuilder().url(newUrl).build())
    }
}
