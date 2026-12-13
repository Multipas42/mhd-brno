package cz.mhdbrno.app.domain

import cz.mhdbrno.app.data.JizdniRad
import cz.mhdbrno.app.data.Vuz
import java.time.ZonedDateTime

/** Navazující spoj: linka z přestupní zastávky (uzel) a nástupiště (= směr), pěšky [chuze] min. */
data class Prestup(
    val linka: String,
    val uzel: Int,
    val nastupiste: Int,
    val chuze: Int,
    /** kde z navazujícího spoje vystupuji (index uzlu); null = neřeším, berou se všechny spoje směru */
    val cil: Int? = null,
)

enum class Verdikt { STIHNES, TESNE, NESTIHNES }

/** Odjezd navazujícího spoje: očekávaný čas, čas podle JŘ a jestli je vůz už vidět (živá data). */
data class OdjezdPrestupu(
    val cas: Int,
    val plan: Int,
    val zive: Boolean,
    val zpozdeni: Int?,
    /** očekávaný příjezd do výstupní zastávky (když je zadaná) */
    val vCili: Int? = null,
)

data class StavPrestupu(
    /** kdy budu na nástupišti (můj příjezd + chůze), min od půlnoci */
    val jsemTam: Int,
    /** spoj, na který podle jízdního řádu navazuji */
    val spoj: OdjezdPrestupu?,
    /** rezerva v minutách (záporná = ujede mi) */
    val rezerva: Int?,
    val verdikt: Verdikt?,
    /** když nestihnu: první spoj, který stihnu */
    val dalsi: OdjezdPrestupu?,
    val cile: List<String>,
)

object Prestupy {
    const val TESNE_MIN = 2

    fun verdikt(rezerva: Int): Verdikt = when {
        rezerva >= TESNE_MIN -> Verdikt.STIHNES
        rezerva >= 0 -> Verdikt.TESNE
        else -> Verdikt.NESTIHNES
    }

    /**
     * [mujPrijezd] = můj očekávaný příjezd do cíle (JŘ + zpoždění), [mujPlan] = podle JŘ.
     * Navazující spoj = první, který podle JŘ odjíždí po mém plánovaném příjezdu + chůzi
     * (na ten bych za normálních okolností přestoupil); rezerva se počítá s živými časy obou.
     */
    fun spocti(
        jr: JizdniRad, p: Prestup, mujPrijezd: Int, mujPlan: Int?, vozy: Collection<Vuz>, ted: ZonedDateTime,
    ): StavPrestupu {
        val smery = Prijezdy.spocti(jr, p.uzel, p.linka, vozy, ted, maxOdjezdu = 12)
        val smer = smery.firstOrNull { it.nastupiste == p.nastupiste }
        val jsemTam = mujPrijezd + p.chuze
        if (smer == null) return StavPrestupu(jsemTam, null, null, null, null, emptyList())
        // pořadí přestupní a výstupní zastávky v trase; null = spoj do výstupní zastávky nejede
        fun poradi(ti: Int): Pair<Int, Int?>? {
            val z = jr.trasy[ti].zast
            val k = z.indices.firstOrNull { jr.zast[z[it]].uzel == p.uzel } ?: return null
            if (p.cil == null) return k to null
            val c = (k + 1 until z.size).firstOrNull { jr.zast[z[it]].uzel == p.cil } ?: return null
            return k to c
        }
        val odjezdy = (
            smer.vozy.mapNotNull { v ->
                if (v.cas == null || v.planovano == null) return@mapNotNull null
                val (k, c) = poradi(v.trasa) ?: return@mapNotNull null
                val off = v.profil?.let { jr.profily[it].off }
                val vCili = if (c != null && off != null) v.cas + off[c] - off[k] else null
                OdjezdPrestupu(v.cas, v.planovano, true, v.vuz.zpozdeni, vCili)
            } + smer.odjezdy.mapNotNull { o ->
                val (k, c) = poradi(o.trasa) ?: return@mapNotNull null
                val off = jr.profily[o.profil].off
                OdjezdPrestupu(o.cas, o.cas, false, null, c?.let { o.start + off[it] })
            }
            ).sortedBy { it.plan }
        val planTam = (mujPlan ?: mujPrijezd) + p.chuze
        val spoj = odjezdy.firstOrNull { it.plan >= planTam }
        val rezerva = spoj?.let { it.cas - jsemTam }
        val verdikt = rezerva?.let { verdikt(it) }
        val dalsi = if (verdikt == Verdikt.NESTIHNES) odjezdy.filter { it.cas >= jsemTam }.minByOrNull { it.cas } else null
        return StavPrestupu(jsemTam, spoj, rezerva, verdikt, dalsi, smer.cile)
    }
}
