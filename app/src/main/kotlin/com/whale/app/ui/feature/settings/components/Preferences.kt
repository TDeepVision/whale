// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.components

import androidx.annotation.StringRes
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.whale.app.R
import com.whale.app.ui.components.CollapsingPage
import com.whale.app.ui.components.copy

internal fun Color.applyOpacity(enabled: Boolean): Color = if (enabled) this else copy(alpha = 0.62f)

private val titleStyle: TextStyle @Composable get() = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp)

/** The layout every settings row shares: icon, title over description, then [trailing]. */
@Composable
private fun PreferenceRow(
    title: String,
    description: String?,
    icon: ImageVector?,
    enabled: Boolean,
    modifier: Modifier,
    leading: (@Composable () -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        when {
            leading != null -> leading()
            icon != null -> PreferenceIcon(icon, enabled)
            else -> Spacer(Modifier.width(8.dp))
        }
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = titleStyle, color = MaterialTheme.colorScheme.onBackground.applyOpacity(enabled))
            if (!description.isNullOrEmpty()) {
                Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant.applyOpacity(enabled))
            }
        }
        trailing()
    }
}

@Composable
fun PreferenceIcon(icon: ImageVector, enabled: Boolean = true) {
    Icon(icon, null, Modifier.padding(start = 8.dp, end = 16.dp).size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.applyOpacity(enabled))
}

@Composable
private fun RowDivider() {
    VerticalDivider(Modifier.height(32.dp).padding(horizontal = 8.dp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f))
}

@Composable
private fun PreferenceToggle(checked: Boolean, enabled: Boolean, modifier: Modifier, interactions: MutableInteractionSource? = null, onChange: ((Boolean) -> Unit)? = null) {
    Switch(
        checked = checked,
        onCheckedChange = onChange,
        modifier = modifier,
        enabled = enabled,
        thumbContent = if (checked) { { Icon(Icons.Outlined.Check, null, Modifier.size(SwitchDefaults.IconSize)) } } else null,
        interactionSource = interactions,
    )
}

/** A row that opens something. [trailing] sits behind a divider. */
@Composable
fun PreferenceItem(
    title: String,
    description: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClickLabel: String? = null,
    onLongClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val modifier = if (onClick == null) {
        Modifier
    } else {
        Modifier.combinedClickable(
            enabled = enabled,
            onClickLabel = onClickLabel,
            onLongClickLabel = onLongClickLabel,
            onLongClick = onLongClick,
            onClick = onClick,
        )
    }
    PreferenceRow(title, description, icon, enabled, modifier, leading) {
        if (trailing != null) {
            RowDivider()
            trailing()
        }
    }
}

/** A row that is one big switch. */
@Composable
fun PreferenceSwitch(title: String, checked: Boolean, description: String? = null, icon: ImageVector? = null, enabled: Boolean = true, onToggle: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val modifier = Modifier.toggleable(checked, interactions, LocalIndication.current, enabled, Role.Switch) { onToggle() }
    PreferenceRow(title, description, icon, enabled, modifier) {
        PreferenceToggle(checked, enabled, Modifier.padding(start = 12.dp, end = 6.dp), interactions)
    }
}

/** A row that opens something and has its own switch behind a divider. */
@Composable
fun PreferenceSplitSwitch(title: String, checked: Boolean, description: String? = null, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit, onToggle: () -> Unit) {
    val modifier = Modifier.clickable(enabled = enabled, onClickLabel = stringResource(R.string.action_open), onClick = onClick)
    PreferenceRow(title, description, icon, enabled, modifier) {
        RowDivider()
        PreferenceToggle(checked, enabled, Modifier.padding(horizontal = 6.dp).semantics { contentDescription = title }) { onToggle() }
    }
}

/** A radio row of a full-page choice. */
@Composable
fun PreferenceChoice(text: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick).padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f), style = titleStyle)
        RadioButton(selected, onClick = null, Modifier.padding(horizontal = 12.dp))
    }
}

@Composable
fun PreferenceInfo(text: String) {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(Icons.Outlined.Info, null)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

/** A settings page: the collapsing bar over a list of rows. */
@Composable
fun SettingsPage(@StringRes title: Int, onNavigateBack: () -> Unit, snackbar: SnackbarHostState? = null, rows: LazyListScope.() -> Unit) {
    CollapsingPage(stringResource(title), onNavigateBack, snackbar) { padding -> LazyColumn(contentPadding = padding, content = rows) }
}

// The rows of a settings page by string resource. The title identifies a row, so it keeps its state when hints appear above it.

fun LazyListScope.subtitle(@StringRes text: Int) = item(contentType = "subtitle") {
    Text(
        text = stringResource(text),
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.labelLarge,
    )
}

fun LazyListScope.info(@StringRes text: Int) = item(contentType = "info") { PreferenceInfo(stringResource(text)) }

fun LazyListScope.preference(@StringRes title: Int, @StringRes description: Int, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) =
    item(title, "item") { PreferenceItem(stringResource(title), stringResource(description), icon, enabled, onClick = onClick) }

fun LazyListScope.preference(@StringRes title: Int, description: String, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) =
    item(title, "item") { PreferenceItem(stringResource(title), description, icon, enabled, onClick = onClick) }

fun LazyListScope.switch(@StringRes title: Int, @StringRes description: Int?, icon: ImageVector?, checked: Boolean, enabled: Boolean = true, onToggle: () -> Unit) =
    item(title, "switch") { PreferenceSwitch(stringResource(title), checked, description?.let { stringResource(it) }, icon, enabled, onToggle) }

fun LazyListScope.splitSwitch(
    @StringRes title: Int,
    @StringRes description: Int,
    icon: ImageVector,
    checked: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    onToggle: () -> Unit,
) = item(title, "splitSwitch") { PreferenceSplitSwitch(stringResource(title), checked, stringResource(description), icon, enabled, onClick, onToggle) }
