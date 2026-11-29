// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.whale.app.ui.theme.LocalPaletteStyleIndex
import com.whale.app.ui.theme.LocalSeedColor
import com.whale.app.ui.theme.PaletteStyles
import com.whale.app.ui.theme.STYLE_MONOCHROME
import com.whale.app.ui.theme.STYLE_TONAL_SPOT
import com.whale.app.ui.theme.monet.LocalTonalPalettes
import com.whale.app.ui.theme.monet.PaletteStyle
import com.whale.app.ui.theme.monet.TonalPalettes
import com.whale.app.ui.theme.monet.TonalPalettes.Companion.toTonalPalettes
import com.whale.app.ui.theme.monet.a1
import com.whale.app.ui.theme.monet.a2
import com.whale.app.ui.theme.monet.a3

@Composable
fun ColorPage(
    color: Color,
    dynamicColor: Boolean,
    onSelect: (seedColor: Int, styleIndex: Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
    ) {
        PaletteStyles.subList(STYLE_TONAL_SPOT, STYLE_MONOCHROME).forEachIndexed { index, style ->
            ColorButton(
                color = color,
                index = index,
                tonalStyle = style,
                dynamicColor = dynamicColor,
            ) {
                onSelect(color.toArgb(), index)
            }
        }
    }
}

@Composable
fun MonochromePage(dynamicColor: Boolean, onSelect: () -> Unit) {
    val selected = LocalPaletteStyleIndex.current == STYLE_MONOCHROME && !dynamicColor
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
    ) {
        val palettes = remember { Color.Black.toTonalPalettes(PaletteStyle.Monochrome) }
        ColorButtonImpl(tonalPalettes = palettes, selected = selected, onClick = onSelect)
    }
}

@Composable
fun RowScope.ColorButton(
    color: Color,
    index: Int,
    tonalStyle: PaletteStyle,
    dynamicColor: Boolean,
    onClick: () -> Unit,
) {
    val selected =
        !dynamicColor &&
            LocalSeedColor.current == color.toArgb() &&
            LocalPaletteStyleIndex.current == index
    val palettes = remember(color, tonalStyle) { color.toTonalPalettes(tonalStyle) }
    ColorButtonImpl(tonalPalettes = palettes, selected = selected, onClick = onClick)
}

@Composable
fun RowScope.ColorButtonImpl(
    tonalPalettes: TonalPalettes,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cardColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
) {
    val containerSize by animateDpAsState(targetValue = if (selected) 28.dp else 0.dp)
    val iconSize by animateDpAsState(targetValue = if (selected) 16.dp else 0.dp)

    Surface(
        modifier =
            modifier
                .padding(4.dp)
                .sizeIn(minWidth = 64.dp, minHeight = 64.dp, maxWidth = 80.dp, maxHeight = 80.dp)
                .weight(1f, fill = false)
                .aspectRatio(1f),
        shape = RoundedCornerShape(16.dp),
        color = cardColor,
        onClick = onClick,
    ) {
        CompositionLocalProvider(LocalTonalPalettes provides tonalPalettes) {
            val color1 = 80.a1
            val color2 = 90.a2
            val color3 = 60.a3
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Box(
                    modifier =
                        Modifier.size(48.dp)
                            .clip(CircleShape)
                            .drawBehind { drawCircle(color1) }
                ) {
                    Surface(
                        color = color2,
                        modifier = Modifier.align(Alignment.BottomStart).size(24.dp),
                    ) {}
                    Surface(
                        color = color3,
                        modifier = Modifier.align(Alignment.BottomEnd).size(24.dp),
                    ) {}
                    Box(
                        modifier =
                            Modifier.align(Alignment.Center)
                                .clip(CircleShape)
                                .size(containerSize)
                                .drawBehind { drawCircle(containerColor) }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            modifier = Modifier.size(iconSize).align(Alignment.Center),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PagerIndicator(pagerState: PagerState, pageCount: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 12.dp).clearAndSetSemantics {},
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(pageCount) { page ->
            Box(
                modifier =
                    Modifier.padding(horizontal = 3.dp)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(
                            if (pagerState.currentPage == page) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        )
            )
        }
    }
}
