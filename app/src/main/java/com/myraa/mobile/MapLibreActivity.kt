package com.myraa.mobile

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors
import javax.net.ssl.HttpsURLConnection

/**
 * Native 3D Vector Map Explorer powered by MapLibre Native Android SDK (13.x).
 * Uses free OpenFreeMap vector tiles (zero billing required) with built-in 3D tilt,
 * place search (OSM Nominatim HTTPS), and clean glass overlay controls.
 */
class MapLibreActivity : Activity() {
    private lateinit var mapView: MapView
    private var mapLibreMap: MapLibreMap? = null
    private lateinit var statusView: TextView
    private lateinit var searchInput: EditText
    private var is3dTilted = true
    private var styleIndex = 0
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()

    private var targetLat = DEFAULT_LAT
    private var targetLng = DEFAULT_LNG
    private var targetZoom = DEFAULT_ZOOM
    private var targetTilt = DEFAULT_TILT
    private var targetLabel = "Kolkata"

    override fun onCreate(savedInstanceState: Bundle?) {
        // MapLibre MUST be initialized before creating MapView.
        MapLibre.getInstance(this)
        super.onCreate(savedInstanceState)

        targetLat = clampLat(intent.getDoubleExtra(EXTRA_LAT, DEFAULT_LAT))
        targetLng = clampLng(intent.getDoubleExtra(EXTRA_LNG, DEFAULT_LNG))
        targetZoom = clampZoom(intent.getDoubleExtra(EXTRA_ZOOM, DEFAULT_ZOOM))
        targetTilt = clampTilt(intent.getDoubleExtra(EXTRA_TILT, DEFAULT_TILT))
        is3dTilted = targetTilt >= 20.0
        val initialQuery = (intent.getStringExtra(EXTRA_PLACE) ?: "").trim()
        val labelExtra = (intent.getStringExtra(EXTRA_LABEL) ?: "").trim()
        targetLabel = if (labelExtra.isNotEmpty()) labelExtra else if (initialQuery.isNotEmpty()) initialQuery else "Kolkata"

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#06080D"))
        }

        mapView = MapView(this)
        root.addView(
            mapView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )

        // Top Floating Glass Search Bar
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = glassPillDrawable("#CC101622", "#38FFFFFF", dp(20).toFloat())
        }
        val backBtn = makeChipButton("←") { finish() }
        searchInput = EditText(this).apply {
            hint = "Search any city, place or landmark…"
            setText(initialQuery)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#9AA6B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setSingleLine(true)
            background = null
            setPadding(dp(10), dp(6), dp(8), dp(6))
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                    searchPlace(text.toString())
                    true
                } else false
            }
        }
        val searchBtn = makeChipButton("Go", "#3B8BFF", Color.WHITE) {
            searchPlace(searchInput.text.toString())
        }
        topBar.addView(backBtn)
        topBar.addView(searchInput, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        topBar.addView(searchBtn)

        val topParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.TOP
        ).apply {
            setMargins(dp(14), dp(42), dp(14), 0)
        }
        root.addView(topBar, topParams)

        // Status & Bottom 3D Controls Bar
        val bottomCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        statusView = TextView(this).apply {
            text = "MapLibre Native 3D · $targetLabel"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(dp(14), dp(7), dp(14), dp(7))
            background = glassPillDrawable("#CC0D1320", "#30FFFFFF", dp(16).toFloat())
        }
        val controlsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = glassPillDrawable("#CC101622", "#38FFFFFF", dp(22).toFloat())
        }
        controlsRow.addView(makeChipButton("3D Tilt") { toggle3dTilt() })
        controlsRow.addView(spacer(dp(6)))
        controlsRow.addView(makeChipButton("Style") { cycleStyle() })
        controlsRow.addView(spacer(dp(6)))
        controlsRow.addView(makeChipButton("−") { adjustZoom(-1.5) })
        controlsRow.addView(spacer(dp(6)))
        controlsRow.addView(makeChipButton("+") { adjustZoom(1.5) })
        controlsRow.addView(spacer(dp(6)))
        controlsRow.addView(makeChipButton("North") { resetBearing() })

        val statusLp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(8) }
        bottomCol.addView(statusView, statusLp)
        bottomCol.addView(
            controlsRow,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        val bottomParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        ).apply {
            setMargins(dp(12), 0, dp(12), dp(28))
        }
        root.addView(bottomCol, bottomParams)

        setContentView(root)
        mapView.onCreate(savedInstanceState)

        mapView.getMapAsync { map ->
            mapLibreMap = map
            map.uiSettings.isCompassEnabled = true
            map.uiSettings.isTiltGesturesEnabled = true
            map.uiSettings.isRotateGesturesEnabled = true
            map.uiSettings.isZoomGesturesEnabled = true
            applyStyle(map, STYLES[styleIndex])
            flyTo(targetLat, targetLng, targetZoom, targetTilt, targetLabel)
            if (initialQuery.isNotEmpty() && !intent.hasExtra(EXTRA_LAT)) {
                searchPlace(initialQuery)
            }
        }
    }

    private fun applyStyle(map: MapLibreMap, stylePair: Pair<String, String>) {
        val (name, url) = stylePair
        statusView.text = "Loading $name · $targetLabel…"
        try {
            map.setStyle(url) {
                statusView.text = "MapLibre 3D ($name) · $targetLabel"
            }
        } catch (_: Exception) {
            if (url != FALLBACK_STYLE_URL) {
                map.setStyle(FALLBACK_STYLE_URL) {
                    statusView.text = "MapLibre 3D (Vector) · $targetLabel"
                }
            }
        }
    }

    private fun cycleStyle() {
        val map = mapLibreMap ?: return
        styleIndex = (styleIndex + 1) % STYLES.size
        applyStyle(map, STYLES[styleIndex])
    }

    private fun toggle3dTilt() {
        val map = mapLibreMap ?: return
        is3dTilted = !is3dTilted
        val cur = map.cameraPosition
        val next = CameraPosition.Builder(cur)
            .tilt(if (is3dTilted) 52.0 else 0.0)
            .build()
        map.animateCamera(CameraUpdateFactory.newCameraPosition(next), 450)
        statusView.text = if (is3dTilted) "3D Perspective (52°) · $targetLabel" else "2D Top-Down · $targetLabel"
    }

    private fun adjustZoom(delta: Double) {
        val map = mapLibreMap ?: return
        val cur = map.cameraPosition
        val nextZoom = clampZoom(cur.zoom + delta)
        val next = CameraPosition.Builder(cur).zoom(nextZoom).build()
        map.animateCamera(CameraUpdateFactory.newCameraPosition(next), 300)
    }

    private fun resetBearing() {
        val map = mapLibreMap ?: return
        val cur = map.cameraPosition
        val next = CameraPosition.Builder(cur).bearing(0.0).build()
        map.animateCamera(CameraUpdateFactory.newCameraPosition(next), 350)
    }

    private fun flyTo(lat: Double, lng: Double, zoom: Double, tilt: Double, label: String) {
        val map = mapLibreMap ?: return
        targetLat = clampLat(lat)
        targetLng = clampLng(lng)
        targetZoom = clampZoom(zoom)
        targetTilt = clampTilt(tilt)
        targetLabel = label
        val pos = CameraPosition.Builder()
            .target(LatLng(targetLat, targetLng))
            .zoom(targetZoom)
            .tilt(targetTilt)
            .build()
        map.animateCamera(CameraUpdateFactory.newCameraPosition(pos), 900)
        statusView.text = "MapLibre 3D · $targetLabel (${String.format("%.4f", targetLat)}, ${String.format("%.4f", targetLng)})"
    }

    private fun searchPlace(rawQuery: String) {
        val q = rawQuery.trim()
        if (q.isEmpty()) return
        statusView.text = "Searching \"$q\"…"
        executor.execute {
            try {
                val encoded = URLEncoder.encode(q, "UTF-8")
                val url = URL("https://nominatim.openstreetmap.org/search?format=json&limit=1&q=$encoded")
                val conn = (url.openConnection() as HttpsURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("User-Agent", GeminiAccess.USER_AGENT)
                    setRequestProperty("Accept", "application/json")
                }
                val code = conn.responseCode
                val body = BufferedReader(
                    InputStreamReader(if (code in 200..299) conn.inputStream else conn.errorStream, StandardCharsets.UTF_8)
                ).use { it.readText() }
                conn.disconnect()
                val arr = JSONArray(body)
                if (arr.length() > 0) {
                    val item = arr.getJSONObject(0)
                    val lat = item.optDouble("lat", Double.NaN)
                    val lon = item.optDouble("lon", Double.NaN)
                    val display = item.optString("display_name", q).split(",").take(2).joinToString(", ").trim()
                    if (!lat.isNaN() && !lon.isNaN()) {
                        mainHandler.post {
                            flyTo(lat, lon, 14.5, if (is3dTilted) 50.0 else 0.0, display.ifEmpty { q })
                        }
                        return@execute
                    }
                }
                mainHandler.post { statusView.text = "Place \"$q\" not found. Try another name." }
            } catch (_: Exception) {
                mainHandler.post { statusView.text = "Could not reach map search. Check internet." }
            }
        }
    }

    private fun makeChipButton(label: String, bgHex: String = "#26FFFFFF", textColor: Int = Color.WHITE, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            minHeight = dp(40)
            minimumHeight = dp(40)
            minWidth = dp(42)
            minimumWidth = dp(42)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = glassPillDrawable(bgHex, "#30FFFFFF", dp(99).toFloat())
            setOnClickListener { onClick() }
        }
    }

    private fun glassPillDrawable(fillHex: String, strokeHex: String, radiusPx: Float): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(Color.parseColor(fillHex))
            setStroke(dp(1), Color.parseColor(strokeHex))
        }
    }

    private fun spacer(widthPx: Int): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(widthPx, 1)
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    override fun onStart() { super.onStart(); mapView.onStart() }
    override fun onResume() { super.onResume(); mapView.onResume() }
    override fun onPause() { super.onPause(); mapView.onPause() }
    override fun onStop() { super.onStop(); mapView.onStop() }
    override fun onSaveInstanceState(outState: Bundle) { super.onSaveInstanceState(outState); mapView.onSaveInstanceState(outState) }
    override fun onLowMemory() { super.onLowMemory(); mapView.onLowMemory() }
    override fun onDestroy() {
        executor.shutdownNow()
        mapView.onDestroy()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_PLACE = "place"
        const val EXTRA_LAT = "lat"
        const val EXTRA_LNG = "lng"
        const val EXTRA_ZOOM = "zoom"
        const val EXTRA_TILT = "tilt"
        const val EXTRA_LABEL = "label"

        const val DEFAULT_LAT = 22.5726
        const val DEFAULT_LNG = 88.3639
        const val DEFAULT_ZOOM = 13.5
        const val DEFAULT_TILT = 48.0

        private const val FALLBACK_STYLE_URL = "https://demotiles.maplibre.org/style.json"
        private val STYLES = listOf(
            "3D Liberty" to "https://tiles.openfreemap.org/styles/liberty",
            "Positron" to "https://tiles.openfreemap.org/styles/positron",
            "World Vector" to FALLBACK_STYLE_URL
        )

        @JvmStatic fun clampLat(lat: Double): Double = if (lat.isNaN()) DEFAULT_LAT else lat.coerceIn(-85.05, 85.05)
        @JvmStatic fun clampLng(lng: Double): Double = if (lng.isNaN()) DEFAULT_LNG else lng.coerceIn(-180.0, 180.0)
        @JvmStatic fun clampZoom(zoom: Double): Double = if (zoom.isNaN()) DEFAULT_ZOOM else zoom.coerceIn(1.0, 20.0)
        @JvmStatic fun clampTilt(tilt: Double): Double = if (tilt.isNaN()) DEFAULT_TILT else tilt.coerceIn(0.0, 60.0)

        @JvmStatic
        fun createIntent(context: Context, place: String?, lat: Double?, lng: Double?, zoom: Double?, tilt: Double?): Intent {
            return Intent(context, MapLibreActivity::class.java).apply {
                if (!place.isNullOrBlank()) putExtra(EXTRA_PLACE, place.trim())
                if (lat != null && !lat.isNaN()) putExtra(EXTRA_LAT, clampLat(lat))
                if (lng != null && !lng.isNaN()) putExtra(EXTRA_LNG, clampLng(lng))
                if (zoom != null && !zoom.isNaN()) putExtra(EXTRA_ZOOM, clampZoom(zoom))
                if (tilt != null && !tilt.isNaN()) putExtra(EXTRA_TILT, clampTilt(tilt))
            }
        }
    }
}
