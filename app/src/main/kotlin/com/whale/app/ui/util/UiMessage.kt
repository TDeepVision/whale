package com.whale.app.ui.util

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalResources
import kotlinx.coroutines.flow.Flow

/** A message for a snackbar. The screen turns it into text, because only its resources follow the app language. */
class UiMessage(@param:StringRes private val text: Int, private vararg val args: Any) {
    fun resolve(resources: Resources): String = resources.getString(text, *args)
}

/** Shows [messages] one after the other. */
@Composable
fun SnackbarMessages(messages: Flow<UiMessage>, snackbar: SnackbarHostState) {
    val resources = LocalResources.current
    LaunchedEffect(messages, resources) { messages.collect { snackbar.showSnackbar(it.resolve(resources)) } }
}
