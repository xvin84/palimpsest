package dev.xvin.palimpsest.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(10.dp)
    val fill = when {
        focused -> colors.onSurface
        selected -> colors.primaryContainer
        else -> colors.surfaceVariant
    }
    val textColor = when {
        focused -> colors.surface
        selected -> colors.onPrimaryContainer
        else -> colors.onSurface
    }
    Column(
        modifier.onFocusChanged { focused = it.isFocused }
            .clip(shape).background(fill)
            .border(2.dp, if (focused) colors.primary else Color.Transparent, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = if (secondary == null) 10.dp else 8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(label, color = textColor, fontSize = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (!secondary.isNullOrBlank()) {
            Text(secondary, color = textColor.copy(alpha = 0.78f), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun TvHeading(text: String) {
    Text(text, fontSize = 30.sp, lineHeight = 36.sp, color = MaterialTheme.colorScheme.onSurface)
}

@Composable
internal fun TvMessage(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 18.sp, lineHeight = 25.sp)
}
