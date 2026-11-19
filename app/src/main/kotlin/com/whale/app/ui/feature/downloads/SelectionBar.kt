package com.whale.app.ui.feature.downloads

import androidx.compose.foundation.layout.Row
import com.whale.app.ui.theme.WhaleMotion
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.whale.app.R

/** Bar shown at the bottom while items are selected: select-all box, how many, and delete. */
@Composable
fun SelectionBar(
    count: Int,
    level: SelectionLevel,
    onToggleAll: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TriStateCheckbox(
                state = when (level) {
                    SelectionLevel.All -> ToggleableState.On
                    SelectionLevel.Some -> ToggleableState.Indeterminate
                    SelectionLevel.None -> ToggleableState.Off
                },
                onClick = onToggleAll,
            )
            AnimatedContent(
                targetState = count,
                transitionSpec = {
                    val up = targetState > initialState
                    (slideInVertically(WhaleMotion.spatial()) { if (up) it else -it } + fadeIn(WhaleMotion.effects())) togetherWith
                        (slideOutVertically(WhaleMotion.spatial()) { if (up) -it else it } + fadeOut(WhaleMotion.effects()))
                },
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                label = "selectionCount",
            ) { shown ->
                Text(text = pluralStringResource(R.plurals.selection_count, shown, shown), style = MaterialTheme.typography.titleSmall)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.action_delete_selected))
            }
        }
    }
}
