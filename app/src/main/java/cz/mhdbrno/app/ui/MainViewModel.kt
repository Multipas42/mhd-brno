package cz.mhdbrno.app.ui

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cz.mhdbrno.app.data.JizdniRad
import cz.mhdbrno.app.data.JrRepository
import cz.mhdbrno.app.data.StavSpojeni
import cz.mhdbrno.app.data.UpdateChecker
import cz.mhdbrno.app.data.UpdateStatus
import cz.mhdbrno.app.data.Vuz
import cz.mhdbrno.app.data.VozyStream
import cz.mhdbrno.app.domain.Cesta
import cz.mhdbrno.app.domain.Cesty
import cz.mhdbrno.app.domain.Jizda
import cz.mhdbrno.app.domain.VariantaCesty
import cz.mhdbrno.app.domain.Jizdy
import cz.mhdbrno.app.domain.PrijezdVozu
import cz.mhdbrno.app.domain.Prestup
import cz.mhdbrno.app.domain.Prestupy
import cz.mhdbrno.app.domain.StavPrestupu
import cz.mhdbrno.app.domain.Prijezdy
import cz.mhdbrno.app.domain.StavJizdy
import cz.mhdbrno.app.domain.Smer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

enum class Obrazovka { ZASTAVKA, LINKA, DETAIL, JIZDA, PRESTUP, CESTA }

data class Poloha(val lat: Double, val lon: Double, val presnost: Float)

data class UiStav(
    val jr: JizdniRad? = null,
    val jrNacitani: Boolean = true,
    val jrChyba: String? = null,
    val obrazovka: Obrazovka = Obrazovka.ZASTAVKA,
    /** vybraná zastávka (index uzlu) */
    val uzel: Int? = null,
    /** sledované linky (obvykle 1–2) */
    val linky: List<String> = emptyList(),
    /** co je naťukáno na číselníku */
    val vstup: String = "",
    val poloha: Poloha? = null,
    val polohaHledam: Boolean = false,
    val polohaChyba: String? = null,
    /** zastávky v okolí: index uzlu → vzdálenost v metrech */
    val blizke: List<Pair<Int, Int>> = emptyList(),
    val hledani: String = "",
    val smery: List<Smer> = emptyList(),
    val vozy: Map<Int, Vuz> = emptyMap(),
    val spojeni: StavSpojeni = StavSpojeni.ODPOJENO,
    val posledniZprava: Long = 0,
    val update: UpdateStatus = UpdateStatus.Unknown,
    /** naposledy použitá zastávka a linky (rychlá volba) */
    val naposledy: Pair<Int, List<String>>? = null,
    /** „Jedu tímto“: sledovaný vůz a jeho stav */
    val jizda: Jizda? = null,
    val stavJizdy: StavJizdy? = null,
    val stavPrestupu: StavPrestupu? = null,
    /** moje pravidelná cesta (do práce) a nejbližší odjezdy na ní */
    val cesta: Cesta? = null,
    /** cesta z práce (domů) */
    val cestaZ: Cesta? = null,
    val variantyCestyZ: List<VariantaCesty> = emptyList(),
    /** průvodce nastavením upravuje cestu z práce (jinak do práce) */
    val cestaSlotZ: Boolean = false,
    val variantyCesty: List<VariantaCesty> = emptyList(),
    /** velká mapa (swipe doleva): které linky ukazovat a které jsou dočasně skryté */
    val mapaLinky: List<String> = emptyList(),
    val mapaSkryte: Set<String> = emptySet(),
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
    private val jrRepo = JrRepository(app, client)
    private val stream = VozyStream()
    private val prefs = app.getSharedPreferences("volby", Context.MODE_PRIVATE)
    private val _stav = MutableStateFlow(UiStav())
    val stav: StateFlow<UiStav> = _stav
    private val zona = ZoneId.of("Europe/Prague")
    private var prepocet: Job? = null
    /** pro náhledové snímky z emulátoru: zastávka a linky z parametrů spuštění */
    private var cekajiciVolba: Pair<String, List<String>>? = null
    /** pro náhledové snímky: po spočtení příjezdů rovnou „Jedu tímto“ s cílem o N zastávek dál */
    var nahledJizda: Int? = null
    var nahledPrestup: String? = null
    var nahledMapa: Boolean = false

    init {
        viewModelScope.launch {
            val ulozeny = jrRepo.nactiUlozeny()
            if (ulozeny != null) nastavJr(ulozeny)
            try {
                jrRepo.aktualizuj()?.let { nastavJr(it) }
                _stav.update { it.copy(jrNacitani = false, jrChyba = null) }
            } catch (e: Exception) {
                _stav.update {
                    it.copy(
                        jrNacitani = false,
                        jrChyba = if (it.jr == null) "Jízdní řád se nepodařilo stáhnout (${e.message}). Zkontroluj připojení k internetu a zkus to znovu."
                        else null,
                    )
                }
            }
        }
        viewModelScope.launch {
            try { _stav.update { it.copy(update = UpdateChecker(client).check()) } } catch (_: Exception) {}
        }
        viewModelScope.launch { stream.vozy.collect { v -> _stav.update { it.copy(vozy = v) }; prepocitej() } }
        viewModelScope.launch { stream.stav.collect { s -> _stav.update { it.copy(spojeni = s) } } }
        viewModelScope.launch { stream.posledniZprava.collect { t -> _stav.update { it.copy(posledniZprava = t) } } }
    }

    fun zkusJrZnovu() {
        _stav.update { it.copy(jrNacitani = true, jrChyba = null) }
        viewModelScope.launch {
            try {
                jrRepo.aktualizuj()?.let { nastavJr(it) }
                _stav.update { it.copy(jrNacitani = false) }
            } catch (e: Exception) {
                _stav.update { it.copy(jrNacitani = false, jrChyba = "Jízdní řád se nepodařilo stáhnout (${e.message}).") }
            }
        }
    }

    private fun nastavJr(jr: JizdniRad) {
        val nap = prefs.getInt("uzel", -1).let { c -> jr.uzelPodleCisla[c] }?.let { u ->
            u to (prefs.getString("linky", "") ?: "").split(",").filter { it.isNotBlank() }
        }
        val cesta = nactiCestu(jr, "cesta")
        val cestaZ = nactiCestu(jr, "cesta_z")
        val ulozeneMapa = prefs.getString("mapa_linky", null)?.split(",")?.filter { it.isNotBlank() }
        val mapa = ulozeneMapa ?: linkyCest(cesta, cestaZ).ifEmpty { nap?.second ?: emptyList() }
        _stav.update { it.copy(jr = jr, naposledy = nap, cesta = cesta, cestaZ = cestaZ, mapaLinky = mapa) }
        _stav.value.poloha?.let { spocitejBlizke(it) }
        cekajiciVolba?.let { (nazev, linky) ->
            cekajiciVolba = null
            jr.hledej(nazev, 1).firstOrNull()?.let { u -> otevri(u, linky) }
        }
        prepocitej()
    }

    // ---------- životní cyklus: živá data jen když je aplikace vidět ----------
    fun naPopredi() {
        stream.start()
        prepocet?.cancel()
        prepocet = viewModelScope.launch {
            // přepočet i bez nových zpráv (ubíhající minuty)
            while (isActive) { delay(15_000); prepocitej() }
        }
    }

    fun naPozadi() {
        stream.stop()
        prepocet?.cancel()
    }

    // ---------- poloha ----------
    @SuppressLint("MissingPermission")
    fun najdiPolohu() {
        val ctx = getApplication<Application>()
        val ok = ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ACCESS_FINE_LOCATION) == 0 ||
            ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ACCESS_COARSE_LOCATION) == 0
        if (!ok) {
            _stav.update { it.copy(polohaChyba = "Aplikace nemá povolení k poloze. Zastávku můžeš najít podle jména.") }
            return
        }
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        if (!LocationManagerCompat.isLocationEnabled(lm)) {
            _stav.update { it.copy(polohaChyba = "Poloha v telefonu je vypnutá. Zapni ji, nebo hledej zastávku podle jména.") }
            return
        }
        _stav.update { it.copy(polohaHledam = true, polohaChyba = null) }
        // rychle: poslední známá poloha (pokud není starší než 2 min)
        listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).mapNotNull {
            try { lm.getLastKnownLocation(it) } catch (_: Exception) { null }
        }.filter { System.currentTimeMillis() - it.time < 120_000 }.maxByOrNull { it.time }?.let { nastavPolohu(it) }
        val provider = when {
            Build.VERSION.SDK_INT >= 31 && lm.allProviders.contains(LocationManager.FUSED_PROVIDER) -> LocationManager.FUSED_PROVIDER
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            else -> LocationManager.NETWORK_PROVIDER
        }
        try {
            LocationManagerCompat.getCurrentLocation(lm, provider, null as android.os.CancellationSignal?, ContextCompat.getMainExecutor(ctx)) { loc: Location? ->
                if (loc != null) nastavPolohu(loc)
                else if (_stav.value.poloha == null) _stav.update { it.copy(polohaChyba = "Polohu se nepodařilo zjistit. Hledej zastávku podle jména.") }
                _stav.update { it.copy(polohaHledam = false) }
            }
        } catch (e: Exception) {
            _stav.update { it.copy(polohaHledam = false, polohaChyba = "Polohu se nepodařilo zjistit (${e.message}).") }
        }
    }

    private fun nastavPolohu(l: Location) {
        val p = Poloha(l.latitude, l.longitude, l.accuracy)
        _stav.update { it.copy(poloha = p, polohaChyba = null) }
        spocitejBlizke(p)
    }

    /** Ruční poloha (náhledové snímky z emulátoru). */
    fun nastavPolohu(lat: Double, lon: Double) {
        val p = Poloha(lat, lon, 10f)
        _stav.update { it.copy(poloha = p, polohaChyba = null) }
        spocitejBlizke(p)
    }

    private fun spocitejBlizke(p: Poloha) {
        val jr = _stav.value.jr ?: return
        val vysledek = FloatArray(1)
        val blizke = jr.uzly.indices.mapNotNull { i ->
            val u = jr.uzly[i]
            if (kotlin.math.abs(u.lat - p.lat) > 0.02 || kotlin.math.abs(u.lon - p.lon) > 0.03) return@mapNotNull null
            Location.distanceBetween(p.lat, p.lon, u.lat, u.lon, vysledek)
            if (vysledek[0] <= 1000) i to vysledek[0].toInt() else null
        }.filter { jr.linkyVUzlu(it.first).isNotEmpty() }.sortedBy { it.second }.take(8)
        _stav.update { it.copy(blizke = blizke) }
    }

    // ---------- výběr ----------
    fun hledej(text: String) = _stav.update { it.copy(hledani = text) }

    fun vyberZastavku(uzel: Int) {
        _stav.update { it.copy(uzel = uzel, obrazovka = Obrazovka.LINKA, vstup = "", linky = emptyList(), smery = emptyList()) }
    }

    fun naCiselniku(znak: String) = _stav.update { it.copy(vstup = (it.vstup + znak).take(4)) }
    fun smazZnak() = _stav.update { it.copy(vstup = it.vstup.dropLast(1)) }

    /** Přidá linku ke sledování a otevře přehled. */
    fun pridejLinku(linka: String) {
        _stav.update {
            val l = (it.linky.filter { x -> x != linka } + linka).takeLast(3)
            it.copy(linky = l, obrazovka = Obrazovka.DETAIL, vstup = "")
        }
        uloz()
        prepocitej()
    }

    fun odeberLinku(linka: String) {
        _stav.update {
            val l = it.linky - linka
            it.copy(linky = l, obrazovka = if (l.isEmpty()) Obrazovka.LINKA else it.obrazovka)
        }
        uloz()
        prepocitej()
    }

    fun dalsiLinka() = _stav.update { it.copy(obrazovka = Obrazovka.LINKA, vstup = "") }

    fun otevri(uzel: Int, linky: List<String>) {
        _stav.update { it.copy(uzel = uzel, linky = linky, obrazovka = if (linky.isEmpty()) Obrazovka.LINKA else Obrazovka.DETAIL, vstup = "") }
        uloz()
        prepocitej()
    }

    /** Zastávka a linky z parametrů spuštění (emulátor). */
    fun otevriPodleJmena(nazev: String, linky: List<String>) {
        val jr = _stav.value.jr
        if (jr == null) { cekajiciVolba = nazev to linky; return }
        jr.hledej(nazev, 1).firstOrNull()?.let { otevri(it, linky) }
    }

    fun zpet(): Boolean {
        val s = _stav.value
        when (s.obrazovka) {
            Obrazovka.ZASTAVKA -> return false
            Obrazovka.LINKA -> _stav.update {
                it.copy(obrazovka = if (it.linky.isNotEmpty()) Obrazovka.DETAIL else Obrazovka.ZASTAVKA)
            }
            Obrazovka.DETAIL -> _stav.update { it.copy(obrazovka = Obrazovka.ZASTAVKA) }
            Obrazovka.PRESTUP -> _stav.update { it.copy(obrazovka = Obrazovka.JIZDA) }
            Obrazovka.CESTA -> _stav.update { it.copy(obrazovka = Obrazovka.ZASTAVKA) }
            Obrazovka.JIZDA -> _stav.update {
                it.copy(obrazovka = if (it.uzel != null && it.linky.isNotEmpty()) Obrazovka.DETAIL else Obrazovka.ZASTAVKA)
            }
        }
        return true
    }

    private fun uloz() {
        val s = _stav.value
        val jr = s.jr ?: return
        val u = s.uzel ?: return
        prefs.edit().putInt("uzel", jr.uzly[u].cislo).putString("linky", s.linky.joinToString(",")).apply()
        _stav.update { it.copy(naposledy = u to s.linky) }
    }

    private fun prepocitej() {
        prepocitejJizdu()
        prepocitejCestu()
        val s = _stav.value
        val jr = s.jr ?: return
        val u = s.uzel ?: return
        if (s.linky.isEmpty()) { _stav.update { it.copy(smery = emptyList()) }; return }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.Default) {
            val ted = ZonedDateTime.now(zona)
            val smery = s.linky.flatMap { Prijezdy.spocti(jr, u, it, s.vozy.values, ted) }
            _stav.update { if (it.uzel == u && it.linky == s.linky) it.copy(smery = smery) else it }
            nahledJizda?.let { za ->
                val p = smery.flatMap { it.vozy }.firstOrNull { it.start != null } ?: return@let
                nahledJizda = null
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    jeduTimto(p)
                    _stav.value.jizda?.let { j -> nastavCil(j.poradi + za) }
                    nahledPrestup?.let { x ->
                        val jr2 = _stav.value.jr
                        val cu = cilJizdy()
                        val l = if (x == "auto" && jr2 != null && cu != null) {
                            jr2.linkyVUzlu(cu).firstOrNull { it != _stav.value.jizda?.linka } ?: x
                        } else x
                        if (jr2 != null && cu != null) {
                            Prijezdy.spocti(jr2, cu, l, emptyList(), ZonedDateTime.now(zona)).firstOrNull()?.let { sm ->
                                nastavPrestup(Prestup(l, cu, sm.nastupiste, 0))
                            }
                        }
                    }
                }
            }
        }
    }

    // ---------- Jedu tímto ----------
    fun jeduTimto(p: PrijezdVozu) {
        val jr = _stav.value.jr ?: return
        val z = jr.trasy[p.trasa].zast
        val k = (0 until z.size).firstOrNull { jr.zast[z[it]].uzel == _stav.value.uzel } ?: return
        val poradi = (k - p.zastavek).coerceAtLeast(0)
        // cíl, který byl u této linky a směru zvolený minule
        val cilUzel = prefs.getInt(klicCile(p.vuz.linka, jr.trasy[p.trasa].cil), -1)
        val cil = jr.uzelPodleCisla[cilUzel]?.let { cu -> (poradi + 1 until z.size).firstOrNull { jr.zast[z[it]].uzel == cu } }
        val j = Jizda(p.vuz.id, p.vuz.linka, p.trasa, p.start, p.profil, poradi, cil)
        _stav.update { it.copy(jizda = j.copy(prestup = nactiPrestup(jr, j)), obrazovka = Obrazovka.JIZDA) }
        prepocitejJizdu()
    }

    fun otevriJizdu() = _stav.update { if (it.jizda != null) it.copy(obrazovka = Obrazovka.JIZDA) else it }

    fun nastavCil(poradi: Int) {
        val jr = _stav.value.jr ?: return
        val j = _stav.value.jizda ?: return
        val t = jr.trasy[j.trasa]
        val novy = if (j.cil == poradi) null else poradi
        val nova = j.copy(cil = novy)
        _stav.update { it.copy(jizda = nova.copy(prestup = nactiPrestup(jr, nova)), stavPrestupu = null) }
        val e = prefs.edit()
        if (novy == null) e.remove(klicCile(j.linka, t.cil)) else e.putInt(klicCile(j.linka, t.cil), jr.uzly[jr.zast[t.zast[novy]].uzel].cislo)
        e.apply()
        prepocitejJizdu()
    }

    /** Cílová zastávka jízdy (index uzlu). */
    fun cilJizdy(): Int? {
        val jr = _stav.value.jr ?: return null
        val j = _stav.value.jizda ?: return null
        val c = j.cil ?: return null
        return jr.zast[jr.trasy[j.trasa].zast[c]].uzel
    }

    fun vyberPrestup() = _stav.update { if (it.jizda?.cil != null) it.copy(obrazovka = Obrazovka.PRESTUP) else it }

    fun nastavPrestup(p: Prestup?) {
        val jr = _stav.value.jr ?: return
        val j = _stav.value.jizda ?: return
        _stav.update { it.copy(jizda = j.copy(prestup = p), stavPrestupu = null, obrazovka = Obrazovka.JIZDA) }
        val klic = klicPrestupu(jr, j) ?: return
        if (p == null) prefs.edit().remove(klic).apply()
        else prefs.edit().putString(
            klic, "${p.linka}|${jr.uzly[p.uzel].cislo}|${jr.zast[p.nastupiste].oznaceni}|${p.chuze}",
        ).apply()
        prepocitejJizdu()
    }

    private fun klicPrestupu(jr: JizdniRad, j: Jizda): String? {
        val c = j.cil ?: return null
        val t = jr.trasy[j.trasa]
        return "prestup:${j.linka}:${t.cil}:${jr.uzly[jr.zast[t.zast[c]].uzel].cislo}"
    }

    private fun nactiPrestup(jr: JizdniRad, j: Jizda): Prestup? {
        val k = klicPrestupu(jr, j) ?: return null
        val c = (prefs.getString(k, null) ?: return null).split("|")
        if (c.size < 4) return null
        val u = jr.uzelPodleCisla[c[1].toIntOrNull()] ?: return null
        val n = jr.zast.indices.firstOrNull { jr.zast[it].uzel == u && jr.zast[it].oznaceni == c[2] } ?: return null
        return Prestup(c[0], u, n, c[3].toIntOrNull() ?: 0)
    }

    fun vystoupil() {
        _stav.update { it.copy(jizda = null, stavJizdy = null, obrazovka = Obrazovka.ZASTAVKA) }
        najdiPolohu()
    }

    private fun klicCile(linka: String, smer: String) = "cil:$linka:$smer"

    private fun prepocitejJizdu() {
        val s = _stav.value
        val jr = s.jr ?: return
        val j = s.jizda ?: return
        val vuz = s.vozy[j.vuzId]
        val ted = ZonedDateTime.now(zona)
        val stav = Jizdy.stav(jr, j, vuz, ted)
        val prestup = j.prestup?.let { p ->
            stav.cilCas?.let { Prestupy.spocti(jr, p, it, stav.cilPlan, s.vozy.values, ted) }
        }
        _stav.update {
            if (it.jizda?.vuzId != j.vuzId) it
            else it.copy(jizda = it.jizda.copy(poradi = stav.poradi), stavJizdy = stav, stavPrestupu = prestup)
        }
    }

    // ---------- velká mapa ----------
    fun pridejNaMapu(linka: String) {
        val jr = _stav.value.jr ?: return
        if (linka !in jr.linkyPodleNazvu) return
        _stav.update { it.copy(mapaLinky = (it.mapaLinky - linka) + linka, mapaSkryte = it.mapaSkryte - linka) }
        prefs.edit().putString("mapa_linky", _stav.value.mapaLinky.joinToString(",")).apply()
    }

    fun odeberZMapy(linka: String) {
        _stav.update { it.copy(mapaLinky = it.mapaLinky - linka) }
        prefs.edit().putString("mapa_linky", _stav.value.mapaLinky.joinToString(",")).apply()
    }

    fun prepniNaMape(linka: String) = _stav.update {
        it.copy(mapaSkryte = if (linka in it.mapaSkryte) it.mapaSkryte - linka else it.mapaSkryte + linka)
    }

    // ---------- moje cesta (do práce) ----------
    fun upravCestu(z: Boolean = false) = _stav.update { it.copy(obrazovka = Obrazovka.CESTA, cestaSlotZ = z) }

    private fun linkyCest(vararg c: Cesta?) = c.filterNotNull().flatMap { listOf(it.linka, it.prestup.linka) }.distinct()

    fun ulozCestu(c: Cesta?) {
        val jr = _stav.value.jr ?: return
        val z = _stav.value.cestaSlotZ
        val klic = if (z) "cesta_z" else "cesta"
        if (c == null) prefs.edit().remove(klic).apply()
        else prefs.edit().putString(
            klic,
            listOf(
                jr.uzly[c.od].cislo, jr.zast[c.nastupiste].oznaceni, c.linka,
                jr.uzly[c.prestup.uzel].cislo, jr.zast[c.prestup.nastupiste].oznaceni, c.prestup.linka, c.prestup.chuze,
                c.prestup.cil?.let { jr.uzly[it].cislo } ?: -1,
            ).joinToString("|"),
        ).apply()
        _stav.update {
            val n = if (z) it.copy(cestaZ = c, variantyCestyZ = emptyList()) else it.copy(cesta = c, variantyCesty = emptyList())
            n.copy(
                obrazovka = Obrazovka.ZASTAVKA,
                mapaLinky = if (prefs.getString("mapa_linky", null) == null) linkyCest(n.cesta, n.cestaZ) else it.mapaLinky,
            )
        }
        prepocitejCestu()
    }

    /** Náhledové snímky: cesta zadaná jmény „nástup;linka;přestup;linka2;výstup“. */
    var nahledCesta: String? = null

    private fun cestaPodleJmen(jr: JizdniRad, text: String): Cesta? {
        val c = text.split(";")
        if (c.size < 5) return null
        val ted = ZonedDateTime.now(zona)
        val od = jr.hledej(c[0], 1).firstOrNull() ?: return null
        val pu = jr.hledej(c[2], 1).firstOrNull() ?: return null
        val cil = jr.hledej(c[4], 1).firstOrNull() ?: return null
        fun jede(sm: cz.mhdbrno.app.domain.Smer, a: Int, b: Int): Boolean {
            val z = jr.trasy[sm.trasa].zast.map { jr.zast[it].uzel }
            val i = z.indexOf(a)
            return i >= 0 && z.subList(i + 1, z.size).contains(b)
        }
        val s1 = Prijezdy.spocti(jr, od, c[1], emptyList(), ted).firstOrNull { jede(it, od, pu) } ?: return null
        val s2 = Prijezdy.spocti(jr, pu, c[3], emptyList(), ted).firstOrNull { jede(it, pu, cil) } ?: return null
        return Cesta(od, c[1], s1.nastupiste, Prestup(c[3], pu, s2.nastupiste, 0, cil))
    }

    private fun nactiCestu(jr: JizdniRad, klic: String): Cesta? {
        if (klic == "cesta") nahledCesta?.let { t -> nahledCesta = null; return cestaPodleJmen(jr, t) }
        val c = (prefs.getString(klic, null) ?: return null).split("|")
        if (c.size < 8) return null
        fun nast(u: Int, ozn: String) = jr.zast.indices.firstOrNull { jr.zast[it].uzel == u && jr.zast[it].oznaceni == ozn }
        val od = jr.uzelPodleCisla[c[0].toIntOrNull()] ?: return null
        val n1 = nast(od, c[1]) ?: return null
        val pu = jr.uzelPodleCisla[c[3].toIntOrNull()] ?: return null
        val n2 = nast(pu, c[4]) ?: return null
        val cil = jr.uzelPodleCisla[c[7].toIntOrNull()]
        return Cesta(od, c[2], n1, Prestup(c[5], pu, n2, c[6].toIntOrNull() ?: 0, cil))
    }

    private fun prepocitejCestu() {
        val s = _stav.value
        val jr = s.jr ?: return
        val c = s.cesta
        val cz = s.cestaZ
        if (c == null && cz == null) return
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.Default) {
            val ted = ZonedDateTime.now(zona)
            val v = c?.let { Cesty.spocti(jr, it, s.vozy.values, ted) }.orEmpty()
            val vz = cz?.let { Cesty.spocti(jr, it, s.vozy.values, ted) }.orEmpty()
            _stav.update {
                var n = it
                if (it.cesta == c) n = n.copy(variantyCesty = v)
                if (it.cestaZ == cz) n = n.copy(variantyCestyZ = vz)
                n
            }
        }
    }

    /** „Jedu tímto“ z karty Do práce: cíl = přestupní zastávka, přestup podle uložené cesty. */
    fun jeduDoPrace(v: VariantaCesty, z: Boolean = false) {
        val jr = _stav.value.jr ?: return
        val c = (if (z) _stav.value.cestaZ else _stav.value.cesta) ?: return
        val p = v.vuz ?: return
        val z = jr.trasy[p.trasa].zast
        val k = z.indices.firstOrNull { jr.zast[z[it]].uzel == c.od } ?: return
        val poradi = (k - p.zastavek).coerceAtLeast(0)
        val cil = (k + 1 until z.size).firstOrNull { jr.zast[z[it]].uzel == c.prestup.uzel }
        _stav.update {
            it.copy(
                uzel = c.od,
                jizda = Jizda(p.vuz.id, p.vuz.linka, p.trasa, p.start, p.profil, poradi, cil, c.prestup),
                obrazovka = Obrazovka.JIZDA,
            )
        }
        prepocitejJizdu()
    }

    override fun onCleared() {
        stream.stop()
    }
}
