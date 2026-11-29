package com.whale.app.ui.feature.download

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.text.isDigitsOnly
import com.whale.app.R
import com.whale.app.ui.util.formatDuration
import com.whale.app.ui.util.isolateLtr
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomRangeSlider(state: RangeSliderState, modifier: Modifier = Modifier) {
    val startInteractionSource = remember { MutableInteractionSource() }
    val endInteractionSource = remember { MutableInteractionSource() }
    val thumbSize = DpSize(4.dp, 24.dp)
    RangeSlider(
        state = state,
        modifier = modifier,
        startInteractionSource = startInteractionSource,
        endInteractionSource = endInteractionSource,
        startThumb = { SliderDefaults.Thumb(interactionSource = startInteractionSource, thumbSize = thumbSize) },
        endThumb = { SliderDefaults.Thumb(interactionSource = endInteractionSource, thumbSize = thumbSize) },
        track = { sliderState -> SliderDefaults.Track(rangeSliderState = sliderState) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoSelectionSlider(
    state: RangeSliderState,
    onDurationClick: () -> Unit,
    onDiscard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val start = formatDuration(state.activeRangeStart.roundToInt()).ifEmpty { "00:00" }
    val end = formatDuration(state.activeRangeEnd.roundToInt()).ifEmpty { "00:00" }
    Column(modifier = modifier) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            CustomRangeSlider(
                state = state,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            )
        }

        Row(
            modifier = Modifier.padding(bottom = 16.dp).align(Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .height(40.dp)
                    .clip(CircleShape)
                    .clickable(
                        onClick = onDurationClick,
                        onClickLabel = stringResource(R.string.clip_edit),
                    ),
            ) {
                Text(
                    text = "$start / $end".isolateLtr(),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 12.dp),
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            TextButton(
                onClick = onDiscard,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(text = stringResource(R.string.clip_discard), modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
fun VideoClipDialog(
    onDismissRequest: () -> Unit,
    initialValue: ClosedFloatingPointRange<Float>,
    valueRange: ClosedFloatingPointRange<Float>,
    onConfirm: (ClosedFloatingPointRange<Float>) -> Unit,
) {
    fun field(seconds: Int): TextFieldValue =
        TextFieldValue("%02d".format(Locale.ROOT, seconds), selection = TextRange(Int.MAX_VALUE))

    var fromMin by remember { mutableStateOf(field(initialValue.start.roundToInt() / 60)) }
    var toMin by remember { mutableStateOf(field(initialValue.endInclusive.roundToInt() / 60)) }
    var fromSec by remember { mutableStateOf(field(initialValue.start.roundToInt() % 60)) }
    var toSec by remember { mutableStateOf(field(initialValue.endInclusive.roundToInt() % 60)) }
    var isError by remember(fromMin.text, toMin.text, fromSec.text, toSec.text) { mutableStateOf(false) }

    val start = stringResource(R.string.clip_start)
    val end = stringResource(R.string.clip_end)
    val minute = "," + stringResource(R.string.clip_minute)
    val second = "," + stringResource(R.string.clip_second)

    fun onDone() {
        val startTime = convertToSecs(fromMin.text, fromSec.text)
        val endTime = convertToSecs(toMin.text, toSec.text)
        val min = valueRange.start.toInt()
        val max = valueRange.endInclusive.toInt()
        if (
            startTime != -1 && endTime != -1 && startTime < endTime &&
            startTime in min..max && endTime in min..max
        ) {
            onConfirm(startTime.toFloat()..endTime.toFloat())
            onDismissRequest()
        } else {
            isError = true
        }
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        icon = { Icon(Icons.Outlined.ContentCut, contentDescription = null) },
        title = { Text(stringResource(R.string.clip_video)) },
        confirmButton = {
            TextButton(onClick = { onDone() }) { Text(stringResource(android.R.string.ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) { Text(stringResource(R.string.action_cancel)) }
        },
        text = {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        ClipTimeField(
                            value = fromMin,
                            onValueChange = { if (it.text.isDigitsOnly()) fromMin = it },
                            imeAction = ImeAction.Next,
                            isError = isError,
                            contentDescription = start + minute,
                            modifier = Modifier.weight(1f),
                        )
                        Text(text = ":", modifier = Modifier.padding(horizontal = 4.dp))
                        ClipTimeField(
                            value = fromSec,
                            onValueChange = { if (it.text.isDigitsOnly()) fromSec = it },
                            imeAction = ImeAction.Next,
                            isError = isError,
                            contentDescription = start + second,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null)
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ClipTimeField(
                            value = toMin,
                            onValueChange = { if (it.text.isDigitsOnly()) toMin = it },
                            imeAction = ImeAction.Next,
                            isError = isError,
                            contentDescription = end + minute,
                            modifier = Modifier.weight(1f),
                        )
                        Text(text = ":", modifier = Modifier.padding(horizontal = 4.dp))
                        ClipTimeField(
                            value = toSec,
                            onValueChange = { if (it.text.isDigitsOnly()) toSec = it },
                            imeAction = ImeAction.Done,
                            isError = isError,
                            contentDescription = end + second,
                            modifier = Modifier.weight(1f),
                            onDone = { onDone() },
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun ClipTimeField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    imeAction: ImeAction,
    isError: Boolean,
    contentDescription: String,
    modifier: Modifier = Modifier,
    onDone: () -> Unit = {},
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.semantics { this.contentDescription = contentDescription },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        singleLine = true,
        isError = isError,
    )
}

private fun convertToSecs(min: String, sec: String): Int {
    val minutes = min.toIntOrNull()?.takeIf { it >= 0 } ?: return -1
    val seconds = sec.toIntOrNull()?.takeIf { it in 0..59 } ?: return -1
    val total = minutes.toLong() * 60 + seconds
    return total.takeIf { it <= Int.MAX_VALUE }?.toInt() ?: -1
}
