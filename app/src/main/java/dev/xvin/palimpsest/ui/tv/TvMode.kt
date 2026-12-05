package dev.xvin.palimpsest.ui.tv

import android.content.res.Configuration
import dev.xvin.palimpsest.R

enum class LayoutMode(val labelRes: Int) {
    AUTO(R.string.layout_auto), MOBILE(R.string.layout_mobile), TV(R.string.layout_tv),
}

internal fun isTelevisionUiMode(uiMode: Int): Boolean =
    uiMode and Configuration.UI_MODE_TYPE_MASK == Configuration.UI_MODE_TYPE_TELEVISION

internal fun useTvLayout(mode: LayoutMode, uiMode: Int, smallestWidthDp: Int): Boolean = when (mode) {
    LayoutMode.AUTO -> isTelevisionUiMode(uiMode) || smallestWidthDp >= 600
    LayoutMode.MOBILE -> false
    LayoutMode.TV -> true
}
