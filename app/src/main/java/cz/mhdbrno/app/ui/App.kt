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
import cz.mhdbrno.app.domain.Jizda
import cz.mhdbrno.app.domain.PrijezdVozu
import cz.mhdbrno.app.domain.Prijezdy
import cz.mhdbrno.app.domain.Cesta
import cz.mhdbrno.app.domain.Prestup
import cz.mhdbrno.app.domain.Verdikt
import cz.mhdbrno.app.domain.Smer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
                val jizda = s.jizda
                when {
                    jr == null -> NacitaniJr(s, vm)
                    s.obrazovka == Obrazovka.JIZDA && jizda != null -> JizdaScreen(s, jr, jizda, vm)
                    s.obrazovka == Obrazovka.CESTA -> CestaScreen(s, jr, vm)
                    s.obrazovka == Obrazovka.PRESTUP && jizda != null && vm.cilJizdy() != null ->
                        PrestupScreen(s, jr, jizda, vm.cilJizdy()!!, vm)
                    s.obrazovka == Obrazovka.ZASTAVKA || uzel == null -> UvodSMapou(s, jr, vm)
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
        Hlavicka("MHD Brno", "Na které zastávce stojíš? · mapa ← swipe", null)
        BannerJizdy(s, vm)
        LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            item {
                Spacer(Modifier.height(12.dp))
                // dopoledne nahoře cesta do práce, odpoledne z práce
                val odpoledne = java.time.LocalTime.now().hour >= 12
                val karty = listOf(false, true).let { if (odpoledne) it.reversed() else it }
                karty.forEach { z ->
                    val c = if (z) s.cestaZ else s.cesta
                    if (c != null) DoPraceKarta(s, jr, c, if (z) s.variantyCestyZ else s.variantyCesty, z, vm)
                    else OutlinedButton(onClick = { vm.upravCestu(z) }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (z) "Nastavit cestu z práce" else "Nastavit cestu do práce")
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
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
        BannerJizdy(s, vm)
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
                SmerKarta(smer, jr, smer === zvoleny, onJedu = { vm.jeduTimto(it) }) { vybrany = smer.linka to smer.nastupiste }
                Spacer(Modifier.height(8.dp))
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            MapaVozu(s, jr, uzel, zvoleny)
        }
    }
}

@Composable
private fun SmerKarta(smer: Smer, jr: JizdniRad, zvoleny: Boolean, onJedu: (PrijezdVozu) -> Unit, onClick: () -> Unit) {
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
                    Column(Modifier.weight(1f)) {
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
                    OutlinedButton(onClick = { onJedu(p) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)) {
                        Text("Jedu\ntímto", fontSize = 12.sp, lineHeight = 13.sp, textAlign = TextAlign.Center)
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

// ---------------------------------------------------------------- 4. Jedu tímto

@Composable
private fun BannerJizdy(s: UiStav, vm: MainViewModel) {
    val j = s.jizda ?: return
    Row(
        Modifier.fillMaxWidth().background(Color(0xFFFFF3C4)).clickable { vm.otevriJizdu() }.padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Jedeš linkou ${j.linka}", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Text("zobrazit →", color = Cervena)
    }
}

@Composable
private fun JizdaScreen(s: UiStav, jr: JizdniRad, j: Jizda, vm: MainViewModel) {
    val st = s.stavJizdy
    val trasa = jr.trasy[j.trasa]
    val vuz = st?.vuz
    Column(Modifier.fillMaxSize()) {
        Hlavicka(
            "Linka ${j.linka} → ${trasa.cil}",
            if (vuz != null) "● živě · poloha vozu před ${((System.currentTimeMillis() - vuz.cas) / 1000).coerceAtLeast(0)} s"
            else "⚠ vůz teď neposílá polohu",
        ) { vm.zpet() }
        // souhrn: zpoždění a příjezd do cíle
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            if (vuz != null) {
                Text(
                    textZpozdeni(vuz.zpozdeni).replaceFirstChar { it.uppercase() },
                    fontSize = 26.sp, fontWeight = FontWeight.Bold, color = barvaZpozdeni(vuz.zpozdeni),
                )
            } else {
                Text("Časy podle posledních známých údajů.", color = Color.Gray)
            }
            when {
                st?.vCili == true -> Text("Jsi v cíli ✓", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Zelena)
                j.cil != null && st?.cilCas != null -> Text(
                    "V cíli v ${Prijezdy.hodiny(st.cilCas)} (za ${st.cilZaMin} min) · ${jr.uzly[jr.zast[trasa.zast[j.cil]].uzel].nazev}",
                    fontSize = 18.sp, fontWeight = FontWeight.Medium,
                )
                else -> Text("Klepni na zastávku, kde vystupuješ.", fontSize = 15.sp, color = Color.Gray)
            }
            if (j.cil != null && st?.vCili != true) PrestupKarta(s, jr, j, vm)
            if (j.start == null) Text("Spoj se nepodařilo spárovat s jízdním řádem, časy jsou odhad.", fontSize = 12.sp, color = Color.Gray)
        }
        HorizontalDivider()
        LazyColumn(Modifier.weight(1f)) {
            items(st?.zastavky ?: emptyList(), key = { it.poradi }) { z ->
                val projel = z.poradi == st?.poradi
                val cil = z.poradi == j.cil
                Row(
                    Modifier.fillMaxWidth()
                        .background(if (cil) Color(0xFFFFF3C4) else Color.Transparent)
                        .clickable(enabled = !projel) { vm.nastavCil(z.poradi) }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(12.dp).clip(CircleShape)
                            .background(if (projel) barvaZpozdeni(vuz?.zpozdeni ?: 0) else Color.LightGray),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            (if (cil) "🏁 " else "") + z.nazev,
                            fontSize = 17.sp,
                            fontWeight = if (cil) FontWeight.Bold else FontWeight.Normal,
                            color = if (projel) Color.Gray else Color.Unspecified,
                        )
                        if (projel) Text("vůz projel / stojí", fontSize = 12.sp, color = Color.Gray)
                    }
                    if (!projel) {
                        Column(horizontalAlignment = Alignment.End) {
                            z.cas?.let { Text(Prijezdy.hodiny(it), fontSize = 17.sp, fontWeight = FontWeight.Bold) }
                            if (z.plan != null && z.cas != z.plan) Text("JŘ ${Prijezdy.hodiny(z.plan)}", fontSize = 12.sp, color = Color.Gray)
                        }
                    }
                }
                HorizontalDivider(color = Color(0xFFEEEEEE))
            }
        }
        Box(Modifier.fillMaxWidth().weight(0.8f)) {
            val cilUzel = j.cil?.let { jr.uzly[jr.zast[trasa.zast[it]].uzel] }
            val bod = cilUzel ?: jr.uzly[jr.zast[trasa.zast.last()].uzel]
            MapaVozu(
                jr = jr, bodLat = bod.lat, bodLon = bod.lon, trasa = j.trasa,
                vozy = listOfNotNull(vuz), zvyraznene = setOf(j.vuzId), fokus = vuz, fokusKlic = j.vuzId,
                poloha = s.poloha, sleduj = true,
            )
        }
        Button(
            onClick = { vm.vystoupil() },
            modifier = Modifier.fillMaxWidth().padding(12.dp).height(52.dp),
            colors = ButtonDefaults.buttonColors(containerColor = if (st?.vCili == true) Zelena else Cervena),
        ) { Text("Vystoupil jsem", fontSize = 18.sp) }
    }
}

// ---------------------------------------------------------------- 5. přestup

@Composable
private fun PrestupKarta(s: UiStav, jr: JizdniRad, j: Jizda, vm: MainViewModel) {
    val p = j.prestup
    if (p == null) {
        OutlinedButton(onClick = { vm.vyberPrestup() }, modifier = Modifier.padding(top = 6.dp)) { Text("+ Přestup v cíli") }
        return
    }
    val sp = s.stavPrestupu
    val barva = when (sp?.verdikt) {
        Verdikt.STIHNES -> Zelena
        Verdikt.TESNE -> Oranzova
        Verdikt.NESTIHNES -> Cervena
        null -> Color.Gray
    }
    Card(
        Modifier.fillMaxWidth().padding(top = 8.dp).clickable { vm.vyberPrestup() },
        colors = CardDefaults.cardColors(containerColor = barva.copy(alpha = 0.12f)),
    ) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when (sp?.verdikt) {
                        Verdikt.STIHNES -> "STIHNEŠ"
                        Verdikt.TESNE -> "TĚSNÉ"
                        Verdikt.NESTIHNES -> "NESTIHNEŠ"
                        null -> "Přestup"
                    },
                    fontSize = 24.sp, fontWeight = FontWeight.Bold, color = barva, modifier = Modifier.weight(1f),
                )
                Text("✕", fontSize = 20.sp, color = Color.Gray, modifier = Modifier.clickable { vm.nastavPrestup(null) }.padding(6.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                LinkaZnacka(p.linka, jr, maly = true)
                Text(
                    "  směr " + (sp?.cile?.take(2)?.joinToString(" / ") ?: "…"),
                    fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            val spoj = sp?.spoj
            when {
                sp == null -> Text("Počítám…", fontSize = 14.sp)
                spoj == null -> Text("Navazující spoj dnes podle jízdního řádu nenacházím.", fontSize = 14.sp)
                else -> {
                    Text(
                        "odjezd ${Prijezdy.hodiny(spoj.cas)}" +
                            (if (spoj.zive) " (" + textZpozdeni(spoj.zpozdeni ?: 0) + ")" else " (podle JŘ, vůz zatím nevidím)") +
                            " · rezerva ${sp.rezerva} min",
                        fontSize = 15.sp, fontWeight = FontWeight.Medium,
                    )
                    Text("budeš tam v ${Prijezdy.hodiny(sp.jsemTam)}" + if (p.chuze > 0) " (včetně ${p.chuze} min pěšky na ${jr.uzly[p.uzel].nazev})" else "", fontSize = 13.sp, color = Color.Gray)
                    sp.dalsi?.let { d ->
                        Text("Další spoj, který stihneš: ${Prijezdy.hodiny(d.cas)}", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    val vCili = (sp.dalsi ?: spoj).vCili
                    if (vCili != null && p.cil != null) {
                        Text("v cíli (${jr.uzly[p.cil].nazev}) v ${Prijezdy.hodiny(vCili)}", fontSize = 15.sp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrestupScreen(s: UiStav, jr: JizdniRad, j: Jizda, cil: Int, vm: MainViewModel) {
    // zastávky pro přestup: cílová + jiné do 100 m (pěšky)
    val kandidati = remember(jr, cil) {
        val c = jr.uzly[cil]
        val d = FloatArray(1)
        jr.uzly.indices.mapNotNull { i ->
            val u = jr.uzly[i]
            android.location.Location.distanceBetween(c.lat, c.lon, u.lat, u.lon, d)
            when {
                i == cil -> Triple(i, 0, 0)
                d[0] <= 100f -> Triple(i, d[0].toInt(), maxOf(1, kotlin.math.ceil(d[0] / 70.0).toInt()))
                else -> null
            }
        }.sortedBy { it.second }
    }
    val linky = remember(kandidati) {
        kandidati.flatMap { jr.linkyVUzlu(it.first) }.distinct().sortedWith(cz.mhdbrno.app.data.poradiLinek)
    }
    var vstup by remember { mutableStateOf("") }
    var linka by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        Hlavicka("Přestup: ${jr.uzly[cil].nazev}", if (linka == null) "Na jakou linku přestupuješ?" else "Kterým směrem?") {
            if (linka != null) linka = null else vm.zpet()
        }
        val l = linka
        if (l == null) {
            val shoda = linky.filter { it.startsWith(vstup, ignoreCase = true) }
            Column(Modifier.weight(1f).padding(12.dp)) {
                Text(vstup.ifEmpty { "–" }, fontSize = 40.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                FlowRow(
                    Modifier.padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) { shoda.forEach { x -> Box(Modifier.clickable { linka = x }) { LinkaZnacka(x, jr) } } }
                if (j.prestup != null) TextButton(onClick = { vm.nastavPrestup(null) }) { Text("Zrušit přestup") }
                Spacer(Modifier.weight(1f))
                listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("⌫", "0", "N")).forEach { rada ->
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rada.forEach { k ->
                            Button(
                                onClick = { if (k == "⌫") vstup = vstup.dropLast(1) else vstup = (vstup + k).take(4) },
                                modifier = Modifier.weight(1f).height(56.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE8E8E8), contentColor = Color.Black),
                            ) { Text(k, fontSize = 22.sp) }
                        }
                    }
                }
            }
        } else {
            val ted = java.time.ZonedDateTime.now(java.time.ZoneId.of("Europe/Prague"))
            LazyColumn(Modifier.weight(1f).padding(12.dp)) {
                kandidati.filter { l in jr.linkyVUzlu(it.first) }.forEach { (u, metru, chuze) ->
                    val smery = Prijezdy.spocti(jr, u, l, emptyList(), ted)
                    items(smery, key = { "$u/${it.nastupiste}" }) { sm ->
                        Card(
                            Modifier.fillMaxWidth().padding(bottom = 8.dp).clickable {
                                vm.nastavPrestup(Prestup(l, u, sm.nastupiste, chuze))
                            },
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    LinkaZnacka(l, jr)
                                    Text("  směr " + sm.cile.take(2).joinToString(" / "), fontWeight = FontWeight.Bold)
                                }
                                if (u != cil) Text("zastávka ${jr.uzly[u].nazev} · $metru m, pěšky $chuze min", fontSize = 13.sp, color = Color.Gray)
                                if (sm.odjezdy.isNotEmpty()) Text("odjezdy: " + sm.odjezdy.take(3).joinToString(", ") { Prijezdy.hodiny(it.cas) }, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 6. moje cesta (do práce)

@Composable
private fun DoPraceKarta(s: UiStav, jr: JizdniRad, c: Cesta, varianty: List<cz.mhdbrno.app.domain.VariantaCesty>, z: Boolean, vm: MainViewModel) {
    // klepnutí na kartu = nástupní zastávka s linkou a mapou vozů
    Card(
        Modifier.fillMaxWidth().clickable { vm.otevri(c.od, listOf(c.linka)) },
        colors = CardDefaults.cardColors(containerColor = if (z) Color(0xFFEAF7EC) else Color(0xFFEAF3FF)),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (z) "Z práce" else "Do práce", fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.weight(1f))
                Text("🗺 mapa", color = Cervena, fontSize = 14.sp, modifier = Modifier.padding(end = 4.dp))
                TextButton(onClick = { vm.upravCestu(z) }) { Text("upravit") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(jr.uzly[c.od].nazev + " ", fontSize = 13.sp)
                LinkaZnacka(c.linka, jr, maly = true)
                Text(" " + jr.uzly[c.prestup.uzel].nazev + " ", fontSize = 13.sp)
                LinkaZnacka(c.prestup.linka, jr, maly = true)
                c.prestup.cil?.let { Text(" " + jr.uzly[it].nazev, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            val m = java.time.LocalTime.now().let { it.hour * 60 + it.minute }
            if (varianty.isEmpty()) Text("Počítám… (nebo dnes už nic nejede)", fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
            varianty.forEach { v ->
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.width(92.dp)) {
                        Text(Prijezdy.hodiny(v.odjezd), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text(
                            if (v.vuz != null) "za ${maxOf(0, v.odjezd - m)} min" + (v.vuz.vuz.zpozdeni.takeIf { it != 0 }?.let { " · ${if (it > 0) "+" else ""}$it" } ?: "")
                            else "podle JŘ",
                            fontSize = 12.sp, color = if (v.vuz != null) barvaZpozdeni(v.vuz.vuz.zpozdeni) else Color.Gray,
                        )
                    }
                    val sp = v.prestup
                    val barva = when (sp.verdikt) {
                        Verdikt.STIHNES -> Zelena
                        Verdikt.TESNE -> Oranzova
                        Verdikt.NESTIHNES -> Cervena
                        null -> Color.Gray
                    }
                    Column(Modifier.weight(1f)) {
                        val spoj = sp.spoj
                        Text(
                            when (sp.verdikt) {
                                Verdikt.STIHNES -> "stihneš ${c.prestup.linka} v ${spoj?.let { Prijezdy.hodiny(it.cas) }}"
                                Verdikt.TESNE -> "těsné: ${c.prestup.linka} v ${spoj?.let { Prijezdy.hodiny(it.cas) }}"
                                Verdikt.NESTIHNES -> "nestihneš, další ${c.prestup.linka} v ${sp.dalsi?.let { Prijezdy.hodiny(it.cas) } ?: "?"}"
                                null -> "přestup nenalezen"
                            },
                            color = barva, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                        )
                        val vCili = (sp.dalsi ?: spoj)?.vCili
                        Text(
                            "přestup ${Prijezdy.hodiny(v.prijezd)}" +
                                (sp.rezerva?.let { " · rezerva $it min" } ?: "") +
                                (vCili?.let { (if (z) " · v cíli " else " · v práci ") + Prijezdy.hodiny(it) } ?: ""),
                            fontSize = 12.sp, color = Color.DarkGray,
                        )
                    }
                    if (v.vuz != null) {
                        OutlinedButton(
                            onClick = { vm.jeduDoPrace(v, z) },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
                        ) { Text("Jedu\ntímto", fontSize = 12.sp, lineHeight = 13.sp, textAlign = TextAlign.Center) }
                    }
                }
            }
        }
    }
}

/** Průvodce nastavením cesty: nástupní zastávka → linka a směr → přestupní zastávka → navazující linka a směr → výstup. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CestaScreen(s: UiStav, jr: JizdniRad, vm: MainViewModel) {
    var od by remember { mutableStateOf<Int?>(null) }
    var linka by remember { mutableStateOf<String?>(null) }
    var smer1 by remember { mutableStateOf<Smer?>(null) }
    var prestupUzel by remember { mutableStateOf<Int?>(null) }
    var linka2 by remember { mutableStateOf<String?>(null) }
    var smer2 by remember { mutableStateOf<Pair<Smer, Int>?>(null) } // směr a chůze
    var hledani by remember { mutableStateOf("") }
    val ted = remember { java.time.ZonedDateTime.now(java.time.ZoneId.of("Europe/Prague")) }
    val krok = when {
        od == null -> 1
        linka == null || smer1 == null -> 2
        prestupUzel == null -> 3
        linka2 == null || smer2 == null -> 4
        else -> 5
    }
    fun zpet() {
        when (krok) {
            1 -> vm.zpet()
            2 -> if (linka != null) linka = null else od = null
            3 -> { smer1 = null; linka = null }
            4 -> if (linka2 != null) linka2 = null else prestupUzel = null
            5 -> { smer2 = null; linka2 = null }
        }
    }
    BackHandler { zpet() }
    val nadpis = when (krok) {
        1 -> "Kde nastupuješ?"
        2 -> if (linka == null) "Jakou linkou jedeš?" else "Kterým směrem?"
        3 -> "Kde přestupuješ?"
        4 -> if (linka2 == null) "Na jakou linku přestupuješ?" else "Kterým směrem?"
        else -> "Kde vystupuješ?"
    }
    Column(Modifier.fillMaxSize()) {
        Hlavicka((if (s.cestaSlotZ) "Cesta z práce" else "Cesta do práce") + " · krok $krok/5", nadpis) { zpet() }
        LazyColumn(Modifier.weight(1f).padding(12.dp)) {
            when (krok) {
                1 -> {
                    item {
                        OutlinedTextField(
                            value = hledani, onValueChange = { hledani = it }, singleLine = true,
                            label = { Text("Hledat zastávku") }, modifier = Modifier.fillMaxWidth(),
                        )
                        if ((if (s.cestaSlotZ) s.cestaZ else s.cesta) != null) {
                            TextButton(onClick = { vm.ulozCestu(null) }) { Text("Smazat uloženou cestu") }
                        }
                    }
                    val seznam = if (hledani.isBlank()) s.blizke.map { it.first } else jr.hledej(hledani)
                    items(seznam) { u -> RadekZastavky(jr, u, null) { od = u } }
                }
                2 -> {
                    val u = od!!
                    val l = linka
                    if (l == null) item {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            jr.linkyVUzlu(u).forEach { x -> Box(Modifier.clickable { linka = x }) { LinkaZnacka(x, jr) } }
                        }
                    } else items(Prijezdy.spocti(jr, u, l, emptyList(), ted)) { sm ->
                        VolbaSmeru(jr, sm, null) { smer1 = sm }
                    }
                }
                3 -> {
                    val sm = smer1!!
                    val t = jr.trasy[sm.trasa]
                    items((sm.mojePoradi + 1 until t.zast.size).toList()) { i ->
                        val u = jr.zast[t.zast[i]].uzel
                        Text(
                            jr.uzly[u].nazev, fontSize = 18.sp,
                            modifier = Modifier.fillMaxWidth().clickable { prestupUzel = u }.padding(vertical = 10.dp),
                        )
                        HorizontalDivider()
                    }
                }
                4 -> {
                    val pu = prestupUzel!!
                    // přestupní zastávka + jiné do 100 m
                    val c = jr.uzly[pu]
                    val d = FloatArray(1)
                    val kand = jr.uzly.indices.mapNotNull { i ->
                        val x = jr.uzly[i]
                        android.location.Location.distanceBetween(c.lat, c.lon, x.lat, x.lon, d)
                        when {
                            i == pu -> i to 0
                            d[0] <= 100f -> i to maxOf(1, kotlin.math.ceil(d[0] / 70.0).toInt())
                            else -> null
                        }
                    }
                    val l2 = linka2
                    if (l2 == null) item {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            kand.flatMap { jr.linkyVUzlu(it.first) }.distinct().sortedWith(cz.mhdbrno.app.data.poradiLinek)
                                .filter { it != linka }
                                .forEach { x -> Box(Modifier.clickable { linka2 = x }) { LinkaZnacka(x, jr) } }
                        }
                    } else kand.filter { l2 in jr.linkyVUzlu(it.first) }.forEach { (u, chuze) ->
                        items(Prijezdy.spocti(jr, u, l2, emptyList(), ted)) { sm ->
                            VolbaSmeru(jr, sm, if (u != pu) "zastávka ${jr.uzly[u].nazev}, pěšky $chuze min" else null) {
                                smer2 = sm to chuze
                            }
                        }
                    }
                }
                else -> {
                    val (sm, chuze) = smer2!!
                    // všechny zastávky, kam navazující linka z tohoto nástupiště jede (napříč variantami trasy)
                    val cile = jr.trasyUzlu[jr.zast[sm.nastupiste].uzel].orEmpty()
                        .filter { jr.linky[jr.trasy[it].linka].nazev == sm.linka }
                        .flatMap { ti ->
                            val z = jr.trasy[ti].zast
                            val k = z.indexOf(sm.nastupiste)
                            if (k < 0) emptyList() else (k + 1 until z.size).map { jr.zast[z[it]].uzel }
                        }.distinct()
                    items(cile) { u ->
                        Text(
                            jr.uzly[u].nazev, fontSize = 18.sp,
                            modifier = Modifier.fillMaxWidth().clickable {
                                val s1 = smer1!!
                                vm.ulozCestu(
                                    Cesta(od!!, linka!!, s1.nastupiste, Prestup(sm.linka, jr.zast[sm.nastupiste].uzel, sm.nastupiste, chuze, u)),
                                )
                            }.padding(vertical = 10.dp),
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun VolbaSmeru(jr: JizdniRad, sm: Smer, poznamka: String?, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(bottom = 8.dp).clickable { onClick() }) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LinkaZnacka(sm.linka, jr)
                Text("  směr " + sm.cile.take(3).joinToString(" / "), fontWeight = FontWeight.Bold)
            }
            if (poznamka != null) Text(poznamka, fontSize = 13.sp, color = Color.Gray)
        }
    }
}

/** Úvodní obrazovka a swipem doleva velká mapa. */
@Composable
private fun UvodSMapou(s: UiStav, jr: JizdniRad, vm: MainViewModel) {
    val pager = androidx.compose.foundation.pager.rememberPagerState(initialPage = if (vm.nahledMapa) 1 else 0) { 2 }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    BackHandler(enabled = pager.currentPage == 1) { scope.launch { pager.animateScrollToPage(0) } }
    androidx.compose.foundation.pager.HorizontalPager(
        state = pager,
        // na mapě se táhnutím posouvá mapa, zpět šipkou nebo systémovým Zpět
        userScrollEnabled = pager.currentPage == 0,
        beyondViewportPageCount = 1,
    ) { strana ->
        if (strana == 0) ZastavkaScreen(s, jr, vm)
        else MapaScreen(s, jr, vm) { scope.launch { pager.animateScrollToPage(0) } }
    }
}
