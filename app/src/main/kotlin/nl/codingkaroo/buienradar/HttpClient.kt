package nl.codingkaroo.buienradar

import io.hammerhead.karooext.KarooSystemService
import io.hammerhead.karooext.models.HttpResponseState
import io.hammerhead.karooext.models.OnHttpResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.timeout
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import kotlin.time.Duration.Companion.seconds

/**
 * Fetches a URL. Tries direct HTTP first (WiFi), falls back to Karoo SDK (Bluetooth companion).
 * Returns the response body as ByteArray, or null on failure.
 */
suspend fun fetchUrl(url: String, karooSystem: KarooSystemService): ByteArray? {
    // 1. Try direct HTTP (works on WiFi)
    val direct = fetchDirect(url)
    if (direct != null) return direct

    // 2. Fallback: Karoo SDK HTTP proxy (works via Bluetooth companion)
    return fetchViaKaroo(url, karooSystem)
}

private suspend fun fetchDirect(url: String): ByteArray? = withContext(Dispatchers.IO) {
    try {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("User-Agent", "KarooBuienradar/1.0")
        conn.connect()
        if (conn.responseCode == 200) {
            conn.inputStream.readBytes()
        } else null
    } catch (_: Exception) {
        null
    }
}

private suspend fun fetchViaKaroo(url: String, karooSystem: KarooSystemService): ByteArray? {
    return callbackFlow {
        val id = karooSystem.addConsumer(
            OnHttpResponse.MakeHttpRequest("GET", url, waitForConnection = false),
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
}
