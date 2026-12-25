package com.whale.app.data.cookies

import android.content.Context
import android.webkit.CookieManager
import com.whale.app.data.db.CookieProfileDao
import com.whale.app.data.db.CookieProfileEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class CookieStats(val cookies: Int = 0, val sites: Int = 0)

/** The saved cookie profiles and the merged `cookies.txt` that yt-dlp reads. */
@Singleton
class CookiesRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val dao: CookieProfileDao,
    private val reader: WebViewCookieReader,
) {
    private val file = File(context.filesDir, "cookies.txt")
    private val _stats = MutableStateFlow(CookieStats())

    val profiles: Flow<List<CookieProfileEntity>> = dao.observeAll()

    /** What `cookies.txt` holds now. */
    val stats: StateFlow<CookieStats> = _stats.asStateFlow()

    /** yt-dlp also updates the file, so screens refresh the numbers when they open. */
    suspend fun refreshStats() = withContext(Dispatchers.IO) {
        val cookies = parseNetscape(readContents()).getOrNull().orEmpty()
        _stats.value = CookieStats(cookies.size, cookies.distinctBy { it.domain }.size)
    }

    fun readContents(): String = file.takeIf { it.isFile }?.readText().orEmpty()

    /** The cookies of the in-app browser as a Netscape file. */
    suspend fun webViewCookies(): Result<String> = reader.readAll().map { it.toNetscapeFile() }

    /** Saves [profile]; new cookies for a site that already has a profile replace it. */
    suspend fun save(profile: CookieProfileEntity) {
        val existing = if (profile.id == 0L && profile.content.isNotEmpty()) dao.observeAll().first().firstOrNull { it.url == profile.url } else null
        val target = profile.copy(id = existing?.id ?: profile.id)
        if (target.id == 0L) dao.insert(target) else dao.update(target)
        writeMerged()
    }

    suspend fun delete(profile: CookieProfileEntity) {
        dao.delete(profile)
        writeMerged()
    }

    suspend fun importText(text: String, sourceName: String): Result<Int> = parseNetscape(text).mapCatching { cookies ->
        dao.insert(CookieProfileEntity(url = sourceName, content = text))
        writeMerged()
        cookies.size
    }

    /** Forgets every cookie. The profiles stay as a list of sites, without the content that would bring the cookies back. */
    suspend fun clearAll() {
        withContext(Dispatchers.Main) { CookieManager.getInstance().removeAllCookies(null) }
        dao.clearContents()
        withContext(Dispatchers.IO) {
            CookieManager.getInstance().flush()
            file.delete()
        }
        refreshStats()
    }

    private suspend fun writeMerged() {
        val contents = dao.observeAll().first().map { it.content }
        withContext(Dispatchers.IO) { file.writeText(mergeCookieFiles(contents)) }
        refreshStats()
    }
}
