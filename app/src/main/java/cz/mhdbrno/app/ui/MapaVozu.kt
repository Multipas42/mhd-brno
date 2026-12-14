package cz.mhdbrno.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import cz.mhdbrno.app.data.JizdniRad
import cz.mhdbrno.app.domain.Smer
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

private const val STYLE_URL = "https://tiles.openfreemap.org/styles/positron"

/** Drží mapu a styl mezi rekompozicemi. */
private class MapHolder {
    var map: MapLibreMap? = null
    var style: Style? by mutableStateOf(null)
    val ikony = HashSet<String>()
}

/**
 * Mapa: moje zastávka (červený bod), trasa zvoleného směru, vozy sledovaných linek
 * (číslo linky v kolečku barvy zpoždění; vozy zvoleného směru výrazně, ostatní průhledně) a moje poloha (modrá).
 */
@Composable
fun MapaVozu(s: UiStav, jr: JizdniRad, uzel: Int, zvoleny: Smer?) {
    MapaVozu(
        jr = jr,
        bodLat = jr.uzly[uzel].lat,
        bodLon = jr.uzly[uzel].lon,
        trasa = zvoleny?.trasa,
        vozy = s.vozy.values.filter { it.linka in s.linky },
        zvyraznene = zvoleny?.vozy?.map { it.vuz.id }?.toSet() ?: emptySet(),
        fokus = zvoleny?.vozy?.firstOrNull()?.vuz,
        fokusKlic = Triple(zvoleny?.linka, zvoleny?.nastupiste, zvoleny?.vozy?.firstOrNull()?.vuz?.id),
        poloha = s.poloha,
        sleduj = false,
    )
}

/**
 * Obecná mapa: červený bod (moje zastávka / cíl), trasa, vozy (zvýrazněné plně, ostatní průhledně), moje poloha.
 * [fokus] = vůz, na který se mapa přiblíží (spolu s bodem); [sleduj] = mapa jde za vozem při každém posunu.
 */
@Composable
fun MapaVozu(
    jr: JizdniRad,
    bodLat: Double,
    bodLon: Double,
    trasa: Int?,
    vozy: List<cz.mhdbrno.app.data.Vuz>,
    zvyraznene: Set<Int>,
    fokus: cz.mhdbrno.app.data.Vuz?,
    fokusKlic: Any?,
    poloha: Poloha?,
    sleduj: Boolean,
    /** další vyznačené zastávky (tmavě modré body), např. přestup a výstup */
    dalsiBody: List<Pair<Double, Double>> = emptyList(),
    /** klepnutí na vůz (id vozu) */
    onVuz: ((Int) -> Unit)? = null,
    zoom: Double = 14.5,
    /** zastávky (indexy uzlů) vyznačené body s názvy – na velké mapě zastávky zapnutých linek */
    zastavkyLinek: List<Int> = emptyList(),
) {
    val onVuzAkt = androidx.compose.runtime.rememberUpdatedState(onVuz)
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val holder = remember { MapHolder() }
    var vycentruj by remember { mutableIntStateOf(0) }
    val mapView = remember {
        MapLibre.getInstance(context)
        MapView(context).also { it.onCreate(null) }
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> {}
            }
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStart()
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onResume()
        onDispose {
            lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }
    val u = remember(bodLat, bodLon) { LatLng(bodLat, bodLon) }
    LaunchedEffect(mapView) {
        mapView.getMapAsync { map ->
            holder.map = map
            map.uiSettings.isRotateGesturesEnabled = false
            map.uiSettings.isTiltGesturesEnabled = false
            map.uiSettings.isCompassEnabled = false
            map.uiSettings.isLogoEnabled = false
            map.cameraPosition = org.maplibre.android.camera.CameraPosition.Builder()
                .target(fokus?.let { LatLng(it.lat, it.lon) } ?: u).zoom(if (sleduj) 15.5 else zoom).build()
            map.addOnMapClickListener { bod ->
                val f = onVuzAkt.value ?: return@addOnMapClickListener false
                val pt = map.projection.toScreenLocation(bod)
                val r = 24f * context.resources.displayMetrics.density
                val nalez = map.queryRenderedFeatures(RectF(pt.x - r, pt.y - r, pt.x + r, pt.y + r), "vozy")
                val id = nalez.firstOrNull()?.getNumberProperty("id")?.toInt() ?: return@addOnMapClickListener false
                f(id)
                true
            }
            map.setStyle(Style.Builder().fromUri(STYLE_URL)) { style ->
                style.addSource(GeoJsonSource("trasa"))
                style.addSource(GeoJsonSource("zastavky-trasy"))
                style.addSource(GeoJsonSource("zastavka"))
                style.addSource(GeoJsonSource("poloha"))
                style.addSource(GeoJsonSource("vozy"))
                style.addSource(GeoJsonSource("body"))
                // písmo vzít z vrstvy podkladové mapy (styl má jen svá písma)
                val pismo = style.layers.filterIsInstance<SymbolLayer>()
                    .firstNotNullOfOrNull { l -> l.textFont.value?.takeIf { it.isNotEmpty() } }
                    ?: arrayOf("Noto Sans Regular")
                style.addLayer(
                    SymbolLayer("nazvy", "zastavky-trasy").withProperties(
                        PropertyFactory.textField(Expression.get("nazev")),
                        PropertyFactory.textFont(pismo),
                        PropertyFactory.textSize(11f),
                        PropertyFactory.textOffset(arrayOf(0f, 1.1f)),
                        PropertyFactory.textColor(android.graphics.Color.DKGRAY),
                        PropertyFactory.textHaloColor(android.graphics.Color.WHITE),
                        PropertyFactory.textHaloWidth(1.5f),
                        PropertyFactory.textOptional(true),
                    ).also { it.minZoom = 14.5f },
                )
                style.addLayer(
                    CircleLayer("body", "body").withProperties(
                        PropertyFactory.circleRadius(6f),
                        PropertyFactory.circleColor(android.graphics.Color.rgb(30, 50, 120)),
                        PropertyFactory.circleStrokeColor(android.graphics.Color.WHITE),
                        PropertyFactory.circleStrokeWidth(2f),
                    ),
                )
                style.addLayer(
                    CircleLayer("zastavky-trasy", "zastavky-trasy").withProperties(
                        PropertyFactory.circleRadius(3f),
                        PropertyFactory.circleColor(android.graphics.Color.WHITE),
                        PropertyFactory.circleStrokeColor(android.graphics.Color.DKGRAY),
                        PropertyFactory.circleStrokeWidth(1.5f),
                    ),
                )
                style.addLayer(
                    CircleLayer("zastavka", "zastavka").withProperties(
                        PropertyFactory.circleRadius(8f),
                        PropertyFactory.circleColor(Cervena.toArgb()),
                        PropertyFactory.circleStrokeColor(android.graphics.Color.WHITE),
                        PropertyFactory.circleStrokeWidth(3f),
                    ),
                )
                style.addLayer(
                    CircleLayer("poloha", "poloha").withProperties(
                        PropertyFactory.circleRadius(6f),
                        PropertyFactory.circleColor(Modra.toArgb()),
                        PropertyFactory.circleStrokeColor(android.graphics.Color.WHITE),
                        PropertyFactory.circleStrokeWidth(2f),
                    ),
                )
                style.addLayer(
                    SymbolLayer("vozy", "vozy").withProperties(
                        PropertyFactory.iconImage(Expression.get("ikona")),
                        PropertyFactory.iconOpacity(Expression.get("pruhlednost")),
                        PropertyFactory.iconAllowOverlap(true),
                        PropertyFactory.iconIgnorePlacement(true),
                        PropertyFactory.symbolSortKey(Expression.get("poradi")),
                    ),
                )
                holder.style = style
            }
        }
    }

    // data do mapy (při každé změně poloh vozů, cca co 2 s)
    LaunchedEffect(holder.style, zastavkyLinek) {
        val style = holder.style ?: return@LaunchedEffect
        if (zastavkyLinek.isEmpty()) return@LaunchedEffect
        (style.getSource("zastavky-trasy") as? GeoJsonSource)?.setGeoJson(
            FeatureCollection.fromFeatures(
                zastavkyLinek.map { i ->
                    val x = jr.uzly[i]
                    Feature.fromGeometry(Point.fromLngLat(x.lon, x.lat)).also { it.addStringProperty("nazev", x.nazev) }
                },
            ),
        )
    }
    LaunchedEffect(holder.style, vozy, trasa, zvyraznene, poloha, u, dalsiBody) {
        val style = holder.style ?: return@LaunchedEffect
        (style.getSource("body") as? GeoJsonSource)?.setGeoJson(
            FeatureCollection.fromFeatures(dalsiBody.map { (la, lo) -> Feature.fromGeometry(Point.fromLngLat(lo, la)) }),
        )
        (style.getSource("zastavka") as? GeoJsonSource)?.setGeoJson(Feature.fromGeometry(Point.fromLngLat(u.longitude, u.latitude)))
        (style.getSource("poloha") as? GeoJsonSource)?.setGeoJson(
            FeatureCollection.fromFeatures(listOfNotNull(poloha?.let { Feature.fromGeometry(Point.fromLngLat(it.lon, it.lat)) })),
        )
        val t = trasa?.let { jr.trasy[it] }
        if (t != null) {
            val body = t.zast.map { Point.fromLngLat(jr.zast[it].lon, jr.zast[it].lat) }
            (style.getSource("zastavky-trasy") as? GeoJsonSource)?.setGeoJson(
                FeatureCollection.fromFeatures(body.map { Feature.fromGeometry(it) }),
            )
        }
        val vozyZvoleneho = zvyraznene
        val prvky = vozy.map { v ->
            val klic = "vuz-${v.linka}-${barvaZpozdeni(v.zpozdeni).toArgb()}"
            if (holder.ikony.add(klic)) style.addImage(klic, ikona(v.linka, barvaZpozdeni(v.zpozdeni).toArgb(), context.resources.displayMetrics.density))
            Feature.fromGeometry(Point.fromLngLat(v.lon, v.lat)).also {
                it.addStringProperty("ikona", klic)
                val muj = v.id in vozyZvoleneho
                it.addNumberProperty("pruhlednost", if (muj) 1.0 else 0.45)
                it.addNumberProperty("poradi", if (muj) 1 else 0)
                it.addNumberProperty("id", v.id)
            }
        }
        (style.getSource("vozy") as? GeoJsonSource)?.setGeoJson(FeatureCollection.fromFeatures(prvky))
    }

    // přiblížit na zastávku + nejbližší přijíždějící vůz: při změně směru, při prvním výskytu vozu a na tlačítko
    LaunchedEffect(holder.style, fokusKlic, vycentruj) {
        val map = holder.map ?: return@LaunchedEffect
        if (holder.style == null) return@LaunchedEffect
        val v = fokus
        if (v == null) {
            map.animateCamera(CameraUpdateFactory.newLatLngZoom(u, zoom), 500)
        } else if (sleduj) {
            map.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(v.lat, v.lon), 15.5), 500)
        } else {
            val b = LatLngBounds.Builder().include(u).include(LatLng(v.lat, v.lon)).build()
            map.animateCamera(CameraUpdateFactory.newLatLngBounds(b, 120), 500)
        }
    }

    // při jízdě jde mapa za vozem (zoom nechá, jak si ho uživatel nastavil)
    LaunchedEffect(holder.style, fokus?.lat, fokus?.lon) {
        val map = holder.map ?: return@LaunchedEffect
        val v = fokus ?: return@LaunchedEffect
        if (sleduj && holder.style != null) map.animateCamera(CameraUpdateFactory.newLatLng(LatLng(v.lat, v.lon)), 800)
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
        SmallFloatingActionButton(
            onClick = { vycentruj++ },
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
        ) { Text("⌖") }
    }
}

/** Kolečko s číslem linky v barvě zpoždění. */
private fun ikona(text: String, barva: Int, hustota: Float): Bitmap {
    val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 13f * hustota
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    val vyska = 26f * hustota
    val sirka = maxOf(vyska, txt.measureText(text) + 12f * hustota)
    val bmp = Bitmap.createBitmap(sirka.toInt() + 4, vyska.toInt() + 4, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val r = RectF(2f, 2f, sirka + 2f, vyska + 2f)
    c.drawRoundRect(r, vyska / 2, vyska / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = barva })
    c.drawRoundRect(r, vyska / 2, vyska / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 2f * hustota
    })
    c.drawText(text, r.centerX(), r.centerY() - (txt.descent() + txt.ascent()) / 2, txt)
    return bmp
}
