package dev.xvin.palimpsest.ui.tv

import android.content.res.Configuration
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvModeTest {
    @Test fun televisionModeIgnoresNightBits() {
        assertTrue(isTelevisionUiMode(Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES))
    }

    @Test fun phoneAndDesktopModesKeepTheMobileUi() {
        assertFalse(isTelevisionUiMode(Configuration.UI_MODE_TYPE_NORMAL or Configuration.UI_MODE_NIGHT_NO))
        assertFalse(isTelevisionUiMode(Configuration.UI_MODE_TYPE_DESK or Configuration.UI_MODE_NIGHT_YES))
    }

    @Test fun automaticUsesStableSmallestWidthAndManualChoiceWins() {
        val phone = Configuration.UI_MODE_TYPE_NORMAL
        val tv = Configuration.UI_MODE_TYPE_TELEVISION
        assertFalse(useTvLayout(LayoutMode.AUTO, phone, 599))
        assertTrue(useTvLayout(LayoutMode.AUTO, phone, 600))
        assertTrue(useTvLayout(LayoutMode.AUTO, tv, 0))
        assertFalse(useTvLayout(LayoutMode.MOBILE, tv, 900))
        assertTrue(useTvLayout(LayoutMode.TV, phone, 360))
    }
}
