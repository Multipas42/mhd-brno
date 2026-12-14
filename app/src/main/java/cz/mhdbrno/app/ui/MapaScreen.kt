package cz.mhdbrno.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cz.mhdbrno.app.data.JizdniRad
import cz.mhdbrno.app.domain.Prijezdy
import java.time.ZoneId
import java.time.ZonedDateTime

/** Velká mapa (swipe doleva z úvodní obrazovky): živé vozy vybraných linek a moje zastávky. */
@Composable
fun MapaScreen(s: UiStav, jr: JizdniRad, vm: MainViewModel, zpet: () -> Unit) {
    var vybrany by remember { mutableStateOf<Int?>(null) }
    var pridat by remember { mutableStateOf(false) }
    // moje zastávka = nástup z cesty do práce, jinak naposledy použitá
    val moje = s.cesta?.od ?: s.naposledy?.first ?: s.blizke.firstOrNull()?.first
    val dalsi = listOfNotNull(s.cesta, s.cestaZ)
        .flatMap { c -> listOfNotNull(c.od, c.prestup.uzel, c.prestup.cil) }.distinct().filter { it != moje }
    val viditelne = s.mapaLinky.filter { it !in s.mapaSkryte }
    val vozy = s.vozy.values.filter { it.linka in viditelne }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().background(Cervena).padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("←", color = Color.White, fontSize = 24.sp, modifier = Modifier.clickable { zpet() }.padding(horizontal = 10.dp))
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                s.mapaLinky.forEach { l ->
                    Box(
                        Modifier.alpha(if (l in s.mapaSkryte) 0.4f else 1f)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                            .background(Color.White).padding(2.dp)
                            .clickable { vm.prepniNaMape(l) },
                    ) { LinkaZnacka(l, jr) }
                }
                Text(
                    "+", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { pridat = true }.padding(horizontal = 10.dp),
                )
            }
            Text("${vozy.size} vozů", color = Color.White, fontSize = 12.sp)
        }
        Box(Modifier.fillMaxSize()) {
            if (moje == null) {
                Text("Nejdřív si vyber zastávku nebo nastav cestu do práce.", Modifier.padding(16.dp))
            } else {
                val u = jr.uzly[moje]
                MapaVozu(
                    jr = jr, bodLat = u.lat, bodLon = u.lon, trasa = null,
                    vozy = vozy, zvyraznene = vozy.map { it.id }.toSet(), fokus = null, fokusKlic = moje,
                    poloha = s.poloha, sleduj = false,
                    dalsiBody = dalsi.map { jr.uzly[it].lat to jr.uzly[it].lon },
                    onVuz = { vybrany = it }, zoom = 13.5,
                    zastavkyLinek = remember(viditelne, jr) {
                        val li = viditelne.flatMap { jr.linkyPodleNazvu[it].orEmpty() }.toSet()
                        jr.trasy.filter { it.linka in li }.flatMap { t -> t.zast.map { jr.zast[it].uzel } }.distinct()
                    },
                )
                val v = vybrany?.let { s.vozy[it] }
                if (v != null) {
                    val konecna = jr.uzelPodleCisla[v.konecna]?.let { jr.uzly[it].nazev }
                    val prijezd = remember(v, s.vozy) {
                        Prijezdy.spocti(jr, moje, v.linka, s.vozy.values, ZonedDateTime.now(ZoneId.of("Europe/Prague")))
                            .flatMap { it.vozy }.firstOrNull { it.vuz.id == v.id }
                    }
                    Card(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp)
                            .clickable { vybrany = null },
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                LinkaZnacka(v.linka, jr)
                                Text("  → ${konecna ?: "?"}", fontWeight = FontWeight.Bold)
                            }
                            Text(textZpozdeni(v.zpozdeni), color = barvaZpozdeni(v.zpozdeni), fontSize = 16.sp)
                            Text(
                                if (prijezd != null) "u zastávky ${u.nazev} za ${prijezd.zaMin} min" +
                                    (prijezd.cas?.let { " (${Prijezdy.hodiny(it)})" } ?: "") + " · ${zastavekText(prijezd.zastavek)}"
                                else "k zastávce ${u.nazev} nejede (jede jinam nebo ji už projel)",
                                fontSize = 14.sp,
                            )
                        }
                    }
                }
            }
        }
    }
    if (pridat) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pridat = false },
            title = { Text("Přidat linku na mapu") },
            text = {
                Column {
                    OutlinedTextField(
                        value = text, onValueChange = { text = it.uppercase().take(4) }, singleLine = true,
                        label = { Text("číslo linky") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    if (text.isNotBlank() && text !in jr.linkyPodleNazvu) Text("Taková linka není.", color = Cervena)
                    Spacer(Modifier.width(1.dp))
                    if (s.mapaLinky.isNotEmpty()) {
                        Text("Odebrat:", fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            s.mapaLinky.forEach { l ->
                                OutlinedButton(onClick = { vm.odeberZMapy(l) }) { Text("$l ✕") }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.pridejNaMapu(text); pridat = false }, enabled = text in jr.linkyPodleNazvu) { Text("Přidat") }
            },
            dismissButton = { TextButton(onClick = { pridat = false }) { Text("Zavřít") } },
        )
    }
}
