package com.whale.app.ui.feature.download

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.whale.app.R
import com.whale.app.ui.components.ButtonLabel
import kotlinx.coroutines.launch

/** A bottom sheet that ends in Cancel and Download. Both slide it down before they act, like Seal. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadSheet(onDismiss: () -> Unit, onDownload: () -> Unit, canDownload: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun closeThen(action: () -> Unit) {
        scope.launch { sheetState.hide() }.invokeOnCompletion { action() }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Column(Modifier.weight(1f, fill = false), content = content)
            Row(
                Modifier.fillMaxWidth().padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            ) {
                OutlinedButton(onClick = { closeThen(onDismiss) }) { ButtonLabel(Icons.Outlined.Cancel, R.string.action_cancel) }
                Button(onClick = { closeThen(onDownload) }, enabled = canDownload) { ButtonLabel(Icons.Outlined.DownloadDone, R.string.action_download) }
            }
        }
    }
}
