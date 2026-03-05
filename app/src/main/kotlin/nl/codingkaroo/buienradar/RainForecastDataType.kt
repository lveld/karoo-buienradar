package nl.codingkaroo.buienradar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.widget.RemoteViews
import io.hammerhead.karooext.KarooSystemService
import io.hammerhead.karooext.extension.DataTypeImpl
import io.hammerhead.karooext.internal.Emitter
import io.hammerhead.karooext.internal.ViewEmitter
import io.hammerhead.karooext.models.HttpResponseState
import io.hammerhead.karooext.models.OnHttpResponse
import io.hammerhead.karooext.models.OnLocationChanged
import io.hammerhead.karooext.models.StreamState
import io.hammerhead.karooext.models.ViewConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.timeout
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.pow
import kotlin.time.Duration.Companion.seconds

class RainForecastDataType(
    private val karooSystem: KarooSystemService,
    extension: String,
) : DataTypeImpl(extension, "rain-forecast") {

    data class RainPoint(val valueRaw: Int, val time: String) {
        val intensityMmPerHour: Float
            get() = if (valueRaw < 10) 0f
                    else (10.0.pow((valueRaw - 109.0) / 32.0)).toFloat().coerceAtLeast(0f)
    }

    override fun startStream(emitter: Emitter<StreamState>) {
        emitter.onNext(StreamState.NotAvailable)
        emitter.setCancellable { }
    }

    override fun startView(context: Context, config: ViewConfig, emitter: ViewEmitter) {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val location = MutableStateFlow<Pair<Double, Double>?>(null)

        scope.launch {
            callbackFlow {
                val id = karooSystem.addConsumer { event: OnLocationChanged ->
                    trySendBlocking(event.lat to event.lng)
                }
                awaitClose { karooSystem.removeConsumer(id) }
            }.collect { loc -> location.value = loc }
        }

        scope.launch {
            emitter.updateView(buildView(context, config, null, "GPS..."))
            location.filterNotNull().first()

            while (isActive) {
                val loc = location.value
                if (loc != null) {
                    val rainData = fetchRainData(loc.first, loc.second)
                    emitter.updateView(buildView(context, config, rainData, null))
                }
                delay(5 * 60 * 1000L)
            }
        }

        emitter.setCancellable { scope.cancel() }
    }

    private fun parseRainData(body: String): List<RainPoint> {
        return body.lines()
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                val parts = line.split("|")
                if (parts.size >= 2) {
                    val value = parts[0].trim().toIntOrNull() ?: return@mapNotNull null
                    RainPoint(value, parts[1].trim())
                } else null
            }
    }

    private suspend fun fetchRainData(lat: Double, lng: Double): List<RainPoint>? {
        val url = "https://gps.buienradar.nl/getrr.php" +
                "?lat=${String.format(Locale.US, "%.4f", lat)}" +
                "&lon=${String.format(Locale.US, "%.4f", lng)}"

        return callbackFlow {
            val id = karooSystem.addConsumer(
                OnHttpResponse.MakeHttpRequest("GET", url, waitForConnection = true),
                onEvent = { event: OnHttpResponse ->
                    if (event.state is HttpResponseState.Complete) {
                        val body = (event.state as HttpResponseState.Complete).body?.let { String(it) }
                        trySend(body?.let { parseRainData(it) })
                        close()
                    }
                },
                onError = { _ -> trySend(null); close() },
            )
            awaitClose { karooSystem.removeConsumer(id) }
        }
            .timeout(30.seconds)
            .catch { emit(null) }
            .first()
    }

    private fun buildView(
        context: Context,
        config: ViewConfig,
        rainData: List<RainPoint>?,
        statusOverride: String?,
    ): RemoteViews {
        val (width, height) = config.viewSize
        val bitmap = drawChart(width.coerceAtLeast(60), height.coerceAtLeast(40), rainData, statusOverride)
        val rv = RemoteViews(context.packageName, R.layout.view_rain)
        rv.setImageViewBitmap(R.id.iv_rain, bitmap)
        return rv
    }

    private fun drawChart(
        width: Int,
        height: Int,
        data: List<RainPoint>?,
        statusOverride: String?,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        canvas.drawColor(Color.BLACK)

        val textSizePx = (height * 0.07f).coerceIn(10f, 13f)
        val topH = textSizePx * 1.6f
        val chartTop = topH + 1f
        val chartBottom = height.toFloat() - 1f
        val chartH = chartBottom - chartTop

        paint.textSize = textSizePx
        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.LEFT

        val statusText = statusOverride ?: when {
            data == null -> "Geen verbinding"
            data.isEmpty() -> "Geen data"
            else -> {
                val firstRainIdx = data.indexOfFirst { it.intensityMmPerHour >= 0.1f }
                when {
                    firstRainIdx == 0 -> "Regen nu!"
                    firstRainIdx > 0 -> "Droog ~${firstRainIdx * 5}min"
                    else -> "Geen regen (2u)"
                }
            }
        }
        canvas.drawText(statusText, 4f, topH * 0.85f, paint)

        if (!data.isNullOrEmpty()) {
            val barCount = data.size
            val barW = width.toFloat() / barCount
            val maxIntensity = 5f

            data.forEachIndexed { i, point ->
                val intensity = point.intensityMmPerHour
                val barFrac = (intensity / maxIntensity).coerceIn(0f, 1f)
                val barH = barFrac * chartH
                val left = i * barW + 0.5f
                val right = left + barW - 1f

                if (barH >= 1f) {
                    paint.color = when {
                        intensity < 1f -> Color.rgb(144, 202, 249)
                        intensity < 3f -> Color.rgb(30, 136, 229)
                        else -> Color.rgb(183, 28, 28)
                    }
                    canvas.drawRect(left, chartBottom - barH, right, chartBottom, paint)
                } else {
                    paint.color = Color.argb(70, 100, 100, 100)
                    canvas.drawRect(left, chartBottom - 1f, right, chartBottom, paint)
                }
            }

            val midX = (barCount / 2) * barW
            paint.color = Color.argb(120, 255, 255, 255)
            paint.strokeWidth = 1f
            canvas.drawLine(midX, chartTop, midX, chartBottom, paint)

            paint.textSize = (textSizePx * 0.85f).coerceAtLeast(8f)
            paint.textAlign = Paint.Align.LEFT
            paint.color = Color.argb(160, 200, 200, 200)
            canvas.drawText("+1u", midX + 2f, chartTop + textSizePx, paint)
        }

        return bmp
    }
}
