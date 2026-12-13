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
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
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
    val u = jr.uzly[uzel]
    LaunchedEffect(mapView) {
        mapView.getMapAsync { map ->
            holder.map = map
            map.uiSettings.isRotateGesturesEnabled = false
            map.uiSettings.isTiltGesturesEnabled = false
            map.uiSettings.isCompassEnabled = false
            map.uiSettings.isLogoEnabled = false
            map.cameraPosition = org.maplibre.android.camera.CameraPosition.Builder()
                .target(LatLng(u.lat, u.lon)).zoom(14.5).build()
            map.setStyle(Style.Builder().fromUri(STYLE_URL)) { style ->
                style.addSource(GeoJsonSource("trasa"))
                style.addSource(GeoJsonSource("zastavky-trasy"))
                style.addSource(GeoJsonSource("zastavka"))
                style.addSource(GeoJsonSource("poloha"))
                style.addSource(GeoJsonSource("vozy"))
                style.addLayer(
                    LineLayer("trasa", "trasa").withProperties(
                        PropertyFactory.lineColor(Modra.toArgb()),
                        PropertyFactory.lineWidth(4f),
                        PropertyFactory.lineOpacity(0.7f),
                        PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                        PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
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
    LaunchedEffect(holder.style, s.vozy, s.smery, zvoleny, s.poloha) {
        val style = holder.style ?: return@LaunchedEffect
        (style.getSource("zastavka") as? GeoJsonSource)?.setGeoJson(Feature.fromGeometry(Point.fromLngLat(u.lon, u.lat)))
        (style.getSource("poloha") as? GeoJsonSource)?.setGeoJson(
            FeatureCollection.fromFeatures(listOfNotNull(s.poloha?.let { Feature.fromGeometry(Point.fromLngLat(it.lon, it.lat)) })),
        )
        val trasa = zvoleny?.let { jr.trasy[it.trasa] }
        if (trasa != null) {
            val body = trasa.zast.map { Point.fromLngLat(jr.zast[it].lon, jr.zast[it].lat) }
            val linka = jr.linky[trasa.linka]
            val f = Feature.fromGeometry(LineString.fromLngLats(body))
            style.getLayer("trasa")?.setProperties(PropertyFactory.lineColor(barvaTypu(linka.typ, linka.nazev).toArgb()))
            (style.getSource("trasa") as? GeoJsonSource)?.setGeoJson(f)
            (style.getSource("zastavky-trasy") as? GeoJsonSource)?.setGeoJson(
                FeatureCollection.fromFeatures(body.map { Feature.fromGeometry(it) }),
            )
        }
        val vozyZvoleneho = zvoleny?.vozy?.map { it.vuz.id }?.toSet() ?: emptySet()
        val vozy = s.vozy.values.filter { it.linka in s.linky }.map { v ->
            val klic = "vuz-${v.linka}-${barvaZpozdeni(v.zpozdeni).toArgb()}"
            if (holder.ikony.add(klic)) style.addImage(klic, ikona(v.linka, barvaZpozdeni(v.zpozdeni).toArgb(), context.resources.displayMetrics.density))
            Feature.fromGeometry(Point.fromLngLat(v.lon, v.lat)).also {
                it.addStringProperty("ikona", klic)
                val muj = v.id in vozyZvoleneho
                it.addNumberProperty("pruhlednost", if (muj) 1.0 else 0.45)
                it.addNumberProperty("poradi", if (muj) 1 else 0)
            }
        }
        (style.getSource("vozy") as? GeoJsonSource)?.setGeoJson(FeatureCollection.fromFeatures(vozy))
    }

    // přiblížit na zastávku + nejbližší přijíždějící vůz: při změně směru, při prvním výskytu vozu a na tlačítko
    val prvniVuz = zvoleny?.vozy?.firstOrNull()?.vuz?.id
    LaunchedEffect(holder.style, zvoleny?.linka, zvoleny?.nastupiste, prvniVuz, vycentruj) {
        val map = holder.map ?: return@LaunchedEffect
        if (holder.style == null) return@LaunchedEffect
        val v = zvoleny?.vozy?.firstOrNull()?.vuz
        if (v == null) {
            map.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(u.lat, u.lon), 15.0), 500)
        } else {
            val b = LatLngBounds.Builder().include(LatLng(u.lat, u.lon)).include(LatLng(v.lat, v.lon)).build()
            map.animateCamera(CameraUpdateFactory.newLatLngBounds(b, 120), 500)
        }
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
