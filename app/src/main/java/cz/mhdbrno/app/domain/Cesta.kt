package cz.mhdbrno.app.domain

import cz.mhdbrno.app.data.JizdniRad
import cz.mhdbrno.app.data.Vuz
import java.time.ZonedDateTime

/**
 * Pravidelná cesta (např. do práce): z nástupní zastávky linkou [linka] (nástupiště = směr),
 * v [prestup] přestup na navazující linku až do výstupní zastávky.
 * Ukládá se jen v telefonu (Nastavení → Moje cesta), v kódu žádná trasa není.
 */
data class Cesta(
    val od: Int,
    val linka: String,
    val nastupiste: Int,
    val prestup: Prestup,
)

/** Jeden možný odjezd na cestě: první spoj (živě nebo podle JŘ) a jak na něj navazuje přestup. */
data class VariantaCesty(
    /** očekávaný odjezd z nástupní zastávky */
    val odjezd: Int,
    val plan: Int,
    /** vůz, když je už vidět na trase (jde na něj „Jedu tímto“) */
    val vuz: PrijezdVozu?,
    /** očekávaný příjezd na přestupní zastávku */
    val prijezd: Int,
    val prestup: StavPrestupu,
)

object Cesty {
    fun spocti(jr: JizdniRad, c: Cesta, vozy: Collection<Vuz>, ted: ZonedDateTime, pocet: Int = 3): List<VariantaCesty> {
        val m = ted.hour * 60 + ted.minute
        val smer = Prijezdy.spocti(jr, c.od, c.linka, vozy, ted, maxOdjezdu = 8)
            .firstOrNull { it.nastupiste == c.nastupiste } ?: return emptyList()

        // pořadí nástupní a přestupní zastávky v trase (spoje, které do přestupu nejedou, vynechat)
        fun poradi(ti: Int): Pair<Int, Int>? {
            val z = jr.trasy[ti].zast
            val k = z.indices.firstOrNull { jr.zast[z[it]].uzel == c.od } ?: return null
            val p = (k + 1 until z.size).firstOrNull { jr.zast[z[it]].uzel == c.prestup.uzel } ?: return null
            return k to p
        }

        class Kandidat(val odjezd: Int, val plan: Int, val vuz: PrijezdVozu?, val prijezd: Int, val planPrijezd: Int?)
        val kandidati = ArrayList<Kandidat>()
        for (v in smer.vozy) {
            // vůz bez spárovaného spoje by se na kartě zdvojil se spojem podle JŘ
            if (v.cas == null) continue
            val (k, p) = poradi(v.trasa) ?: continue
            val off = (v.profil ?: jr.profilyTrasy[v.trasa].firstOrNull())?.let { jr.profily[it].off } ?: continue
            val odjezd = v.cas ?: (m + v.zaMin)
            kandidati += Kandidat(odjezd, v.planovano ?: odjezd, v, odjezd + off[p] - off[k], v.planovano?.let { it + off[p] - off[k] })
        }
        for (o in smer.odjezdy) {
            val (_, p) = poradi(o.trasa) ?: continue
            val prijezd = o.start + jr.profily[o.profil].off[p]
            kandidati += Kandidat(o.cas, o.cas, null, prijezd, prijezd)
        }
        return kandidati.sortedBy { it.odjezd }.take(pocet).map { k ->
            VariantaCesty(k.odjezd, k.plan, k.vuz, k.prijezd, Prestupy.spocti(jr, c.prestup, k.prijezd, k.planPrijezd, vozy, ted))
        }
    }
}
