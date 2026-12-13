package cz.mhdbrno.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DataTest {
    @Test
    fun zpravaStreamu() {
        val v = parseVuz(
            """{"geometry":{"x":16.62,"y":49.19},"attributes":{"ID":30377,"VType":5,"Lat":49.194683,"Lng":16.622793,
            "Bearing":270.0,"LineID":147,"LineName":"R8","Delay":2.0,"LastStopID":1286,"FinalStopID":17446,
            "IsInactive":"false","TimeUpdated":1797170108992}}""",
        )!!
        assertEquals(30377, v.id)
        assertEquals("R8", v.linka)
        assertEquals(2, v.zpozdeni)
        assertEquals(1286, v.posledni)
        assertEquals(17446, v.konecna)
        assertFalse(v.neaktivni)
        assertNull(parseVuz("nesmysl"))
    }

    @Test
    fun kalendar() {
        val s = Sluzba("1111100", 20261211, 20270501, setOf(20261219), setOf(20261224))
        assertTrue(s.jede(LocalDate.of(2026, 12, 14)))   // pondělí
        assertFalse(s.jede(LocalDate.of(2026, 12, 13)))  // neděle
        assertTrue(s.jede(LocalDate.of(2026, 12, 19)))   // sobota navíc
        assertFalse(s.jede(LocalDate.of(2026, 12, 24)))  // vyjma
        assertFalse(s.jede(LocalDate.of(2027, 5, 3)))    // po platnosti
    }

    @Test
    fun parseJizdnihoRadu() {
        val jr = JizdniRad.parse(
            """{"vytvoreno":"x","linky":[["41",3,"7FFFAA"]],"uzly":[[1,"Česká",49.1,16.1],[2,"B",49.2,16.2]],
            "zast":[[0,49.1,16.1,"Z1"],[0,49.1002,16.1,"Z2"],[1,49.2,16.2,"Z1"]],"trasy":[[0,"B",[0,2]],[0,"A",[2,1]]],
            "profily":[[0,[0,3]],[1,[0,4]]],"spoje":[[0,0,272],[0,0,1502],[1,0,300]],
            "sluzby":[["1111100",20261211,20270501,[],[20261224]]]}""",
        )
        assertEquals(listOf("41"), jr.linkyVUzlu(0))
        assertEquals(listOf("41"), jr.linkyVUzlu(1))
        assertEquals(listOf(0), jr.hledej("ceska"))
        assertEquals(2, jr.spojeProfilu[0].size)
    }

    @Test
    fun verze() {
        assertEquals(12, parseReleaseRun("""{"name":"Verze 0.1.12 (main)"}"""))
        assertTrue(compareVersions(13, 12) is UpdateStatus.Available)
        assertEquals(UpdateStatus.UpToDate, compareVersions(12, 12))
    }
}
