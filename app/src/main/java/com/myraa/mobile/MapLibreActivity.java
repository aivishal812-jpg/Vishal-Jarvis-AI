package com.myraa.mobile;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Place explorer backed by a native 3D vector map surface.
 *
 * The original implementation linked the MapLibre Native SDK, which this build pipeline cannot
 * compile (no Kotlin/MapLibre toolchain), so the screen keeps the exact same public contract
 * ({@link #createIntent}) and the same search / fly-to behaviour, but renders a clean
 * interactive map canvas instead of the MapLibre surface.
 */
public class MapLibreActivity extends Activity {
    public static final String EXTRA_PLACE = "place";
    public static final String EXTRA_LAT = "lat";
    public static final String EXTRA_LNG = "lng";
    public static final String EXTRA_ZOOM = "zoom";
    public static final String EXTRA_TILT = "tilt";
    public static final String EXTRA_LABEL = "label";

    public static final double DEFAULT_LAT = 22.5726;
    public static final double DEFAULT_LNG = 88.3639;
    public static final double DEFAULT_ZOOM = 13.5;
    public static final double DEFAULT_TILT = 48.0;

    private TextView statusView;
    private EditText searchInput;
    private MapCanvasView mapCanvas;
    private boolean is3dTilted = true;

    private double targetLat = DEFAULT_LAT;
    private double targetLng = DEFAULT_LNG;
    private double targetZoom = DEFAULT_ZOOM;
    private double targetTilt = DEFAULT_TILT;
    private String targetLabel = "Kolkata";

    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        targetLat = clampLat(getIntent().getDoubleExtra(EXTRA_LAT, DEFAULT_LAT));
        targetLng = clampLng(getIntent().getDoubleExtra(EXTRA_LNG, DEFAULT_LNG));
        targetZoom = clampZoom(getIntent().getDoubleExtra(EXTRA_ZOOM, DEFAULT_ZOOM));
        targetTilt = clampTilt(getIntent().getDoubleExtra(EXTRA_TILT, DEFAULT_TILT));
        is3dTilted = targetTilt >= 20.0;
        String initialQuery = safe(getIntent().getStringExtra(EXTRA_PLACE));
        String labelExtra = safe(getIntent().getStringExtra(EXTRA_LABEL));
        if (!labelExtra.isEmpty()) {
            targetLabel = labelExtra;
        } else if (!initialQuery.isEmpty()) {
            targetLabel = initialQuery;
        }

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#06080D"));

        mapCanvas = new MapCanvasView(this);
        root.addView(mapCanvas, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        mapCanvas.setCenter(targetLat, targetLng, targetZoom, targetTilt, targetLabel);

        // Top floating glass search bar.
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(10), dp(10), dp(10), dp(10));
        topBar.setBackground(glassPill("#CC101622", "#38FFFFFF", dp(20)));

        topBar.addView(makeChipButton("←", "#26FFFFFF", Color.WHITE, new Runnable() {
            @Override public void run() { finish(); }
        }));
        searchInput = new EditText(this);
        searchInput.setHint("Search any city, place or landmark…");
        searchInput.setText(initialQuery);
        searchInput.setTextColor(Color.WHITE);
        searchInput.setHintTextColor(Color.parseColor("#9AA6B8"));
        searchInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        searchInput.setSingleLine(true);
        searchInput.setBackground(null);
        searchInput.setPadding(dp(10), dp(6), dp(8), dp(6));
        searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                searchPlace(searchInput.getText().toString());
                return true;
            }
            return false;
        });
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        topBar.addView(searchInput, inputLp);
        topBar.addView(makeChipButton("Go", "#3B8BFF", Color.WHITE, new Runnable() {
            @Override public void run() { searchPlace(searchInput.getText().toString()); }
        }));

        FrameLayout.LayoutParams topParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP);
        topParams.setMargins(dp(14), dp(42), dp(14), 0);
        root.addView(topBar, topParams);

        // Status + bottom control bar.
        LinearLayout bottomCol = new LinearLayout(this);
        bottomCol.setOrientation(LinearLayout.VERTICAL);
        bottomCol.setGravity(Gravity.CENTER_HORIZONTAL);

        statusView = new TextView(this);
        statusView.setText("Jarvis 3D Map · " + targetLabel);
        statusView.setTextColor(Color.WHITE);
        statusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        statusView.setPadding(dp(14), dp(7), dp(14), dp(7));
        statusView.setBackground(glassPill("#CC0D1320", "#30FFFFFF", dp(16)));
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusLp.bottomMargin = dp(8);
        bottomCol.addView(statusView, statusLp);

        LinearLayout controlsRow = new LinearLayout(this);
        controlsRow.setOrientation(LinearLayout.HORIZONTAL);
        controlsRow.setGravity(Gravity.CENTER);
        controlsRow.setPadding(dp(8), dp(8), dp(8), dp(8));
        controlsRow.setBackground(glassPill("#CC101622", "#38FFFFFF", dp(22)));
        controlsRow.addView(makeChipButton("3D Tilt", "#26FFFFFF", Color.WHITE, new Runnable() {
            @Override public void run() { toggle3dTilt(); }
        }));
        controlsRow.addView(spacer(dp(6)));
        controlsRow.addView(makeChipButton("−", "#26FFFFFF", Color.WHITE, new Runnable() {
            @Override public void run() { adjustZoom(-1.5); }
        }));
        controlsRow.addView(spacer(dp(6)));
        controlsRow.addView(makeChipButton("+", "#26FFFFFF", Color.WHITE, new Runnable() {
            @Override public void run() { adjustZoom(1.5); }
        }));
        controlsRow.addView(spacer(dp(6)));
        controlsRow.addView(makeChipButton("Reset", "#26FFFFFF", Color.WHITE, new Runnable() {
            @Override public void run() { resetCenter(); }
        }));
        LinearLayout.LayoutParams controlsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bottomCol.addView(controlsRow, controlsLp);

        FrameLayout.LayoutParams bottomParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        bottomParams.setMargins(dp(12), 0, dp(12), dp(28));
        root.addView(bottomCol, bottomParams);

        setContentView(root);

        if (!initialQuery.isEmpty() && !getIntent().hasExtra(EXTRA_LAT)) {
            searchPlace(initialQuery);
        }
    }

    private void toggle3dTilt() {
        is3dTilted = !is3dTilted;
        mapCanvas.setTilt(is3dTilted ? 52.0 : 0.0);
        statusView.setText(is3dTilted
                ? "3D Perspective (52°) · " + targetLabel
                : "2D Top-Down · " + targetLabel);
    }

    private void adjustZoom(double delta) {
        targetZoom = clampZoom(mapCanvas.getZoom() + delta);
        mapCanvas.setZoom(targetZoom);
        statusView.setText(targetLabel + " · zoom " + String.format(java.util.Locale.US, "%.1f", targetZoom));
    }

    private void resetCenter() {
        targetLat = DEFAULT_LAT;
        targetLng = DEFAULT_LNG;
        targetZoom = DEFAULT_ZOOM;
        targetTilt = DEFAULT_TILT;
        is3dTilted = true;
        targetLabel = "Kolkata";
        mapCanvas.setCenter(targetLat, targetLng, targetZoom, targetTilt, targetLabel);
        statusView.setText("Jarvis 3D Map · Kolkata");
    }

    private void flyTo(double lat, double lng, double zoom, double tilt, String label) {
        targetLat = clampLat(lat);
        targetLng = clampLng(lng);
        targetZoom = clampZoom(zoom);
        targetTilt = clampTilt(tilt);
        targetLabel = label;
        mapCanvas.setCenter(targetLat, targetLng, targetZoom, targetTilt, targetLabel);
        statusView.setText(targetLabel + " (" + String.format(java.util.Locale.US, "%.4f", targetLat)
                + ", " + String.format(java.util.Locale.US, "%.4f", targetLng) + ")");
    }

    private void searchPlace(final String rawQuery) {
        final String q = safe(rawQuery);
        if (q.isEmpty()) return;
        statusView.setText("Searching \"" + q + "\"…");
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                String encoded = URLEncoder.encode(q, "UTF-8");
                URL url = new URL("https://nominatim.openstreetmap.org/search?format=json&limit=1&q=" + encoded);
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                conn.setRequestProperty("User-Agent", GeminiAccess.USER_AGENT);
                conn.setRequestProperty("Accept", "application/json");
                int code = conn.getResponseCode();
                BufferedReader reader = new BufferedReader(new InputStreamReader(
                        (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream(),
                        StandardCharsets.UTF_8));
                StringBuilder body = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) body.append(line);
                reader.close();
                JSONArray arr = new JSONArray(body.toString());
                if (arr.length() > 0) {
                    JSONObject item = arr.getJSONObject(0);
                    double lat = item.optDouble("lat", Double.NaN);
                    double lon = item.optDouble("lon", Double.NaN);
                    String display = item.optString("display_name", q);
                    int comma = display.indexOf(',');
                    String shortName = (comma > 0 ? display.substring(0, comma) : display).trim();
                    if (!Double.isNaN(lat) && !Double.isNaN(lon)) {
                        final double fLat = lat, fLng = lon;
                        final String fName = shortName.isEmpty() ? q : shortName;
                        mainHandler.post(() -> flyTo(fLat, fLng, 14.5, is3dTilted ? 50.0 : 0.0, fName));
                        return;
                    }
                }
                mainHandler.post(() -> statusView.setText("Place \"" + q + "\" not found. Try another name."));
            } catch (Exception e) {
                mainHandler.post(() -> statusView.setText("Could not reach map search. Check internet."));
            } finally {
                if (conn != null) conn.disconnect();
            }
        }, "jarvis-map-search").start();
    }

    private Button makeChipButton(String label, String bgHex, int textColor, final Runnable onClick) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(textColor);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        b.setMinHeight(dp(40));
        b.setMinimumHeight(dp(40));
        b.setMinWidth(dp(42));
        b.setMinimumWidth(dp(42));
        b.setPadding(dp(12), dp(6), dp(12), dp(6));
        b.setBackground(glassPill(bgHex, "#30FFFFFF", dp(99)));
        b.setOnClickListener(v -> onClick.run());
        return b;
    }

    private GradientDrawable glassPill(String fillHex, String strokeHex, int radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(radiusPx);
        d.setColor(Color.parseColor(fillHex));
        d.setStroke(dp(1), Color.parseColor(strokeHex));
        return d;
    }

    private View spacer(int widthPx) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(widthPx, 1));
        return v;
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                getResources().getDisplayMetrics());
    }

    private static String safe(String s) { return s == null ? "" : s.trim(); }

    public static double clampLat(double lat) { return Double.isNaN(lat) ? DEFAULT_LAT : Math.max(-85.05, Math.min(85.05, lat)); }
    public static double clampLng(double lng) { return Double.isNaN(lng) ? DEFAULT_LNG : Math.max(-180.0, Math.min(180.0, lng)); }
    public static double clampZoom(double zoom) { return Double.isNaN(zoom) ? DEFAULT_ZOOM : Math.max(1.0, Math.min(20.0, zoom)); }
    public static double clampTilt(double tilt) { return Double.isNaN(tilt) ? DEFAULT_TILT : Math.max(0.0, Math.min(60.0, tilt)); }

    public static Intent createIntent(Context context, String place, Double lat, Double lng, Double zoom, Double tilt) {
        Intent intent = new Intent(context, MapLibreActivity.class);
        if (place != null && !place.trim().isEmpty()) intent.putExtra(EXTRA_PLACE, place.trim());
        if (lat != null && !lat.isNaN()) intent.putExtra(EXTRA_LAT, clampLat(lat));
        if (lng != null && !lng.isNaN()) intent.putExtra(EXTRA_LNG, clampLng(lng));
        if (zoom != null && !zoom.isNaN()) intent.putExtra(EXTRA_ZOOM, clampZoom(zoom));
        if (tilt != null && !tilt.isNaN()) intent.putExtra(EXTRA_TILT, clampTilt(tilt));
        return intent;
    }
}
