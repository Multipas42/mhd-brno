package cz.mhdbrno.app.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/** Poloha jednoho vozu ze živého streamu Brna (KORDIS / gis.brno.cz). */
data class Vuz(
    val id: Int,
    val linka: String,
    val lat: Double,
    val lon: Double,
    val smer: Double,
    /** zpoždění v minutách (záporné = jede napřed) */
    val zpozdeni: Int,
    /** číslo uzlu poslední projeté zastávky */
    val posledni: Int,
    /** číslo uzlu cílové zastávky */
    val konecna: Int,
    /** čas aktualizace polohy, ms od 1970 */
    val cas: Long,
    val neaktivni: Boolean,
)

/** Rozluští jednu zprávu streamu; null, když to není poloha vozu. */
fun parseVuz(text: String): Vuz? = try {
    val o = JSONObject(text)
    val a = o.optJSONObject("attributes") ?: o
    Vuz(
        id = a.getInt("ID"),
        linka = a.optString("LineName", ""),
        lat = a.getDouble("Lat"),
        lon = a.getDouble("Lng"),
        smer = a.optDouble("Bearing", 0.0),
        zpozdeni = Math.round(a.optDouble("Delay", 0.0)).toInt(),
        posledni = a.optInt("LastStopID", -1),
        konecna = a.optInt("FinalStopID", -1),
        cas = a.optLong("TimeUpdated", System.currentTimeMillis()),
        neaktivni = a.optString("IsInactive", "false") == "true",
    )
} catch (e: Exception) {
    null
}

enum class StavSpojeni { ODPOJENO, PRIPOJUJI, PRIPOJENO, CHYBA }

/**
 * Živé polohy všech vozů (WebSocket, každý vůz zhruba co 10 s).
 * Zprávy se sbírají průběžně a ven se posílají jednou za [interval] ms, aby se obrazovka nepřekreslovala desetkrát za sekundu.
 */
class VozyStream(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .pingInterval(30, TimeUnit.SECONDS)
        .build(),
    private val interval: Long = 2000,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val posledni = ConcurrentHashMap<Int, Vuz>()
    private val _vozy = MutableStateFlow<Map<Int, Vuz>>(emptyMap())
    val vozy: StateFlow<Map<Int, Vuz>> = _vozy
    private val _stav = MutableStateFlow(StavSpojeni.ODPOJENO)
    val stav: StateFlow<StavSpojeni> = _stav
    /** čas poslední přijaté zprávy (ms) */
    private val _posledniZprava = MutableStateFlow(0L)
    val posledniZprava: StateFlow<Long> = _posledniZprava

    private var ws: WebSocket? = null
    private var job: Job? = null
    @Volatile private var zprava = 0L

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            var pauza = 2000L
            launch {
                while (isActive) {
                    delay(interval)
                    val ted = System.currentTimeMillis()
                    // vozy bez zprávy přes 3 minuty zahodit (dojely, vypnuly vysílání)
                    posledni.values.removeIf { ted - it.cas > 180_000 }
                    _vozy.value = HashMap(posledni)
                    _posledniZprava.value = zprava
                }
            }
            while (isActive) {
                _stav.value = StavSpojeni.PRIPOJUJI
                val konec = kotlinx.coroutines.CompletableDeferred<Unit>()
                ws = client.newWebSocket(
                    Request.Builder().url(URL).header("User-Agent", "MHD-Brno-Android").build(),
                    object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            _stav.value = StavSpojeni.PRIPOJENO
                            pauza = 2000L
                        }

                        override fun onMessage(webSocket: WebSocket, text: String) {
                            val v = parseVuz(text) ?: return
                            zprava = System.currentTimeMillis()
                            if (!v.neaktivni) posledni[v.id] = v else posledni.remove(v.id)
                        }

                        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                            _stav.value = StavSpojeni.CHYBA
                            konec.complete(Unit)
                        }

                        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                            konec.complete(Unit)
                        }
                    },
                )
                konec.await()
                delay(pauza)
                pauza = (pauza * 2).coerceAtMost(30_000)
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        ws?.close(1000, null)
        ws = null
        _stav.value = StavSpojeni.ODPOJENO
    }

    companion object {
        const val URL = "wss://gis.brno.cz/geoevent/ws/services/Kordis_stream/StreamServer/subscribe"
    }
}
