package cz.mhdbrno.app.data

import cz.mhdbrno.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException

/** Stav kontroly verze: neznámý (ještě nezjištěno / chyba), aktuální, nebo je novější. */
sealed interface UpdateStatus {
    data object Unknown : UpdateStatus
    data object UpToDate : UpdateStatus
    data class Available(val version: String) : UpdateStatus
}

/** Z názvu vydání „Verze 0.1.N …“ vytáhne číslo sestavení N. */
fun parseReleaseRun(json: String): Int? =
    Regex("""0\.1\.(\d+)""").find(JSONObject(json).optString("name", ""))?.groupValues?.get(1)?.toIntOrNull()

fun compareVersions(latestRun: Int?, myRun: Int): UpdateStatus = when {
    latestRun == null -> UpdateStatus.Unknown
    latestRun > myRun -> UpdateStatus.Available("0.1.$latestRun")
    else -> UpdateStatus.UpToDate
}

/** Zjistí z veřejného GitHub API, jestli je ke stažení novější APK (vydání „nejnovejsi“). */
class UpdateChecker(private val client: OkHttpClient) {
    suspend fun check(): UpdateStatus = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(API)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "MHD-Brno-Android")
            .build()
        client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            compareVersions(parseReleaseRun(r.body!!.string()), BuildConfig.VERSION_CODE)
        }
    }

    companion object {
        const val API = "https://api.github.com/repos/Multipas42/mhd-brno/releases/tags/nejnovejsi"
        const val APK = "https://github.com/Multipas42/mhd-brno/releases/download/nejnovejsi/mhd-brno.apk"
    }
}
