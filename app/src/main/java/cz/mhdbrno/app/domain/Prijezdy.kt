package cz.mhdbrno.app.domain

import cz.mhdbrno.app.data.JizdniRad
import cz.mhdbrno.app.data.Vuz
import java.time.ZonedDateTime
import kotlin.math.ceil

/** Vůz, který jede k mé zastávce. */
data class PrijezdVozu(
    val vuz: Vuz,
    val trasa: Int,
    /** za kolik minut bude u mé zastávky (0 = už tam je / každou chvíli) */
    val zaMin: Int,
    /** očekávaný příjezd v minutách od dnešní půlnoci (jízdní řád + zpoždění); null = jen hrubý odhad */
    val cas: Int?,
    /** plánovaný příjezd podle jízdního řádu (bez zpoždění) */
    val planovano: Int?,
    /** kolik zastávek je ještě daleko */
    val zastavek: Int,
    /** spárovaný spoj: odjezd z první zastávky (min od dnešní půlnoci) a profil jízdních dob */
    val start: Int? = null,
    val profil: Int? = null,
)

/** Spoj podle jízdního řádu, ke kterému zatím není vidět vůz. */
data class Odjezd(val cas: Int, val trasa: Int, val start: Int, val profil: Int)

/** Jeden směr linky z mé zastávky (jedno nástupiště). */
data class Smer(
    val linka: String,
    val nastupiste: Int,
    val cile: List<String>,
    /** hlavní trasa směru (pro čáru na mapě) */
    val trasa: Int,
    /** index mé zastávky v hlavní trase */
    val mojePoradi: Int,
    val vozy: List<PrijezdVozu>,
    val odjezdy: List<Odjezd>,
)

object Prijezdy {
    private class Instance(val base: Int, val profil: Int)

    /**
     * Pro zastávku [uzel] a linku [linka] spočítá po směrech: které vozy k zastávce jedou (za kolik minut,
     * se zpožděním, kolik zastávek daleko) a další odjezdy podle jízdního řádu.
     */
    fun spocti(
        jr: JizdniRad, uzel: Int, linka: String, vozy: Collection<Vuz>, ted: ZonedDateTime, maxOdjezdu: Int = 4,
    ): List<Smer> {
        val li = jr.linkyPodleNazvu[linka]?.toSet() ?: return emptyList()
        val dnes = ted.toLocalDate()
        val jedeDnes = BooleanArray(jr.sluzby.size) { jr.sluzby[it].jede(dnes) }
        val jedeVcera = BooleanArray(jr.sluzby.size) { jr.sluzby[it].jede(dnes.minusDays(1)) }
        val m = ted.hour * 60 + ted.minute + ted.second / 60.0

        // trasy linky, které zastávkou projíždějí (k = pořadí mé zastávky v trase)
        val tk = (jr.trasyUzlu[uzel] ?: emptyList()).filter { jr.trasy[it].linka in li }.mapNotNull { ti ->
            val z = jr.trasy[ti].zast
            (0 until z.size - 1).firstOrNull { jr.zast[z[it]].uzel == uzel }?.let { ti to it }
        }
        if (tk.isEmpty()) return emptyList()

        fun instance(ti: Int): List<Instance> {
            val out = ArrayList<Instance>()
            val videno = HashSet<Long>()
            for (p in jr.profilyTrasy[ti]) {
                val posledni = jr.profily[p].off.last()
                for (s in jr.spojeProfilu[p]) {
                    if (jedeDnes[s.sluzba] && videno.add(s.start.toLong() * 100000 + p)) out += Instance(s.start, p)
                    if (jedeVcera[s.sluzba] && s.start + posledni >= 1440 &&
                        videno.add((s.start - 1440).toLong() * 100000 + p)
                    ) out += Instance(s.start - 1440, p)
                }
            }
            return out
        }

        val instance = tk.associate { (ti, _) -> ti to instance(ti) }
        val pouzite = HashSet<Instance>()
        val vozyLinky = vozy.filter { it.linka == linka && !it.neaktivni }
        val prirazene = HashSet<Int>()

        // Vozy, které podle jízdního řádu právě jedou trasou, jež mou zastávkou neprojíždí (objížďka, výluka,
        // jiná větev linky) – ty nesmí dostat „hrubý odhad“ příjezdu.
        val tkSet = tk.map { it.first }.toSet()
        val jineTrasy = jr.trasy.indices.filter { jr.trasy[it].linka in li && it !in tkSet }
        val jedeJinudy = vozyLinky.filter { v ->
            val ui = jr.uzelPodleCisla[v.posledni] ?: return@filter false
            val fi = jr.uzelPodleCisla[v.konecna]
            jineTrasy.any { ti ->
                val z = jr.trasy[ti].zast
                if (fi != null && jr.zast[z.last()].uzel != fi) return@any false
                val i = (0 until z.size - 1).firstOrNull { jr.zast[z[it]].uzel == ui } ?: return@any false
                instance(ti).any { n ->
                    val off = jr.profily[n.profil].off
                    val vI = n.base + off[i] + v.zpozdeni
                    val vDalsi = n.base + off[i + 1] + v.zpozdeni
                    vI <= m + 3 && vDalsi >= m - 4
                }
            }
        }.map { it.id }.toSet()

        return tk.groupBy { (ti, k) -> jr.trasy[ti].zast[k] }.map { (nastupiste, skupina) ->
            val prijezdy = ArrayList<PrijezdVozu>()
            for (v in vozyLinky) {
                if (v.id in prirazene) continue
                val ui = jr.uzelPodleCisla[v.posledni] ?: continue
                val fi = jr.uzelPodleCisla[v.konecna]
                var nejlepsi: PrijezdVozu? = null
                var nejlepsiSkore = Double.MAX_VALUE
                var nejlepsiInst: Instance? = null
                for ((ti, k) in skupina) {
                    val z = jr.trasy[ti].zast
                    if (fi != null && jr.zast[z.last()].uzel != fi) continue
                    val i = (k downTo 0).firstOrNull { jr.zast[z[it]].uzel == ui } ?: continue
                    // spárovat se spojem: vůz má být mezi zastávkou i a i+1
                    var inst: Instance? = null
                    var skore = Double.MAX_VALUE
                    for (n in instance.getValue(ti)) {
                        if (n in pouzite) continue
                        val off = jr.profily[n.profil].off
                        val vI = n.base + off[i] + v.zpozdeni
                        val vDalsi = if (i < k) n.base + off[i + 1] + v.zpozdeni else vI + 1
                        if (vI > m + 3 || vDalsi < m - 4) continue
                        val s = when {
                            m < vI -> vI - m
                            m > vDalsi -> m - vDalsi
                            else -> 0.0
                        }
                        if (s < skore) { skore = s; inst = n }
                    }
                    val kand = if (inst != null) {
                        val off = jr.profily[inst.profil].off
                        val plan = inst.base + off[k]
                        val cas = plan + v.zpozdeni
                        PrijezdVozu(v, ti, ceil(cas - m).toInt().coerceAtLeast(0), cas, plan, k - i, inst.base, inst.profil)
                    } else {
                        if (v.id in jedeJinudy) continue
                        // bez spárování: hrubý odhad z jízdní doby mezi zastávkami
                        val p = jr.profilyTrasy[ti].firstOrNull() ?: continue
                        val off = jr.profily[p].off
                        skore = 1000.0
                        PrijezdVozu(v, ti, (off[k] - off[i]).coerceAtLeast(0), null, null, k - i)
                    }
                    if (skore < nejlepsiSkore) { nejlepsiSkore = skore; nejlepsi = kand; nejlepsiInst = inst }
                }
                if (nejlepsi != null) {
                    prijezdy += nejlepsi
                    prirazene += v.id
                    nejlepsiInst?.let { pouzite += it }
                }
            }
            prijezdy.sortBy { it.zaMin }

            val odjezdy = skupina.flatMap { (ti, k) ->
                instance.getValue(ti).filter { it !in pouzite }.map { Odjezd(it.base + jr.profily[it.profil].off[k], ti, it.base, it.profil) }
            }.filter { it.cas >= m - 0.5 }.distinctBy { it.cas to it.trasa }.sortedBy { it.cas }.take(maxOdjezdu)

            // hlavní trasa = ta s nejvíc spoji dnes
            val (hlavni, poradi) = skupina.maxBy { (ti, _) -> instance.getValue(ti).size }
            val cile = skupina.sortedByDescending { (ti, _) -> instance.getValue(ti).size }
                .map { (ti, _) -> jr.trasy[ti].cil }.distinct()
            Smer(linka, nastupiste, cile, hlavni, poradi, prijezdy, odjezdy)
        }.sortedBy { s -> minOf(s.vozy.firstOrNull()?.zaMin?.toDouble() ?: 9999.0, s.odjezdy.firstOrNull()?.let { it.cas - m } ?: 9999.0) }
    }

    /** Minuty od půlnoci → „14:05“ (i pro časy po půlnoci a před ní). */
    fun hodiny(min: Int): String {
        val x = ((min % 1440) + 1440) % 1440
        return "%d:%02d".format(x / 60, x % 60)
    }
}
