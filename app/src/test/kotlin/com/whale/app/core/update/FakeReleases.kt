package com.whale.app.core.update

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.whale.app.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.IOException

/** Answers like GitHub without a network. A `null` [body] means that there is no connection. */
class FakeReleases(scope: CoroutineScope, dispatcher: CoroutineDispatcher) {
    var code = 200
    var body: String? = releaseJson("v99.0.0")
    val requests = mutableListOf<Request>()

    private val http = OkHttpClient.Builder().addInterceptor { chain ->
        requests += chain.request()
        val text = body ?: throw IOException("offline")
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_2).code(code).message("").body(text.toResponseBody()).build()
    }.build()

    val settings = SettingsRepository(MemoryDataStore(), scope)
    val checker = AppUpdateChecker({ http }, settings, dispatcher)

    private class MemoryDataStore : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            transform(data.value).also { data.value = it }
    }

    companion object {
        fun releaseJson(tag: String) =
            """{"tag_name":"$tag","html_url":"https://github.com/TDeepVision/whale/releases/tag/$tag","assets":[]}"""
    }
}
