package cz.mhdbrno.app.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cz.mhdbrno.app.BuildConfig
import cz.mhdbrno.app.MainActivity
import cz.mhdbrno.app.data.JizdniRad
import cz.mhdbrno.app.data.StavSpojeni
import cz.mhdbrno.app.data.UpdateChecker
import cz.mhdbrno.app.data.UpdateStatus
import cz.mhdbrno.app.domain.Prijezdy
import cz.mhdbrno.app.domain.Smer
import kotlinx.coroutines.delay

val Cervena = Color(0xFFD7262E)
val Zelena = Color(0xFF2E9E44)
val Oranzova = Color(0xFFE68A00)
val Modra = Color(0xFF1E6FD9)

/** Barva podle zpoždění: včas zelená, mírné zpoždění oranžová, velké červená, napřed modrá. */
fun barvaZpozdeni(min: Int): Color = when {
    min < 0 -> Modra
    min <= 1 -> Zelena
    min <= 4 -> Oranzova
    else -> Cervena
}

fun textZpozdeni(min: Int): String = when {
    min < 0 -> "jede o ${-min} min napřed"
    min == 0 -> "včas"
    else -> "zpoždění $min min"
}

fun zastavekText(n: Int): String = when {
    n == 0 -> "u zastávky"
    n == 1 -> "1 zastávka daleko"
    n in 2..4 -> "$n zastávky daleko"
    else -> "$n zastávek daleko"
}

@Composable
fun App(vm: MainViewModel) {
    val s by vm.stav.collectAsStateWithLifecycle()
    MaterialTheme(colorScheme = lightColorScheme(primary = Cervena, secondary = Modra)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.safeDrawingPadding()) {
                BackHandler(enabled = s.obrazovka != Obrazovka.ZASTAVKA) { vm.zpet() }
                val jr = s.jr
                val uzel = s.uzel
                when {
                    jr == null -> NacitaniJr(s, vm)
                    s.obrazovka == Obrazovka.ZASTAVKA || uzel == null -> ZastavkaScreen(s, jr, vm)
                    s.obrazovka == Obrazovka.LINKA -> LinkaScreen(s, jr, uzel, vm)
                    else -> DetailScreen(s, jr, uzel, vm)
                }
            }
        }
    }
}

@Composable
private fun NacitaniJr(s: UiStav, vm: MainViewModel) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (s.jrChyba != null) {
            Text(s.jrChyba, color = Cervena, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            Button(onClick = { vm.zkusJrZnovu() }) { Text("Zkusit znovu") }
        } else {
            CircularProgressIndicator()
            Spacer(Modifier.height(16.dp))
            Text("Stahuji jízdní řád IDS JMK…")
        }
    }
}

@Composable
private fun Hlavicka(titulek: String, podtitulek: String? = null, zpet: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().background(Cervena).padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (zpet != null) {
            Text(
                "←", color = Color.White, fontSize = 26.sp,
                modifier = Modifier.clip(CircleShape).clickable { zpet() }.padding(horizontal = 12.dp),
            )
        } else Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(titulek, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (podtitulek != null) Text(podtitulek, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
        }
    }
}

// ---------------------------------------------------------------- 1. zastávka

@Composable
private fun ZastavkaScreen(s: UiStav, jr: JizdniRad, vm: MainViewModel) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        Hlavicka("MHD Brno", "Na které zastávce stojíš?", null)
        LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            s.naposledy?.let { (u, linky) ->
                if (u < jr.uzly.size) item {
                    Spacer(Modifier.height(12.dp))
                    Card(
                        Modifier.fillMaxWidth().clickable { vm.otevri(u, linky) },
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3C4)),
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text("Naposledy", fontSize = 12.sp, color = Color.Gray)
                            Text(jr.uzly[u].nazev, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            if (linky.isNotEmpty()) Row(Modifier.padding(top = 4.dp)) { linky.forEach { LinkaZnacka(it, jr); Spacer(Modifier.width(6.dp)) } }
                        }
                    }
                }
            }
            item {
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = s.hledani, onValueChange = vm::hledej, singleLine = true,
                    label = { Text("Hledat zastávku podle jména") }, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
            }
            if (s.hledani.isNotBlank()) {
                val vysledky = jr.hledej(s.hledani)
                if (vysledky.isEmpty()) item { Text("Nic nenalezeno.", Modifier.padding(8.dp)) }
                items(vysledky) { u -> RadekZastavky(jr, u, null) { vm.vyberZastavku(u) } }
            } else {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Zastávky v okolí", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (s.polohaHledam) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        TextButton(onClick = { (ctx as? MainActivity)?.pozadejOPolohu() }) { Text("📍 Znovu najít") }
                    }
                    s.polohaChyba?.let { Text(it, color = Cervena, fontSize = 14.sp) }
                    if (s.blizke.isEmpty() && s.polohaChyba == null && !s.polohaHledam && s.poloha != null) {
                        Text("Do 1 km není žádná zastávka. Hledej podle jména.", fontSize = 14.sp)
                    }
                    if (s.poloha == null && s.polohaHledam) Text("Hledám tvou polohu…", fontSize = 14.sp)
                }
                items(s.blizke) { (u, m) -> RadekZastavky(jr, u, m) { vm.vyberZastavku(u) } }
            }
        }
        Paticka(s)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RadekZastavky(jr: JizdniRad, u: Int, metru: Int?, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(jr.uzly[u].nazev, fontSize = 18.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            if (metru != null) Text("$metru m", color = Color.Gray)
        }
        FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            jr.linkyVUzlu(u).take(16).forEach { LinkaZnacka(it, jr, maly = true) }
        }
    }
    HorizontalDivider()
}

/** Číslo linky v barevném rámečku (tramvaj červeně, trolejbus zeleně, bus modře, vlak černě). */
@Composable
fun LinkaZnacka(nazev: String, jr: JizdniRad, maly: Boolean = false) {
    val typ = jr.linkyPodleNazvu[nazev]?.firstOrNull()?.let { jr.linky[it].typ } ?: 3
    Text(
        nazev,
        color = Color.White,
        fontWeight = FontWeight.Bold,
        fontSize = if (maly) 12.sp else 16.sp,
        modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(barvaTypu(typ, nazev))
            .padding(horizontal = if (maly) 5.dp else 8.dp, vertical = if (maly) 1.dp else 3.dp),
    )
}

fun barvaTypu(typ: Int, nazev: String = ""): Color = when {
    nazev.startsWith("N") -> Color(0xFF333366)
    typ == 0 -> Cervena
    typ == 800 || typ == 11 -> Zelena
    typ == 2 -> Color(0xFF222222)
    else -> Modra
}

@Composable
private fun Paticka(s: UiStav) {
    val ctx = LocalContext.current
    Row(
        Modifier.fillMaxWidth().background(Color(0xFFF2F2F2)).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Verze ${BuildConfig.VERSION_NAME}" + (s.jr?.vytvoreno?.take(10)?.let { " · JŘ $it" } ?: ""),
            fontSize = 12.sp, color = Color.Gray, modifier = Modifier.weight(1f),
        )
        when (val u = s.update) {
            is UpdateStatus.Available -> Button(
                onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(UpdateChecker.APK))) },
                colors = ButtonDefaults.buttonColors(containerColor = Cervena),
            ) { Text("Stáhnout ${u.version}", fontSize = 13.sp) }
            UpdateStatus.UpToDate -> Text("✓ aktuální", fontSize = 12.sp, color = Zelena)
            UpdateStatus.Unknown -> {}
        }
    }
}

// ---------------------------------------------------------------- 2. číselník linky

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinkaScreen(s: UiStav, jr: JizdniRad, uzel: Int, vm: MainViewModel) {
    val linky = remember(jr, uzel) { jr.linkyVUzlu(uzel) }
    val pismena = remember(linky) { linky.flatMap { l -> l.filter { !it.isDigit() }.map { it.toString() } }.distinct().sorted() }
    val shoda = linky.filter { it.startsWith(s.vstup, ignoreCase = true) }
    val presne = linky.firstOrNull { it.equals(s.vstup, ignoreCase = true) }
    Column(Modifier.fillMaxSize()) {
        Hlavicka(jr.uzly[uzel].nazev, "Na jakou linku čekáš?") { vm.zpet() }
        Column(Modifier.weight(1f).padding(12.dp)) {
            Text(
                s.vstup.ifEmpty { "–" },
                fontSize = 44.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
                color = if (s.vstup.isNotEmpty() && shoda.isEmpty()) Cervena else Color.Unspecified,
            )
            if (s.vstup.isNotEmpty() && shoda.isEmpty()) {
                Text("Linka ${s.vstup} tady nezastavuje.", color = Cervena, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(8.dp))
            Text(if (s.vstup.isEmpty()) "Linky na této zastávce:" else "Odpovídá:", fontSize = 13.sp, color = Color.Gray)
            FlowRow(
                Modifier.padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                shoda.forEach { l -> Box(Modifier.clickable { vm.pridejLinku(l) }) { LinkaZnacka(l, jr) } }
            }
            Spacer(Modifier.weight(1f))
            if (pismena.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    pismena.forEach { p ->
                        OutlinedButton(onClick = { vm.naCiselniku(p) }, modifier = Modifier.weight(1f)) { Text(p, fontSize = 18.sp) }
                    }
                }
            }
            val klavesy = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("⌫", "0", "OK"))
            klavesy.forEach { rada ->
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    rada.forEach { k ->
                        val ok = k == "OK"
                        Button(
                            onClick = {
                                when (k) {
                                    "⌫" -> vm.smazZnak()
                                    "OK" -> presne?.let { vm.pridejLinku(it) }
                                    else -> vm.naCiselniku(k)
                                }
                            },
                            enabled = !ok || presne != null,
                            modifier = Modifier.weight(1f).height(60.dp),
                            colors = if (ok) ButtonDefaults.buttonColors(containerColor = Zelena)
                            else ButtonDefaults.buttonColors(containerColor = Color(0xFFE8E8E8), contentColor = Color.Black),
                        ) { Text(k, fontSize = 24.sp) }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 3. příjezdy + mapa

@Composable
private fun DetailScreen(s: UiStav, jr: JizdniRad, uzel: Int, vm: MainViewModel) {
    var vybrany by remember(uzel, s.linky) { mutableStateOf<Pair<String, Int>?>(null) }
    var ted by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); ted = System.currentTimeMillis() } }
    val stari = if (s.posledniZprava > 0) ((ted - s.posledniZprava) / 1000).toInt() else null
    val stavText = when {
        s.spojeni == StavSpojeni.PRIPOJENO && stari != null && stari < 30 -> "● živě · data před $stari s"
        s.spojeni == StavSpojeni.PRIPOJENO -> "● připojeno, čekám na data…"
        s.spojeni == StavSpojeni.PRIPOJUJI -> "připojuji se k živým polohám…"
        s.spojeni == StavSpojeni.CHYBA -> "⚠ živé polohy nedostupné, zkouším znovu"
        else -> "odpojeno"
    }
    val zvoleny = s.smery.firstOrNull { it.linka to it.nastupiste == vybrany } ?: s.smery.firstOrNull()
    Column(Modifier.fillMaxSize()) {
        Hlavicka(jr.uzly[uzel].nazev, stavText) { vm.zpet() }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            s.linky.forEach { l ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LinkaZnacka(l, jr)
                    Text(" ✕", color = Color.Gray, modifier = Modifier.clickable { vm.odeberLinku(l) }.padding(4.dp))
                }
            }
            Spacer(Modifier.weight(1f))
            if (s.linky.size < 3) OutlinedButton(onClick = { vm.dalsiLinka() }) { Text("+ linka") }
        }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            if (s.smery.isEmpty()) item { Text("Počítám…", Modifier.padding(12.dp)) }
            items(s.smery, key = { it.linka + "/" + it.nastupiste }) { smer ->
                SmerKarta(smer, jr, smer === zvoleny) { vybrany = smer.linka to smer.nastupiste }
                Spacer(Modifier.height(8.dp))
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            MapaVozu(s, jr, uzel, zvoleny)
        }
    }
}

@Composable
private fun SmerKarta(smer: Smer, jr: JizdniRad, zvoleny: Boolean, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = if (zvoleny) Color(0xFFFFF3C4) else Color(0xFFF4F4F4)),
    ) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LinkaZnacka(smer.linka, jr)
                Text(
                    "  směr " + smer.cile.take(2).joinToString(" / "),
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (smer.vozy.isEmpty()) {
                Text("Vůz na trase zatím nevidím.", fontSize = 14.sp, color = Color.Gray, modifier = Modifier.padding(top = 4.dp))
            }
            smer.vozy.take(2).forEach { p ->
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(barvaZpozdeni(p.vuz.zpozdeni)))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            buildString {
                                append(if (p.zaMin <= 0) "přijíždí" else "přijede za ${p.zaMin} min")
                                p.cas?.let { append("  (${Prijezdy.hodiny(it)})") }
                                if (p.cas == null) append("  (odhad)")
                            },
                            fontSize = 20.sp, fontWeight = FontWeight.Bold,
                        )
                        Text(
                            textZpozdeni(p.vuz.zpozdeni) + " · " + zastavekText(p.zastavek) +
                                (p.planovano?.let { " · podle JŘ ${Prijezdy.hodiny(it)}" } ?: ""),
                            fontSize = 14.sp, color = barvaZpozdeni(p.vuz.zpozdeni).copy(alpha = 0.9f),
                        )
                    }
                }
            }
            val teMin = java.time.LocalTime.now().let { it.hour * 60 + it.minute }
            val prvni = smer.odjezdy.firstOrNull()?.cas
            if (smer.vozy.isEmpty() && prvni != null && prvni - teMin > 60) {
                Text(
                    "Teď tudy podle jízdního řádu nejede (nejspíš výluka nebo objížďka).",
                    fontSize = 14.sp, color = Cervena, modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (smer.odjezdy.isNotEmpty()) {
                Text(
                    (if (smer.vozy.isEmpty()) "Podle jízdního řádu: " else "Další podle JŘ: ") +
                        smer.odjezdy.take(3).joinToString(", ") { Prijezdy.hodiny(it.cas) },
                    fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp),
                )
            } else if (smer.vozy.isEmpty()) {
                Text("Dnes už podle jízdního řádu nic nejede.", fontSize = 14.sp)
            }
        }
    }
}
