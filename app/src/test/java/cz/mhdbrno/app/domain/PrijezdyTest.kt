package cz.mhdbrno.app.domain

import cz.mhdbrno.app.data.JizdniRad
import cz.mhdbrno.app.data.Linka
import cz.mhdbrno.app.data.Profil
import cz.mhdbrno.app.data.Sluzba
import cz.mhdbrno.app.data.Spoj
import cz.mhdbrno.app.data.Trasa
import cz.mhdbrno.app.data.Uzel
import cz.mhdbrno.app.data.Vuz
import cz.mhdbrno.app.data.Zast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class PrijezdyTest {
    // linka 4: zastávky A–E (uzly 101–105), jízda mezi zastávkami 2 min, spoje 10:00–11:00 po 10 min
    private val jr = JizdniRad(
        "test",
        linky = listOf(Linka("4", 0, "")),
        uzly = (0 until 5).map { Uzel(101 + it, "Zastávka ${'A' + it}", 49.0 + it * 0.01, 16.0) },
        zast = (0 until 5).map { Zast(it, 49.0 + it * 0.01, 16.0, "Z1") },
        trasy = listOf(Trasa(0, "E", intArrayOf(0, 1, 2, 3, 4))),
        profily = listOf(Profil(0, intArrayOf(0, 2, 4, 6, 8))),
        spoje = (0..6).map { Spoj(0, 0, 600 + it * 10) },
        sluzby = listOf(Sluzba("1111111", 20260101, 20271231, emptySet(), emptySet())),
    )
    private val ted = ZonedDateTime.of(2026, 12, 14, 10, 25, 0, 0, ZoneId.of("Europe/Prague"))

    private fun vuz(posledni: Int, zpozdeni: Int, id: Int = 1) =
        Vuz(id, "4", 49.015, 16.0, 0.0, zpozdeni, posledni, 105, 0, false)

    @Test
    fun vuzSeZpozdenimSeSparujeSeSpojem() {
        val s = Prijezdy.spocti(jr, 3, "4", listOf(vuz(102, 2)), ted).single()
        val p = s.vozy.single()
        assertEquals(628, p.cas)       // spoj 10:20, u zastávky D v 10:26 + 2 min
        assertEquals(626, p.planovano)
        assertEquals(3, p.zaMin)
        assertEquals(2, p.zastavek)
        // spárovaný spoj už není mezi „dalšími podle JŘ“
        assertEquals(636, s.odjezdy.first().cas)
    }

    @Test
    fun bezVozuJenJizdniRad() {
        val s = Prijezdy.spocti(jr, 3, "4", emptyList(), ted).single()
        assertTrue(s.vozy.isEmpty())
        assertEquals(listOf(626, 636, 646, 656), s.odjezdy.map { it.cas })
        assertEquals(listOf("E"), s.cile)
    }

    @Test
    fun vuzZaZastavkouSeNepocita() {
        val s = Prijezdy.spocti(jr, 1, "4", listOf(vuz(104, 0)), ted).single()
        assertTrue(s.vozy.isEmpty())
    }

    @Test
    fun jinaLinkaNicNevraci() {
        assertTrue(Prijezdy.spocti(jr, 3, "9", listOf(vuz(102, 0)), ted).isEmpty())
    }

    @Test
    fun nesparovanyVuzDostaneHrubyOdhad() {
        // večer už žádný spoj nejede, vůz je ale vidět → odhad z jízdní doby (2 zastávky × 2 min)
        val vecer = ted.withHour(22)
        val p = Prijezdy.spocti(jr, 3, "4", listOf(vuz(102, 0)), vecer).single().vozy.single()
        assertNull(p.cas)
        assertEquals(4, p.zaMin)
    }

    @Test
    fun hodiny() {
        assertEquals("0:05", Prijezdy.hodiny(1445))
        assertEquals("23:55", Prijezdy.hodiny(-5))
        assertEquals("14:05", Prijezdy.hodiny(845))
    }
}

class ObjizdkaTest {
    // linka 4: běžná trasa A-B-C-D-E (uzly 101–105) dnes nejede, jezdí objížďka A-B-X-E (X = uzel 106)
    private val jr = JizdniRad(
        "test",
        linky = listOf(Linka("4", 0, "")),
        uzly = (0 until 6).map { Uzel(101 + it, "Z$it", 49.0, 16.0) },
        zast = (0 until 6).map { Zast(it, 49.0, 16.0, "Z1") },
        trasy = listOf(Trasa(0, "E", intArrayOf(0, 1, 2, 3, 4)), Trasa(0, "E", intArrayOf(0, 1, 5, 4))),
        profily = listOf(Profil(0, intArrayOf(0, 2, 4, 6, 8)), Profil(1, intArrayOf(0, 2, 5, 9))),
        spoje = listOf(Spoj(0, 0, 400)) + (0..6).map { Spoj(1, 0, 600 + it * 10) },
        sluzby = listOf(Sluzba("1111111", 20260101, 20271231, emptySet(), emptySet())),
    )

    @Test
    fun vuzNaObjizdceSeNezobrazi() {
        val ted = ZonedDateTime.of(2026, 12, 14, 10, 23, 0, 0, ZoneId.of("Europe/Prague"))
        val v = Vuz(1, "4", 49.0, 16.0, 0.0, 0, 102, 105, 0, false)
        val s = Prijezdy.spocti(jr, 3, "4", listOf(v), ted).single()
        assertTrue(s.vozy.isEmpty())
    }
}

class JizdaTest {
    private val jr = JizdniRad(
        "test",
        linky = listOf(Linka("4", 0, "")),
        uzly = (0 until 5).map { Uzel(101 + it, "Zastávka ${'A' + it}", 49.0, 16.0) },
        zast = (0 until 5).map { Zast(it, 49.0, 16.0, "Z1") },
        trasy = listOf(Trasa(0, "E", intArrayOf(0, 1, 2, 3, 4))),
        profily = listOf(Profil(0, intArrayOf(0, 2, 4, 6, 8))),
        spoje = listOf(Spoj(0, 0, 620)),
        sluzby = listOf(Sluzba("1111111", 20260101, 20271231, emptySet(), emptySet())),
    )
    private val ted = ZonedDateTime.of(2026, 12, 14, 10, 25, 0, 0, ZoneId.of("Europe/Prague"))

    @Test
    fun casyDoCileSeZpozdenim() {
        val j = Jizda(1, "4", 0, 620, 0, poradi = 0, cil = 3)
        val v = Vuz(1, "4", 49.0, 16.0, 0.0, 2, 102, 105, 0, false)
        val s = Jizdy.stav(jr, j, v, ted)
        assertEquals(1, s.poradi)                       // vůz projel B
        assertEquals(listOf(1, 2, 3, 4), s.zastavky.map { it.poradi })
        assertEquals(628, s.cilCas)                      // D: 10:26 + 2 min
        assertEquals(3, s.cilZaMin)
        assertTrue(!s.vCili)
        // vůz dojel do cíle
        assertTrue(Jizdy.stav(jr, j, v.copy(posledni = 104), ted).vCili)
    }
}

class PrestupTest {
    @Test
    fun hraniceVerdiktu() {
        assertEquals(Verdikt.STIHNES, Prestupy.verdikt(2))
        assertEquals(Verdikt.TESNE, Prestupy.verdikt(1))
        assertEquals(Verdikt.TESNE, Prestupy.verdikt(0))
        assertEquals(Verdikt.NESTIHNES, Prestupy.verdikt(-1))
    }

    // linka 9 odjíždí ze zastávky A (uzel 101) v 10:30, 10:40, 10:50
    private val jr = JizdniRad(
        "test",
        linky = listOf(Linka("9", 0, "")),
        uzly = (0 until 2).map { Uzel(101 + it, "Z$it", 49.0, 16.0) },
        zast = (0 until 2).map { Zast(it, 49.0, 16.0, "Z1") },
        trasy = listOf(Trasa(0, "B", intArrayOf(0, 1))),
        profily = listOf(Profil(0, intArrayOf(0, 5))),
        spoje = listOf(630, 640, 650).map { Spoj(0, 0, it) },
        sluzby = listOf(Sluzba("1111111", 20260101, 20271231, emptySet(), emptySet())),
    )
    private val ted = ZonedDateTime.of(2026, 12, 14, 10, 20, 0, 0, ZoneId.of("Europe/Prague"))
    private val p = Prestup("9", 0, 0, 0)

    @Test
    fun vcasStihnes() {
        val s = Prestupy.spocti(jr, p, mujPrijezd = 627, mujPlan = 627, vozy = emptyList(), ted = ted)
        assertEquals(630, s.spoj?.plan)
        assertEquals(3, s.rezerva)
        assertEquals(Verdikt.STIHNES, s.verdikt)
    }

    @Test
    fun seZpozdenimNestihnesADalsiSpoj() {
        // podle JŘ přijedu 10:27 (navazuje 10:30), ale mám zpoždění 5 min → 10:32
        val s = Prestupy.spocti(jr, p, mujPrijezd = 632, mujPlan = 627, vozy = emptyList(), ted = ted)
        assertEquals(-2, s.rezerva)
        assertEquals(Verdikt.NESTIHNES, s.verdikt)
        assertEquals(640, s.dalsi?.cas)
    }
}
