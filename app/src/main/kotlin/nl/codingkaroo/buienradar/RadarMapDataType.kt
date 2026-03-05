package nl.codingkaroo.buienradar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import io.hammerhead.karooext.models.StreamState
import io.hammerhead.karooext.models.ViewConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.timeout
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

class RadarMapDataType(
    private val karooSystem: KarooSystemService,
    extension: String,
) : DataTypeImpl(extension, "radar-map") {

    companion object {
        private const val RADAR_URL = "https://image.buienradar.nl/2.0/image/single/RadarMapRainNL" +
                "?height=256&width=256&renderBackground=True&renderBranding=False&renderText=True"
    }

    override fun startStream(emitter: Emitter<StreamState>) {
        emitter.onNext(StreamState.NotAvailable)
        emitter.setCancellable { }
    }

    override fun startView(context: Context, config: ViewConfig, emitter: ViewEmitter) {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

        scope.launch {
            emitter.updateView(buildPlaceholder(context, config, "Laden..."))

            while (isActive) {
                val bitmap = fetchRadarImage()
                if (bitmap != null) {
                    emitter.updateView(buildView(context, config, bitmap))
                } else {
                    emitter.updateView(buildPlaceholder(context, config, "Geen verbinding"))
                }
                delay(5 * 60 * 1000L)
            }
        }

        emitter.setCancellable { scope.cancel() }
    }

    private suspend fun fetchRadarImage(): Bitmap? {
        val bytes = callbackFlow {
            val id = karooSystem.addConsumer(
                OnHttpResponse.MakeHttpRequest("GET", RADAR_URL, waitForConnection = true),
                onEvent = { event: OnHttpResponse ->
                    if (event.state is HttpResponseState.Complete) {
                        trySend((event.state as HttpResponseState.Complete).body)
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

        return bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
    }

    private fun buildView(context: Context, config: ViewConfig, bitmap: Bitmap): RemoteViews {
        val (width, height) = config.viewSize
        val scaled = scaleBitmap(bitmap, width.coerceAtLeast(60), height.coerceAtLeast(40))
        val rv = RemoteViews(context.packageName, R.layout.view_rain)
        rv.setImageViewBitmap(R.id.iv_rain, scaled)
        return rv
    }

    private fun buildPlaceholder(context: Context, config: ViewConfig, message: String): RemoteViews {
        val (width, height) = config.viewSize
        val bmp = Bitmap.createBitmap(width.coerceAtLeast(60), height.coerceAtLeast(40), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawColor(Color.BLACK)
        paint.color = Color.WHITE
        paint.textSize = (height * 0.07f).coerceIn(10f, 13f)
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText(message, width / 2f, height / 2f, paint)
        val rv = RemoteViews(context.packageName, R.layout.view_rain)
        rv.setImageViewBitmap(R.id.iv_rain, bmp)
        return rv
    }

    private fun scaleBitmap(src: Bitmap, targetW: Int, targetH: Int): Bitmap {
        val srcRatio = src.width.toFloat() / src.height
        val dstRatio = targetW.toFloat() / targetH
        val (drawW, drawH) = if (srcRatio > dstRatio) {
            targetW to (targetW / srcRatio).toInt()
        } else {
            (targetH * srcRatio).toInt() to targetH
        }
        val result = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(Color.BLACK)
        val scaled = Bitmap.createScaledBitmap(src, drawW.coerceAtLeast(1), drawH.coerceAtLeast(1), true)
        canvas.drawBitmap(scaled, (targetW - drawW) / 2f, (targetH - drawH) / 2f, null)
        scaled.recycle()
        return result
    }
}
