package com.whale.app.ui.feature.download

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.RangeSliderState
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.whale.app.R
import com.whale.app.domain.model.VideoClip
import com.whale.app.ui.components.ActionDialog
import com.whale.app.ui.components.ButtonLabel
import com.whale.app.ui.util.formatDuration
import com.whale.app.ui.util.isolateLtr
import java.util.Locale
import kotlin.math.roundToInt

/** The range slider of a clip, with its times (tap to type them) and a button that drops it. [duration] is in seconds. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoClipSlider(clip: VideoClip, duration: Int, onChange: (VideoClip) -> Unit, onDiscard: () -> Unit) {
    var showDialog by rememberSaveable { mutableStateOf(false) }
    // A new state for every committed clip, so the thumbs also follow the dialog.
    val state = remember(clip, duration) {
        lateinit var slider: RangeSliderState
        slider = RangeSliderState(
            activeRangeStart = clip.startSeconds.toFloat(),
            activeRangeEnd = clip.endSeconds.toFloat(),
            valueRange = 0f..duration.toFloat(),
            onValueChangeFinished = { onChange(slider.toClip()) },
        )
        slider
    }
    val shown = state.toClip()
    Column {
        ClipRangeSlider(state, Modifier.padding(horizontal = 12.dp))
        Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            val editLabel = stringResource(R.string.clip_edit)
            TextButton(onClick = { showDialog = true }, modifier = Modifier.semantics { onClick(editLabel, null) }) {
                Text(
                    text = "${formatDuration(shown.startSeconds)} / ${formatDuration(shown.endSeconds)}".isolateLtr(),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            TextButton(onClick = onDiscard, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                ButtonLabel(Icons.Outlined.Delete, R.string.clip_discard)
            }
        }
        HorizontalDivider()
    }
    if (showDialog) VideoClipDialog(clip, duration, onDismiss = { showDialog = false }, onConfirm = onChange)
}

@OptIn(ExperimentalMaterial3Api::class)
private fun RangeSliderState.toClip() = VideoClip(activeRangeStart.roundToInt(), activeRangeEnd.roundToInt())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClipRangeSlider(state: RangeSliderState, modifier: Modifier) {
    val start = remember { MutableInteractionSource() }
    val end = remember { MutableInteractionSource() }
    val thumbSize = DpSize(4.dp, 24.dp)
    RangeSlider(
        state = state,
        modifier = modifier,
        startInteractionSource = start,
        endInteractionSource = end,
        startThumb = { SliderDefaults.Thumb(start, thumbSize = thumbSize) },
        endThumb = { SliderDefaults.Thumb(end, thumbSize = thumbSize) },
        track = { SliderDefaults.Track(it) },
    )
}

@Composable
private fun VideoClipDialog(clip: VideoClip, duration: Int, onDismiss: () -> Unit, onConfirm: (VideoClip) -> Unit) {
    val from = remember { ClipTime(clip.startSeconds) }
    val to = remember { ClipTime(clip.endSeconds) }
    val start = from.seconds
    val end = to.seconds
    val isValid = start != null && end != null && start < end && end <= duration
    ActionDialog(
        title = stringResource(R.string.clip_video),
        onDismiss = onDismiss,
        icon = Icons.Outlined.ContentCut,
        canConfirm = isValid,
        onConfirm = { if (start != null && end != null) onConfirm(VideoClip(start, end)) },
    ) {
        // Times read from left to right in every language.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ClipTimeFields(from, stringResource(R.string.clip_start), ImeAction.Next, isError = !isValid)
                Icon(Icons.AutoMirrored.Outlined.ArrowForward, null)
                ClipTimeFields(to, stringResource(R.string.clip_end), ImeAction.Done, isError = !isValid)
            }
        }
    }
}

/** A time being typed as minutes and seconds. */
private class ClipTime(initial: Int) {
    var minutePart by mutableStateOf(field(initial / 60))
    var secondPart by mutableStateOf(field(initial % 60))

    /** Null while the fields do not hold a time. */
    val seconds: Int?
        get() {
            val minutes = minutePart.text.toIntOrNull()?.takeIf { it <= MAX_MINUTES } ?: return null
            return secondPart.text.toIntOrNull()?.takeIf { it <= 59 }?.let { minutes * 60 + it }
        }

    private fun field(value: Int) = TextFieldValue("%02d".format(Locale.ROOT, value), TextRange(Int.MAX_VALUE))

    private companion object {
        const val MAX_MINUTES = 100_000
    }
}

@Composable
private fun RowScope.ClipTimeFields(time: ClipTime, label: String, lastAction: ImeAction, isError: Boolean) {
    ClipTimeField(time.minutePart, "$label, ${stringResource(R.string.clip_minute)}", ImeAction.Next, isError) { time.minutePart = it }
    Text(":", Modifier.padding(horizontal = 4.dp))
    ClipTimeField(time.secondPart, "$label, ${stringResource(R.string.clip_second)}", lastAction, isError) { time.secondPart = it }
}

@Composable
private fun RowScope.ClipTimeField(value: TextFieldValue, label: String, action: ImeAction, isError: Boolean, onChange: (TextFieldValue) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.text.all(Char::isDigit)) onChange(it) },
        modifier = Modifier.weight(1f).semantics { contentDescription = label },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = action),
        singleLine = true,
        isError = isError,
    )
}
