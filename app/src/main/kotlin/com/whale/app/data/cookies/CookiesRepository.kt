package com.whale.app.data.cookies

import android.content.Context
import com.whale.app.data.db.CookieProfileDao
import com.whale.app.data.db.CookieProfileEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CookiesRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val dao: CookieProfileDao,
    private val reader: WebViewCookieReader,
) {
    private val file = File(context.filesDir, "cookies.txt")

    suspend fun exportFromWebView(): Result<Int> = withContext(Dispatchers.IO) {
        reader.readAll().mapCatching { cookies ->
            file.writeText(cookies.toNetscapeFile())
            cookies.size
        }
    }

    suspend fun importText(text: String, sourceName: String): Result<Int> = withContext(Dispatchers.IO) {
        parseNetscape(text).mapCatching { cookies ->
            dao.insert(CookieProfileEntity(url = sourceName, content = text))
            writeMerged()
            cookies.size
        }
    }

    suspend fun rewriteFromProfiles() = withContext(Dispatchers.IO) { writeMerged() }

    suspend fun clear() {
        withContext(Dispatchers.IO) { file.delete() }
    }

    fun stats(): Pair<Int, Int> {
        val cookies = parseNetscape(readContents()).getOrNull().orEmpty()
        return cookies.size to cookies.map { it.domain }.distinct().size
    }

    fun readContents(): String = file.takeIf { it.isFile }?.readText().orEmpty()

    private suspend fun writeMerged() {
        val contents = dao.observeAll().first().map { it.content }
        file.writeText(mergeCookieFiles(contents))
    }
}
