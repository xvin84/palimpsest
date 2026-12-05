package dev.xvin.palimpsest.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.xvin.palimpsest.data.settings.UiStyle
import dev.xvin.palimpsest.ui.theme.Ink
import dev.xvin.palimpsest.ui.theme.LocalAccent
import dev.xvin.palimpsest.ui.theme.LocalCoverTint
import dev.xvin.palimpsest.ui.theme.LocalUiStyle

internal class TvFocus(val rail: FocusRequester, val entry: FocusRequester) {
    // Lists and buttons keep Left predictable even when the visible rows scroll.
    fun item(first: Boolean = false): Modifier = Modifier.focusProperties { left = rail }
        .then(if (first) Modifier.focusRequester(entry) else Modifier)
}

@Composable
internal fun TvAction(
    label: String,
    modifier: Modifier = Modifier,
    secondary: String? = null,
    selected: Boolean = false,
    primary: Boolean = false,
    transport: Boolean = false,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val style = LocalUiStyle.current
    val glass = style == UiStyle.GLASS || style == UiStyle.LANE
    val accent = LocalAccent.current
    val shape = RoundedCornerShape(when (style) {
        UiStyle.GLASS, UiStyle.LANE -> 24.dp
        UiStyle.CONSOLE -> 8.dp
        UiStyle.PALIMPSEST -> 12.dp
    })
    val fill = when {
        focused -> colors.onSurface
        primary -> colors.primary
        glass -> colors.onSurface.copy(alpha = if (selected) 0.23f else 0.12f)
        selected -> colors.primaryContainer
        else -> colors.surfaceContainerLow
    }
    val textColor = when {
        focused -> colors.surface
        primary -> colors.onPrimary
        selected -> colors.onPrimaryContainer
        else -> colors.onSurface
    }
    Column(
        modifier.onFocusChanged { focused = it.isFocused }
            .clip(shape).background(fill)
            .then(if (focused) Modifier.border(3.dp, accent, shape) else Modifier.border(
                1.dp, if (glass) colors.onSurface.copy(alpha = 0.16f) else Ink.Line, shape,
            ))
            .then(if (selected) Modifier.semantics { this.selected = true } else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = if (transport) 8.dp else 16.dp, vertical = if (secondary == null) 10.dp else 8.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = if (transport) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        Text(label, color = textColor, style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (!secondary.isNullOrBlank()) {
            Text(secondary, color = if (focused) textColor else Ink.Muted, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun TvHeading(text: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(text, style = MaterialTheme.typography.headlineLarge, color = Ink.Text)
        if (LocalUiStyle.current == UiStyle.PALIMPSEST || LocalUiStyle.current == UiStyle.CONSOLE) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Line))
        }
    }
}

@Composable
internal fun TvMessage(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.fillMaxWidth(), color = Ink.Muted, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 25.sp))
}

@Composable
internal fun Modifier.tvBackdrop(playing: Boolean): Modifier {
    val paper = Ink.Paper
    val tint = LocalCoverTint.current
    return when (LocalUiStyle.current) {
        UiStyle.GLASS -> background(Brush.verticalGradient(
            0f to lerp(paper, tint, if (Ink.isLight) 0.40f else if (playing) 0.65f else 0.55f),
            0.42f to lerp(paper, tint, if (Ink.isLight) 0.15f else 0.28f),
            0.90f to paper,
        ))
        UiStyle.LANE -> if (!playing) background(paper) else background(Brush.verticalGradient(
            0f to lerp(paper, tint, if (Ink.isLight) 0.30f else 0.42f), 0.92f to paper,
        ))
        else -> background(paper)
    }
}
