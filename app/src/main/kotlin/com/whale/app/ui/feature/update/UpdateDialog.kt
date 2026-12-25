package com.whale.app.ui.feature.update

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.whale.app.R
import com.whale.app.core.update.AppUpdate
import com.whale.app.ui.components.ActionDialog

/** Offers [update]; the browser downloads it, so whale needs no permission to install apps. */
@Composable
fun UpdateDialog(update: AppUpdate, onOpenUrl: (String) -> Unit, onDismiss: () -> Unit) {
    ActionDialog(
        title = stringResource(R.string.update_available),
        onDismiss = onDismiss,
        icon = Icons.Outlined.Update,
        confirm = R.string.update_download,
        dismiss = R.string.update_later,
        onConfirm = { onOpenUrl(update.url) },
    ) {
        Text(stringResource(R.string.update_version, update.version), style = MaterialTheme.typography.titleMedium)
        if (update.notes.isNotEmpty()) {
            Text(
                text = update.notes,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
            )
        }
    }
}
