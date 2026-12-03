package pl.cubetimer.scramble

import android.graphics.Bitmap
import android.graphics.Canvas
import com.caverock.androidsvg.SVG
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import org.worldcubeassociation.tnoodle.scrambles.Puzzle
import org.worldcubeassociation.tnoodle.scrambles.PuzzleRegistry
import pl.cubetimer.core.EventDef
import java.security.SecureRandom
import java.util.concurrent.Executors

/**
 * Generuje scramble oficjalnym kodem WCA (TNoodle). Wszystko dzieje się na jednym
 * wątku w tle – pierwsze uruchomienie dla 4x4 czy Square-1 potrafi trwać kilka sekund,
 * bo TNoodle przygotowuje tablice; kolejne scramble są już szybkie.
 */
class ScrambleProvider {
    private val dispatcher = Executors.newSingleThreadExecutor { r ->
        Thread(r, "tnoodle").apply { priority = Thread.NORM_PRIORITY - 1 }
    }.asCoroutineDispatcher()

    private val random = SecureRandom()
    private val puzzles = HashMap<String, Puzzle>()
    private val ready = HashMap<String, ArrayDeque<String>>()

    private fun puzzle(key: String): Puzzle =
        puzzles.getOrPut(key) { PuzzleRegistry.valueOf(key).getScrambler() }

    private fun generate(event: EventDef, mbldCubes: Int): String? {
        val key = event.tnoodleKey ?: return null
        val p = puzzle(key)
        if (event.isMultiBlind) {
            return (1..mbldCubes.coerceIn(2, 60)).joinToString("\n") { i -> "$i) " + p.generateWcaScramble(random) }
        }
        return p.generateWcaScramble(random)
    }

    private fun queueKey(event: EventDef, mbldCubes: Int) =
        if (event.isMultiBlind) "${event.id}-$mbldCubes" else event.id

    /** Zwraca scramble (z bufora albo generuje) i od razu przygotowuje następny. */
    suspend fun next(event: EventDef, mbldCubes: Int): String? = withContext(dispatcher) {
        if (event.tnoodleKey == null) return@withContext null
        val q = ready.getOrPut(queueKey(event, mbldCubes)) { ArrayDeque() }
        q.removeFirstOrNull() ?: generate(event, mbldCubes)
    }

    /** Przygotowuje jeden scramble na zapas (wywoływane po wyświetleniu bieżącego). */
    suspend fun prefetch(event: EventDef, mbldCubes: Int) = withContext(dispatcher) {
        if (event.tnoodleKey == null) return@withContext
        val q = ready.getOrPut(queueKey(event, mbldCubes)) { ArrayDeque() }
        if (q.isEmpty()) runCatching { generate(event, mbldCubes) }.getOrNull()?.let { q.addLast(it) }
    }

    /** Rysunek ułożonej po scramblu układanki (bitmapa o zadanej szerokości). */
    suspend fun image(event: EventDef, scramble: String, widthPx: Int): Bitmap? = withContext(dispatcher) {
        val key = event.tnoodleKey ?: return@withContext null
        if (event.isMultiBlind) return@withContext null
        try {
            val p = puzzle(key)
            val svgText = p.drawScramble(scramble, p.getDefaultColorScheme()).toString()
            val svg = SVG.getFromString(svgText)
            var w = svg.documentWidth
            var h = svg.documentHeight
            if (w <= 0f || h <= 0f) {
                val vb = svg.documentViewBox ?: return@withContext null
                w = vb.width(); h = vb.height()
            }
            val scale = widthPx / w
            val bmp = Bitmap.createBitmap(widthPx, (h * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.scale(scale, scale)
            svg.renderToCanvas(canvas)
            bmp
        } catch (t: Throwable) {
            null
        }
    }
}
