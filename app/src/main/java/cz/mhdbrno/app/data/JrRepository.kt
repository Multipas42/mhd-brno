package cz.mhdbrno.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.zip.GZIPInputStream

/**
 * Jízdní řád v telefonu: stáhne se z GitHubu (vydání „jizdni-rad“, obnovuje se každou noc),
 * uloží do paměti telefonu a znovu se stahuje, jen když je na GitHubu novější.
 */
class JrRepository(private val context: Context, private val client: OkHttpClient) {
    private val soubor = File(context.filesDir, "jr.json.gz")
    private val prefs = context.getSharedPreferences("jr", Context.MODE_PRIVATE)

    /** Jízdní řád uložený v telefonu (null, když ještě nikdy nebyl stažen). */
    suspend fun nactiUlozeny(): JizdniRad? = withContext(Dispatchers.Default) {
        if (!soubor.exists()) return@withContext null
        try {
            JizdniRad.parse(GZIPInputStream(soubor.inputStream()).bufferedReader().use { it.readText() })
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Zkontroluje, jestli je na GitHubu novější jízdní řád, a když ano, stáhne ho.
     * Vrací nový jízdní řád, nebo null, když se nic nezměnilo.
     */
    suspend fun aktualizuj(): JizdniRad? = withContext(Dispatchers.IO) {
        val api = Request.Builder().url(API)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "MHD-Brno-Android")
            .build()
        val zmena = client.newCall(api).execute().use { r ->
            if (!r.isSuccessful) throw IOException("GitHub HTTP ${r.code}")
            val assets = JSONObject(r.body!!.string()).getJSONArray("assets")
            (0 until assets.length()).map { assets.getJSONObject(it) }
                .firstOrNull { it.getString("name") == "jr.json.gz" }
                ?.getString("updated_at") ?: throw IOException("Na GitHubu chybí soubor jízdního řádu")
        }
        if (soubor.exists() && prefs.getString("zmena", null) == zmena) return@withContext null
        val dl = Request.Builder().url(URL).header("User-Agent", "MHD-Brno-Android").build()
        val tmp = File(context.filesDir, "jr.json.gz.tmp")
        client.newCall(dl).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Stažení jízdního řádu: HTTP ${r.code}")
            tmp.outputStream().use { out -> r.body!!.byteStream().copyTo(out) }
        }
        val jr = JizdniRad.parse(GZIPInputStream(tmp.inputStream()).bufferedReader().use { it.readText() })
        tmp.renameTo(soubor)
        prefs.edit().putString("zmena", zmena).apply()
        jr
    }

    companion object {
        const val API = "https://api.github.com/repos/Multipas42/mhd-brno/releases/tags/jizdni-rad"
        const val URL = "https://github.com/Multipas42/mhd-brno/releases/download/jizdni-rad/jr.json.gz"
    }
}
