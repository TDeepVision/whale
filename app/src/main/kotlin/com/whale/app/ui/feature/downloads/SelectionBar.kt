package com.whale.app.ui.feature.downloads

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.whale.app.R
import com.whale.app.ui.theme.WhaleMotion

/** Bar shown at the bottom while items are selected: select-all box, how many of each kind, and delete. */
@Composable
fun SelectionBar(
    counts: SelectionCounts,
    level: SelectionLevel,
    onToggleAll: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BottomAppBar(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                targetState = counts,
                transitionSpec = {
                    val up = targetState.video + targetState.audio > initialState.video + initialState.audio
                    (slideInVertically(WhaleMotion.spatial()) { if (up) it else -it } + fadeIn(WhaleMotion.effects())) togetherWith
                        (slideOutVertically(WhaleMotion.spatial()) { if (up) -it else it } + fadeOut(WhaleMotion.effects()))
                },
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                label = "selectionCount",
            ) { shown ->
                Text(
                    text = stringResource(R.string.selection_by_type, shown.video, shown.audio),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.DeleteSweep, contentDescription = stringResource(R.string.action_delete_selected))
            }
        }
    }
}
