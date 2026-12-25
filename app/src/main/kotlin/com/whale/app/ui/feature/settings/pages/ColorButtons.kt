// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.whale.app.ui.theme.monet.TonalPalettes
import com.whale.app.ui.theme.monet.TonalPalettes.Companion.toTonalPalettes
import com.whale.app.ui.theme.paletteStyleAt

/** One pager page: a button for each palette style of [color]. [selectedStyle] is null when another colour is in use. */
@Composable
fun ColorPage(color: Color, styles: IntRange, selectedStyle: Int?, onSelect: (styleIndex: Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        for (index in styles) {
            val palettes = remember(color, index) { color.toTonalPalettes(paletteStyleAt(index)) }
            ColorButton(palettes, selectedStyle == index) { onSelect(index) }
        }
    }
}

@Composable
private fun RowScope.ColorButton(palettes: TonalPalettes, selected: Boolean, onClick: () -> Unit) {
    val mark by animateDpAsState(if (selected) 28.dp else 0.dp, label = "colorMark")
    Surface(
        modifier = Modifier.padding(4.dp).weight(1f, fill = false).sizeIn(minWidth = 64.dp, maxWidth = 80.dp).aspectRatio(1f),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        onClick = onClick,
    ) {
        val (top, start, end) = remember(palettes) { listOf(palettes.accent1(80.0), palettes.accent2(90.0), palettes.accent3(60.0)) }
        Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(48.dp).clip(CircleShape)) {
                val half = Size(size.width / 2, size.height / 2)
                drawRect(top)
                drawRect(if (layoutDirection == LayoutDirection.Ltr) start else end, Offset(0f, half.height), half)
                drawRect(if (layoutDirection == LayoutDirection.Ltr) end else start, Offset(half.width, half.height), half)
            }
            Box(Modifier.size(mark).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Check, null, Modifier.size(mark * 0.57f), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
    }
}

@Composable
fun PagerIndicator(pagerState: PagerState) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
        repeat(pagerState.pageCount) { page ->
            val color = if (pagerState.currentPage == page) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            Box(Modifier.size(6.dp).background(color, CircleShape))
        }
    }
}
