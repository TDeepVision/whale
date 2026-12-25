package com.whale.app.core.device

import android.content.Context
import android.net.ConnectivityManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class NetworkMonitor @Inject constructor(@ApplicationContext private val context: Context) {
    /** True when the active network is metered (mobile data, or a Wi-Fi marked as metered). */
    fun isMetered(): Boolean =
        context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: false
}
