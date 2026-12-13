package cz.mhdbrno.app.domain

import cz.mhdbrno.app.data.JizdniRad
import cz.mhdbrno.app.data.Vuz
import java.time.ZonedDateTime
import kotlin.math.ceil

/** Jízda konkrétním vozem („Jedu tímto“). */
data class Jizda(
    val vuzId: Int,
    val linka: String,
    val trasa: Int,
    /** spárovaný spoj (null = nepodařilo se spárovat, časy jen odhadem) */
    val start: Int?,
    val profil: Int?,
    /** poslední projetá zastávka (pořadí v trase) */
    val poradi: Int,
    /** cílová zastávka (pořadí v trase), null = nezvolena */
    val cil: Int? = null,
    /** navazující spoj v cíli */
    val prestup: Prestup? = null,
)

data class ZastavkaJizdy(
    val poradi: Int,
    val uzel: Int,
    val nazev: String,
    /** očekávaný čas (min od dnešní půlnoci) = jízdní řád + zpoždění, nebo odhad */
    val cas: Int?,
    /** čas podle jízdního řádu */
    val plan: Int?,
)

data class StavJizdy(
    val vuz: Vuz?,
    val poradi: Int,
    /** poslední projetá zastávka a všechny další až na konečnou */
    val zastavky: List<ZastavkaJizdy>,
    val cilCas: Int?,
    val cilPlan: Int?,
    val cilZaMin: Int?,
    val vCili: Boolean,
)

object Jizdy {
    /** Nová pozice vozu v trase: první výskyt jeho poslední zastávky od dosavadní pozice dál (vůz necouvá). */
    fun posun(jr: JizdniRad, j: Jizda, vuz: Vuz?): Int {
        if (vuz == null) return j.poradi
        val ui = jr.uzelPodleCisla[vuz.posledni] ?: return j.poradi
        val z = jr.trasy[j.trasa].zast
        return (j.poradi until z.size).firstOrNull { jr.zast[z[it]].uzel == ui } ?: j.poradi
    }

    fun stav(jr: JizdniRad, j: Jizda, vuz: Vuz?, ted: ZonedDateTime): StavJizdy {
        val t = jr.trasy[j.trasa]
        val poradi = posun(jr, j, vuz)
        val m = ted.hour * 60 + ted.minute + ted.second / 60.0
        val zpozdeni = vuz?.zpozdeni ?: 0
        val off = (j.profil ?: jr.profilyTrasy[j.trasa].firstOrNull())?.let { jr.profily[it].off }
        val zastavky = (poradi until t.zast.size).map { x ->
            val u = jr.zast[t.zast[x]].uzel
            val plan = if (j.start != null && off != null) j.start + off[x] else null
            val cas = when {
                plan != null -> plan + zpozdeni
                off != null -> (m + off[x] - off[poradi]).toInt()
                else -> null
            }
            ZastavkaJizdy(x, u, jr.uzly[u].nazev, cas, plan)
        }
        val cil = j.cil?.let { c -> zastavky.firstOrNull { it.poradi == c } }
        return StavJizdy(
            vuz = vuz,
            poradi = poradi,
            zastavky = zastavky,
            cilCas = cil?.cas,
            cilPlan = cil?.plan,
            cilZaMin = cil?.cas?.let { ceil(it - m).toInt().coerceAtLeast(0) },
            vCili = j.cil != null && poradi >= j.cil,
        )
    }
}
