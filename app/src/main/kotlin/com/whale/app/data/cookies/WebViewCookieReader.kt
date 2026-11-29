package com.whale.app.data.cookies

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.webkit.CookieManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WebViewCookieReader @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    suspend fun readAll(): Result<List<NetscapeCookie>> = withContext(Dispatchers.IO) {
        CookieManager.getInstance().flush()
        val file = context.dataDir.resolve(COOKIES_PATH)
        if (!file.isFile) return@withContext Result.failure(IllegalStateException(NO_COOKIES))
        runCatching {
            SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.query("cookies", COLUMNS, null, null, null, null, null).use { cursor ->
                    buildList {
                        while (cursor.moveToNext()) {
                            val hostKey = cursor.getString(0)
                            val (domain, includeSubdomains) = normalizeHost(hostKey)
                            add(
                                NetscapeCookie(
                                    domain = domain,
                                    includeSubdomains = includeSubdomains,
                                    path = cursor.getString(2),
                                    secure = cursor.getLong(5) == 1L,
                                    expiry = chromiumExpiryToUnix(cursor.getLong(1)),
                                    name = cursor.getString(3),
                                    value = cursor.getString(4),
                                )
                            )
                        }
                    }
                }
            }
        }.mapCatching { cookies ->
            if (cookies.isEmpty()) throw IllegalStateException(NO_COOKIES)
            cookies
        }
    }

    fun clearAll() {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
    }

    private companion object {
        const val COOKIES_PATH = "app_webview/Default/Cookies"
        const val NO_COOKIES = "There are no cookies in the WebView yet. Log in first."
        val COLUMNS = arrayOf("host_key", "expires_utc", "path", "name", "value", "is_secure")
    }
}
