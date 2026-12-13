package cz.mhdbrno.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.time.LocalDate

/** Linka (např. „4“, „44“, „S3“); typ podle GTFS: 0 tramvaj, 3 bus, 800 trolejbus, 2 vlak. */
class Linka(val nazev: String, val typ: Int, val barva: String)

/** Zastávka jako celek (všechna nástupiště stejného jména), číslo = uzel IDS JMK (U<číslo>Z…). */
class Uzel(val cislo: Int, val nazev: String, val lat: Double, val lon: Double) {
    val hledani: String = bezDiakritiky(nazev)
}

/** Jedno nástupiště (stanoviště) zastávky. */
class Zast(val uzel: Int, val lat: Double, val lon: Double, val oznaceni: String)

/** Pořadí zastávek jednoho směru linky. */
class Trasa(val linka: Int, val cil: String, val zast: IntArray)

/** Jízdní doby trasy: minuty od odjezdu z první zastávky. */
class Profil(val trasa: Int, val off: IntArray)

/** Jeden spoj: profil, služba (kalendář) a odjezd z první zastávky v minutách od půlnoci (může být i > 1440). */
class Spoj(val profil: Int, val sluzba: Int, val start: Int)

/** Kalendář: ve které dny spoj jede. */
class Sluzba(val dny: String, val od: Int, val doDne: Int, val navic: Set<Int>, val vyjma: Set<Int>) {
    fun jede(d: LocalDate): Boolean {
        val k = d.year * 10000 + d.monthValue * 100 + d.dayOfMonth
        if (k in vyjma) return false
        if (k in navic) return true
        if (k < od || k > doDne) return false
        return dny.getOrNull(d.dayOfWeek.value - 1) == '1'
    }
}

/** Zmenšený jízdní řád IDS JMK (připravuje ho GitHub, viz tools/data/jizdni_rad.py). */
class JizdniRad(
    val vytvoreno: String,
    val linky: List<Linka>,
    val uzly: List<Uzel>,
    val zast: List<Zast>,
    val trasy: List<Trasa>,
    val profily: List<Profil>,
    val spoje: List<Spoj>,
    val sluzby: List<Sluzba>,
) {
    /** číslo uzlu (z živých dat) → index v [uzly] */
    val uzelPodleCisla: Map<Int, Int> = uzly.withIndex().associate { it.value.cislo to it.index }

    /** název linky → indexy v [linky] (název se může opakovat) */
    val linkyPodleNazvu: Map<String, List<Int>> = linky.indices.groupBy { linky[it].nazev }

    /** index trasy → indexy profilů */
    val profilyTrasy: List<List<Int>> = List(trasy.size) { ArrayList<Int>() }.also { l ->
        profily.forEachIndexed { i, p -> (l[p.trasa] as ArrayList<Int>).add(i) }
    }

    /** index profilu → spoje */
    val spojeProfilu: List<List<Spoj>> = List(profily.size) { ArrayList<Spoj>() }.also { l ->
        spoje.forEach { s -> (l[s.profil] as ArrayList<Spoj>).add(s) }
    }

    /** index uzlu → trasy, které jím projíždějí */
    val trasyUzlu: Map<Int, List<Int>> by lazy {
        val m = HashMap<Int, MutableSet<Int>>()
        trasy.forEachIndexed { ti, t -> t.zast.forEach { z -> m.getOrPut(zast[z].uzel) { LinkedHashSet() }.add(ti) } }
        m.mapValues { it.value.toList() }
    }

    /** Linky, které zastavují v uzlu (ne jako konečná na výstup), seřazené. */
    fun linkyVUzlu(uzel: Int): List<String> =
        (trasyUzlu[uzel] ?: emptyList()).filter { ti ->
            val t = trasy[ti]
            (0 until t.zast.size - 1).any { zast[t.zast[it]].uzel == uzel }
        }.map { linky[trasy[it].linka].nazev }.distinct().sortedWith(poradiLinek)

    /** Uzly podle jména (bez diakritiky, části slov). */
    fun hledej(text: String, max: Int = 20): List<Int> {
        val slova = bezDiakritiky(text).split(' ', ',').filter { it.isNotBlank() }
        if (slova.isEmpty()) return emptyList()
        return uzly.indices.filter { i -> slova.all { uzly[i].hledani.contains(it) } }
            .sortedWith(
                compareBy(
                    { uzly[it].hledani != bezDiakritiky(text).trim() },
                    { !uzly[it].hledani.startsWith(slova[0]) },
                    { uzly[it].nazev.length },
                ),
            )
            .take(max)
    }

    companion object {
        fun parse(json: String): JizdniRad {
            val o = JSONObject(json)
            val linky = o.getJSONArray("linky").mapArr { Linka(it.getString(0), it.getInt(1), it.getString(2)) }
            val uzly = o.getJSONArray("uzly").mapArr { Uzel(it.getInt(0), it.getString(1), it.getDouble(2), it.getDouble(3)) }
            val zast = o.getJSONArray("zast").mapArr { Zast(it.getInt(0), it.getDouble(1), it.getDouble(2), it.getString(3)) }
            val trasy = o.getJSONArray("trasy").mapArr { Trasa(it.getInt(0), it.getString(1), it.getJSONArray(2).toIntArray()) }
            val profily = o.getJSONArray("profily").mapArr { Profil(it.getInt(0), it.getJSONArray(1).toIntArray()) }
            val spoje = o.getJSONArray("spoje").mapArr { Spoj(it.getInt(0), it.getInt(1), it.getInt(2)) }
            val sluzby = o.getJSONArray("sluzby").mapArr {
                Sluzba(
                    it.getString(0), it.getInt(1), it.getInt(2),
                    it.getJSONArray(3).toIntArray().toHashSet(), it.getJSONArray(4).toIntArray().toHashSet(),
                )
            }
            return JizdniRad(o.optString("vytvoreno"), linky, uzly, zast, trasy, profily, spoje, sluzby)
        }

        private inline fun <T> JSONArray.mapArr(f: (JSONArray) -> T): List<T> =
            List(length()) { f(getJSONArray(it)) }

        private fun JSONArray.toIntArray(): IntArray = IntArray(length()) { getInt(it) }
    }
}

fun bezDiakritiky(s: String): String =
    Normalizer.normalize(s.lowercase().replace('\u00A0', ' '), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

/** Řazení linek: nejdřív čísla podle velikosti (1, 2, … 99, 401), pak písmenné (N89, S3, …). */
val poradiLinek: Comparator<String> = compareBy<String>({ it.toIntOrNull() == null }, { it.toIntOrNull() ?: 0 }, { it })
