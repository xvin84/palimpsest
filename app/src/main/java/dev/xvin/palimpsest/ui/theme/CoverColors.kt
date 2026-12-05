package dev.xvin.palimpsest.ui.theme

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import dev.xvin.palimpsest.core.covers.CoverTone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class CoverColors(val accent: Color, val tint: Color, val mood: Color?)

private val DefaultCoverColors = CoverColors(Ink.Vermilion, Color(0xFF2A2A30), null)

/** Phone and TV use the same swatches and overall tone for the same artwork. */
@Composable
internal fun rememberCoverColors(artwork: Any?, dynamic: Boolean): CoverColors {
    val context = LocalContext.current
    var colors by remember { mutableStateOf(DefaultCoverColors) }
    LaunchedEffect(context, artwork, dynamic) {
        if (!dynamic || artwork == null) {
            colors = DefaultCoverColors
            return@LaunchedEffect
        }
        colors = withContext(Dispatchers.IO) {
            try {
                val request = ImageRequest.Builder(context).data(artwork).size(128).allowHardware(false).build()
                val bitmap = SingletonImageLoader.get(context).execute(request).image?.toBitmap()
                    ?: return@withContext DefaultCoverColors
                val palette = Palette.from(bitmap).generate()
                val swatch = palette.vibrantSwatch ?: palette.lightVibrantSwatch ?: palette.dominantSwatch
                val dominant = palette.dominantSwatch ?: swatch
                val small = Bitmap.createScaledBitmap(bitmap, 48, 48, true)
                val pixels = IntArray(48 * 48).also { small.getPixels(it, 0, 48, 0, 0, 48, 48) }
                CoverColors(
                    swatch?.rgb?.let { Color(it) } ?: DefaultCoverColors.accent,
                    dominant?.rgb?.let { Color(it) } ?: DefaultCoverColors.tint,
                    Color(CoverTone.of(pixels)),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                DefaultCoverColors
            }
        }
    }
    return if (dynamic && artwork != null) colors else DefaultCoverColors
}
