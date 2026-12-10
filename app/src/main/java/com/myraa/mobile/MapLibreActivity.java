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
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * 3D Vector Map Explorer powered by MapLibre GL JS inside a WebView.
 * Uses free OpenFreeMap vector tiles (zero billing required) with built-in 3D
 * tilt, place search (OSM Nominatim HTTPS), and clean glass overlay controls.
 * If the MapLibre CDN is unreachable, the map gracefully falls back to the
 * OpenStreetMap embed view.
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

  private static final String[] STYLE_NAMES = { "3D Liberty", "Positron", "World Vector" };

  private WebView webView;
  private TextView statusView;
  private EditText searchInput;
  private boolean is3dTilted = true;
  private int styleIndex = 0;
  private final Handler mainHandler = new Handler(Looper.getMainLooper());
  private final ExecutorService executor = Executors.newSingleThreadExecutor();

  private double targetLat = DEFAULT_LAT;
  private double targetLng = DEFAULT_LNG;
  private double targetZoom = DEFAULT_ZOOM;
  private double targetTilt = DEFAULT_TILT;
  private String targetLabel = "Kolkata";
  private String initialQuery = "";
  private boolean hasLatExtra = false;

  public static double clampLat(double lat) {
    return Double.isNaN(lat) ? DEFAULT_LAT : Math.max(-85.05, Math.min(85.05, lat));
  }

  public static double clampLng(double lng) {
    return Double.isNaN(lng) ? DEFAULT_LNG : Math.max(-180.0, Math.min(180.0, lng));
  }

  public static double clampZoom(double zoom) {
    return Double.isNaN(zoom) ? DEFAULT_ZOOM : Math.max(1.0, Math.min(20.0, zoom));
  }

  public static double clampTilt(double tilt) {
    return Double.isNaN(tilt) ? DEFAULT_TILT : Math.max(0.0, Math.min(60.0, tilt));
  }

  public static Intent createIntent(Context context, String place, Double lat, Double lng, Double zoom, Double tilt) {
    Intent intent = new Intent(context, MapLibreActivity.class);
    if (place != null && !place.trim().isEmpty()) intent.putExtra(EXTRA_PLACE, place.trim());
    if (lat != null && !Double.isNaN(lat)) intent.putExtra(EXTRA_LAT, clampLat(lat));
    if (lng != null && !Double.isNaN(lng)) intent.putExtra(EXTRA_LNG, clampLng(lng));
    if (zoom != null && !Double.isNaN(zoom)) intent.putExtra(EXTRA_ZOOM, clampZoom(zoom));
    if (tilt != null && !Double.isNaN(tilt)) intent.putExtra(EXTRA_TILT, clampTilt(tilt));
    return intent;
  }

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);

    Intent incoming = getIntent();
    targetLat = clampLat(incoming.getDoubleExtra(EXTRA_LAT, DEFAULT_LAT));
    targetLng = clampLng(incoming.getDoubleExtra(EXTRA_LNG, DEFAULT_LNG));
    targetZoom = clampZoom(incoming.getDoubleExtra(EXTRA_ZOOM, DEFAULT_ZOOM));
    targetTilt = clampTilt(incoming.getDoubleExtra(EXTRA_TILT, DEFAULT_TILT));
    hasLatExtra = incoming.hasExtra(EXTRA_LAT);
    is3dTilted = targetTilt >= 20.0;
    String placeExtra = incoming.getStringExtra(EXTRA_PLACE);
    initialQuery = placeExtra == null ? "" : placeExtra.trim();
    String labelExtra = incoming.getStringExtra(EXTRA_LABEL);
    String label = labelExtra == null ? "" : labelExtra.trim();
    targetLabel = !label.isEmpty() ? label : (!initialQuery.isEmpty() ? initialQuery : "Kolkata");

    FrameLayout root = new FrameLayout(this);
    root.setBackgroundColor(Color.parseColor("#06080D"));

    webView = new WebView(this);
    webView.getSettings().setJavaScriptEnabled(true);
    webView.getSettings().setDomStorageEnabled(true);
    webView.setWebViewClient(new WebViewClient() {
      @Override
      public void onPageFinished(WebView view, String url) {
        super.onPageFinished(view, url);
        view.evaluateJavascript(
            "initMap(" + fmt(targetLat) + "," + fmt(targetLng) + "," + fmt(targetZoom) + "," + fmt(targetTilt) + ");",
            null);
        if (!initialQuery.isEmpty() && !hasLatExtra) {
          searchPlace(initialQuery);
        }
      }
    });
    root.addView(webView, new FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

    // Top floating glass search bar.
    LinearLayout topBar = new LinearLayout(this);
    topBar.setOrientation(LinearLayout.HORIZONTAL);
    topBar.setGravity(Gravity.CENTER_VERTICAL);
    topBar.setPadding(dp(10), dp(10), dp(10), dp(10));
    topBar.setBackground(glassPillDrawable("#CC101622", "#38FFFFFF", dp(20)));
    Button backBtn = makeChipButton("←", "#26FFFFFF", Color.WHITE, () -> finish());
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
    Button searchBtn = makeChipButton("Go", "#3B8BFF", Color.WHITE,
        () -> searchPlace(searchInput.getText().toString()));
    topBar.addView(backBtn);
    topBar.addView(searchInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    topBar.addView(searchBtn);

    FrameLayout.LayoutParams topParams = new FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP);
    topParams.setMargins(dp(14), dp(42), dp(14), 0);
    root.addView(topBar, topParams);

    // Status & bottom 3D controls bar.
    LinearLayout bottomCol = new LinearLayout(this);
    bottomCol.setOrientation(LinearLayout.VERTICAL);
    bottomCol.setGravity(Gravity.CENTER_HORIZONTAL);
    statusView = new TextView(this);
    statusView.setText("MapLibre 3D · " + targetLabel);
    statusView.setTextColor(Color.WHITE);
    statusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
    statusView.setPadding(dp(14), dp(7), dp(14), dp(7));
    statusView.setBackground(glassPillDrawable("#CC0D1320", "#30FFFFFF", dp(16)));

    LinearLayout controlsRow = new LinearLayout(this);
    controlsRow.setOrientation(LinearLayout.HORIZONTAL);
    controlsRow.setGravity(Gravity.CENTER);
    controlsRow.setPadding(dp(8), dp(8), dp(8), dp(8));
    controlsRow.setBackground(glassPillDrawable("#CC101622", "#38FFFFFF", dp(22)));
    controlsRow.addView(makeChipButton("3D Tilt", "#26FFFFFF", Color.WHITE, this::toggle3dTilt));
    controlsRow.addView(spacer(dp(6)));
    controlsRow.addView(makeChipButton("Style", "#26FFFFFF", Color.WHITE, this::cycleStyle));
    controlsRow.addView(spacer(dp(6)));
    controlsRow.addView(makeChipButton("−", "#26FFFFFF", Color.WHITE, () -> adjustZoom(-1.5)));
    controlsRow.addView(spacer(dp(6)));
    controlsRow.addView(makeChipButton("+", "#26FFFFFF", Color.WHITE, () -> adjustZoom(1.5)));
    controlsRow.addView(spacer(dp(6)));
    controlsRow.addView(makeChipButton("North", "#26FFFFFF", Color.WHITE, this::resetBearing));

    LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    statusLp.bottomMargin = dp(8);
    bottomCol.addView(statusView, statusLp);
    bottomCol.addView(controlsRow, new LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    FrameLayout.LayoutParams bottomParams = new FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
    bottomParams.setMargins(dp(12), 0, dp(12), dp(28));
    root.addView(bottomCol, bottomParams);

    setContentView(root);
    webView.loadDataWithBaseURL(
        "https://appassets.androidplatform.net/assets/", buildMapHtml(), "text/html", "UTF-8", null);
  }

  private void cycleStyle() {
    styleIndex = (styleIndex + 1) % STYLE_NAMES.length;
    if (webView != null) {
      webView.evaluateJavascript("JarvisMap.cycleStyle();", null);
    }
    statusView.setText("MapLibre 3D (" + STYLE_NAMES[styleIndex] + ") · " + targetLabel);
  }

  private void toggle3dTilt() {
    is3dTilted = !is3dTilted;
    double pitch = is3dTilted ? 52.0 : 0.0;
    targetTilt = pitch;
    if (webView != null) {
      webView.evaluateJavascript("JarvisMap.setPitch(" + fmt(pitch) + ");", null);
    }
    statusView.setText(is3dTilted ? "3D Perspective (52°) · " + targetLabel : "2D Top-Down · " + targetLabel);
  }

  private void adjustZoom(double delta) {
    targetZoom = clampZoom(targetZoom + delta);
    if (webView != null) {
      webView.evaluateJavascript("JarvisMap.setZoom(" + fmt(targetZoom) + ");", null);
    }
  }

  private void resetBearing() {
    if (webView != null) {
      webView.evaluateJavascript("JarvisMap.setBearing(0);", null);
    }
  }

  private void flyTo(double lat, double lng, double zoom, double tilt, String label) {
    targetLat = clampLat(lat);
    targetLng = clampLng(lng);
    targetZoom = clampZoom(zoom);
    targetTilt = clampTilt(tilt);
    targetLabel = label;
    if (webView != null) {
      webView.evaluateJavascript(
          "JarvisMap.flyTo(" + fmt(targetLat) + "," + fmt(targetLng) + "," + fmt(targetZoom) + "," + fmt(targetTilt) + ");",
          null);
    }
    statusView.setText("MapLibre 3D · " + targetLabel
        + " (" + String.format(Locale.US, "%.4f", targetLat) + ", " + String.format(Locale.US, "%.4f", targetLng) + ")");
  }

  private void searchPlace(String rawQuery) {
    final String q = rawQuery == null ? "" : rawQuery.trim();
    if (q.isEmpty()) return;
    statusView.setText("Searching \"" + q + "\"…");
    executor.execute(() -> {
      try {
        String encoded = URLEncoder.encode(q, "UTF-8");
        URL url = new URL("https://nominatim.openstreetmap.org/search?format=json&limit=1&q=" + encoded);
        HttpsURLConnection conn = (HttpsURLConnection) url.openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(8000);
        conn.setRequestProperty("User-Agent", GeminiAccess.USER_AGENT);
        conn.setRequestProperty("Accept", "application/json");
        int code = conn.getResponseCode();
        InputStream in = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
        StringBuilder sb = new StringBuilder();
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        String line;
        while ((line = reader.readLine()) != null) {
          sb.append(line);
        }
        reader.close();
        conn.disconnect();
        JSONArray arr = new JSONArray(sb.toString());
        if (arr.length() > 0) {
          JSONObject item = arr.optJSONObject(0);
          if (item != null) {
            double lat = item.optDouble("lat", Double.NaN);
            double lon = item.optDouble("lon", Double.NaN);
            String display = item.optString("display_name", q);
            String[] parts = display.split(",");
            String shortLabel = parts.length >= 2 ? (parts[0].trim() + ", " + parts[1].trim()) : display.trim();
            if (!Double.isNaN(lat) && !Double.isNaN(lon)) {
              final double fLat = lat;
              final double fLon = lon;
              final String fLabel = shortLabel.isEmpty() ? q : shortLabel;
              mainHandler.post(() -> flyTo(fLat, fLon, 14.5, is3dTilted ? 50.0 : 0.0, fLabel));
              return;
            }
          }
        }
        mainHandler.post(() -> statusView.setText("Place \"" + q + "\" not found. Try another name."));
      } catch (Exception e) {
        mainHandler.post(() -> statusView.setText("Could not reach map search. Check internet."));
      }
    });
  }

  private Button makeChipButton(String label, String bgHex, int textColor, Runnable onClick) {
    Button button = new Button(this);
    button.setText(label);
    button.setAllCaps(false);
    button.setTextColor(textColor);
    button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
    button.setMinHeight(dp(40));
    button.setMinimumHeight(dp(40));
    button.setMinWidth(dp(42));
    button.setMinimumWidth(dp(42));
    button.setPadding(dp(12), dp(6), dp(12), dp(6));
    button.setBackground(glassPillDrawable(bgHex, "#30FFFFFF", dp(99)));
    button.setOnClickListener(v -> onClick.run());
    return button;
  }

  private GradientDrawable glassPillDrawable(String fillHex, String strokeHex, int radiusPx) {
    GradientDrawable drawable = new GradientDrawable();
    drawable.setShape(GradientDrawable.RECTANGLE);
    drawable.setCornerRadius(radiusPx);
    drawable.setColor(Color.parseColor(fillHex));
    drawable.setStroke(dp(1), Color.parseColor(strokeHex));
    return drawable;
  }

  private View spacer(int widthPx) {
    View view = new View(this);
    view.setLayoutParams(new LinearLayout.LayoutParams(widthPx, 1));
    return view;
  }

  private int dp(int value) {
    return (int) TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
  }

  private static String fmt(double value) {
    return String.format(Locale.US, "%.6f", value);
  }

  private static String buildMapHtml() {
    StringBuilder sb = new StringBuilder();
    sb.append("<!DOCTYPE html><html><head>");
    sb.append("<meta name='viewport' content='width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no'>");
    sb.append("<link rel='stylesheet' href='https://cdn.jsdelivr.net/npm/maplibre-gl@4/dist/maplibre-gl.css'>");
    sb.append("<style>html,body{margin:0;padding:0;height:100%;background:#06080D;overflow:hidden}#map{position:absolute;inset:0}</style>");
    sb.append("</head><body><div id='map'></div>");
    sb.append("<script src='https://cdn.jsdelivr.net/npm/maplibre-gl@4/dist/maplibre-gl.js'></script>");
    sb.append("<script>");
    sb.append("var map=null;");
    sb.append("var STYLES=['https://tiles.openfreemap.org/styles/liberty','https://tiles.openfreemap.org/styles/positron','https://demotiles.maplibre.org/style.json'];");
    sb.append("var styleIndex=0;");
    sb.append("var curLat=22.5726,curLng=88.3639,curZoom=13.5,curPitch=48.0;");
    sb.append("function osmFallback(){");
    sb.append("var span=360/Math.pow(2,curZoom)*2;if(span<0.002)span=0.002;if(span>60)span=60;");
    sb.append("var bbox=(curLng-span)+','+(curLat-span)+','+(curLng+span)+','+(curLat+span);");
    sb.append("var f=document.createElement('iframe');");
    sb.append("f.style.cssText='position:absolute;inset:0;width:100%;height:100%;border:0';");
    sb.append("f.src='https://www.openstreetmap.org/export/embed.html?bbox='+bbox+'&layer=mapnik&marker='+curLat+','+curLng;");
    sb.append("document.body.innerHTML='';document.body.appendChild(f);}");
    sb.append("function initMap(lat,lng,zoom,pitch){curLat=lat;curLng=lng;curZoom=zoom;curPitch=pitch;");
    sb.append("if(typeof maplibregl==='undefined'){osmFallback();return;}");
    sb.append("map=new maplibregl.Map({container:'map',style:STYLES[styleIndex],center:[lng,lat],zoom:zoom,pitch:pitch,bearing:0,antialias:true});");
    sb.append("map.addControl(new maplibregl.NavigationControl({showCompass:true,showZoom:false}),'bottom-right');}");
    sb.append("window.JarvisMap={");
    sb.append("flyTo:function(lat,lng,zoom,pitch){curLat=lat;curLng=lng;curZoom=zoom;curPitch=pitch;if(map){map.flyTo({center:[lng,lat],zoom:zoom,pitch:pitch,duration:900});}else{osmFallback();}},");
    sb.append("setZoom:function(z){curZoom=z;if(map){map.setZoom(z);}else{osmFallback();}},");
    sb.append("setPitch:function(p){curPitch=p;if(map){map.setPitch(p);}else{osmFallback();}},");
    sb.append("setBearing:function(b){if(map){map.setBearing(b);}},");
    sb.append("cycleStyle:function(){styleIndex=(styleIndex+1)%STYLES.length;if(map){map.setStyle(STYLES[styleIndex]);}return styleIndex;}};");
    sb.append("</script></body></html>");
    return sb.toString();
  }

  @Override
  protected void onPause() {
    super.onPause();
    if (webView != null) webView.onPause();
  }

  @Override
  protected void onResume() {
    super.onResume();
    if (webView != null) webView.onResume();
  }

  @Override
  protected void onDestroy() {
    executor.shutdownNow();
    if (webView != null) webView.destroy();
    super.onDestroy();
  }
}
