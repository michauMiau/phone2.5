package hrln.interactive.phone2.launcher

import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

/**
 * Decodes the user's wallpaper off the main thread; null when none is set or it can't be read.
 * The bitmap is only returned while it belongs to [uri], so switching categories never shows the
 * previous one for a frame — the Vita wave is the honest fallback until the new picture lands.
 * Photos are sampled down to roughly screen size (×1.2 for the parallax scale) so a 12 MP shot
 * doesn't cost ~50 MB per category.
 */
@Composable
fun rememberCustomWallpaper(uri: String): ImageBitmap? {
    val context = LocalContext.current
    val window = LocalWindowInfo.current
    val targetPx = (max(window.containerSize.width, window.containerSize.height) * 1.2f).toInt()
    var loaded by remember { mutableStateOf<Pair<String, ImageBitmap>?>(null) }
    LaunchedEffect(uri, targetPx) {
        loaded = if (uri.isEmpty()) null else withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(Uri.parse(uri))?.use { input ->
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(input.readBytes())) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        // Sample by powers of two until the longest side is near the target
                        // (targetPx is 0 before the first layout; then decode full size).
                        var sample = 1
                        val longest = max(info.size.width, info.size.height)
                        while (targetPx > 0 && longest / sample > targetPx) sample *= 2
                        if (sample > 1) decoder.setTargetSampleSize(sample)
                    }?.asImageBitmap()
                }
            }.getOrNull()
        }?.let { uri to it }
    }
    return loaded?.takeIf { it.first == uri }?.second
}