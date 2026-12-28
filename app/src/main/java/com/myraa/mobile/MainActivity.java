package com.myraa.mobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.IntentFilter;
import android.os.Build;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.provider.MediaStore;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.Manifest;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Base64;
import android.webkit.*;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.TextView;
import org.json.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import javax.net.ssl.HttpsURLConnection;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Standalone native lifecycle, credentials, networking and platform voice.
 *  Only bundled content gets the JS bridge; the avatar is the existing PMX runtime. */
public class MainActivity extends Activity {
  private static final String ORIGIN = "https://appassets.androidplatform.net";
  private static final int MICROPHONE_REQUEST = 77;
  private final Handler mainHandler = new Handler(Looper.getMainLooper());
  private final ExecutorService liveNetwork = Executors.newSingleThreadExecutor();
  private final AtomicInteger liveGeneration = new AtomicInteger();
  private volatile HttpsURLConnection liveConnection;
  private SpeechRecognizer liveRecognizer;
  private String liveRecognizerId = "";
  private int liveRecognizerGen = -1;
  private static final long AUDIO_SETTLE_DELAY_MS = 420L;
  private Runnable pendingNativeListenTask;
  private int nativeRecErrors;
  private int nativeRapidEmptyErrors;
  private String nativeSpeechLang;
  private boolean nativeListeningUiSynced;
  private boolean nativeSpeechStarted;
  private long nativeListenStartedAt;
  private volatile boolean nativeLiveActive;
  private volatile boolean nativeLiveThinking;
  private volatile boolean nativeVadMode;
  private volatile boolean nativeVadSpeechActive;
  private int nativeVadSpeechFrames;
  private int nativeVadSilenceFrames;
  private volatile long nativeVadBargeInHoldUntil;
  private final ArrayDeque<byte[]> nativeVadPreRoll = new ArrayDeque<>();
  private final ByteArrayOutputStream nativeVadUtterance = new ByteArrayOutputStream();
  private Runnable ttsWatchdogTask;
  private volatile long ttsBargeInStartedAt;
  private volatile int ttsBargeInFrames;
  private volatile boolean ttsBargeInTriggered;
  private String pendingLiveId;
  private boolean pendingLiveNative;
  private String currentLiveId;
  private AudioCaptureEngine audioCapture;
  private volatile boolean audioEmitBusy;
  private final Object pendingAudioLock = new Object();
  private final ArrayDeque<byte[]> pendingAudioQueue = new ArrayDeque<>();
  private boolean pendingAudioSpeech;
  private static final int PERMISSION_REQUEST = 90;
  private static final int TASK_NOTIFICATION_REQUEST = 92;
  private static final int EXPORT_TRANSCRIPT_REQUEST = 93;
  private static final int PICK_IMAGE_REQUEST = 95;
  private static final int CAPTURE_IMAGE_REQUEST = 96;
  private static final int PICK_FILE_REQUEST = 105;
  private static final int CAMERA_FOR_PHOTO_REQUEST = 97;
  private static final int EXPORT_HTML_REQUEST = 98;
  private static final int EXPORT_ZIP_REQUEST = 99;
  private static final int WEB_FILE_CHOOSER_REQUEST = 100;
  private static final int EXPORT_PNG_REQUEST = 101;
  private static final int EXPORT_VIDEO_REQUEST = 102;
  private volatile int maxDisplayRefreshHz = 60;
  private boolean pendingAutoVoice;
  private boolean shownOverLock;
  private boolean lastAccessibility = false;
  private static final int MAX_TOOL_ROUNDS = 4;
  private static final int MAX_CALLS_PER_ROUND = 4;
  private static final int MAX_HISTORY_TURNS = 40;
  private final Map<String, ActionWaiter> actionWaiters = new ConcurrentHashMap<>();
  private MobileActions mobileActions;
  private Runnable pendingUiAction;
  private volatile String canvasPreviewToken = "";
  private volatile String canvasPreviewHtml = "";
  private volatile String canvasPythonToken = "";
  private volatile String canvasPythonHtml = "";
  private volatile String pendingExportHtml = "";
  private volatile String pendingExportTitle = "";
  private ValueCallback<Uri[]> pendingFileChooserCallback;
  /** WebView getUserMedia request held while Android runtime permission is asked. */
  private PermissionRequest pendingWebPermission;
  private volatile byte[] pendingExportPng;
  private volatile String pendingExportPngName = "jarvis-3d-render.png";
  private volatile byte[] pendingExportVideo;
  private volatile String pendingExportVideoName = "jarvis-360-render.webm";
  private boolean allowBackgroundLive;
  private volatile boolean livePaused;
  private boolean stopLiveRegistered;
  private Object liveBackCallback;
  private final BroadcastReceiver stopLiveReceiver = new BroadcastReceiver() {
    @Override public void onReceive(Context context, Intent intent) {
      String action = intent == null ? "" : String.valueOf(intent.getAction());
      if (LiveVoiceService.PAUSE.equals(action)) {
        boolean pause = intent.hasExtra("paused") ? intent.getBooleanExtra("paused", false) : !livePaused;
        setLivePaused(pause);
        return;
      }
      cancelLive();
      safeEvalJs("window.dispatchEvent(new Event('myraa:stop-live'))");
    }
  };
  private WebView web;
  private FrameLayout rootContainer;
  private SharedPreferences prefs;
  private TextToSpeech tts;
  private volatile boolean ttsReady;
  private volatile boolean foreground;
  private volatile HttpsURLConnection activeConnection;
  private final ExecutorService network = Executors.newSingleThreadExecutor();
  private final ExecutorService codingExecutor = Executors.newCachedThreadPool();
  private final AtomicInteger codingGeneration = new AtomicInteger();
  private final Object codingLock = new Object();
  private volatile boolean codingActive;
  private volatile String codingJobId = "";
  private volatile String codingJobTitle = "";
  private volatile String codingJobStage = "";
  private volatile int codingJobLines = 0;
  private volatile HttpsURLConnection codingConnection;
  private final ExecutorService settingsNetwork = Executors.newSingleThreadExecutor();
  private final AtomicInteger settingsGeneration = new AtomicInteger();
  private final Object settingsLock = new Object();
  private volatile HttpsURLConnection settingsConnection;
  private GeminiAccess gemini = new GeminiAccess();
  private final AtomicInteger generation = new AtomicInteger();
  private final Object chatLock = new Object();
  private boolean busy;
  private volatile String activeTaskId;
  private final AiTaskEvents.Listener taskListener = event -> {
    String type = event.optString("type");
    if ("task-state".equals(type)) emit(json("type", "state", "state", state()));
    else {
      emit(event);
      if ("reply".equals(type) && prefs != null && prefs.getBoolean("spokenReplies", false) && foreground) speakText(event.optString("text"));
    }
  };
  private int rendererFailures;
  private boolean safeGraphics;
  private String personality;
  private ProactiveMonitor proactiveMonitor;

  @Override public void onCreate(Bundle saved) {
    super.onCreate(saved);
    if (Build.VERSION.SDK_INT >= 31) {
      try { getSplashScreen().setOnExitAnimationListener(splashView -> splashView.remove()); } catch (RuntimeException ignored) {}
    }
    prefs = getSharedPreferences("myraa.mobile.v1", MODE_PRIVATE);
    // Gemini-only migration: drop obsolete provider slots/tokens/models,
    // keep the Gemini key, notes, memory and other settings.
    JarvisPrefs.normalizeGeminiOnly(this);
    AiAgent.codingLauncher = new AiAgent.CodingLauncher() {
      @Override public String start(String title, String spec, String draft, String mode) {
        return launchBackgroundCoding(title, spec, draft, mode);
      }
      @Override public String activeStatus() {
        if (!codingActive) return "";
        return "Currently live-coding \"" + codingJobTitle + "\" (stage: " + codingJobStage + ", " + codingJobLines + " lines streamed).";
      }
    };
    AiTaskEvents.attach(taskListener);
    AiTaskCoordinator.recover(this);
    getWindow().setStatusBarColor(Color.parseColor("#191919"));
    getWindow().setNavigationBarColor(Color.parseColor("#191919"));
    enableHighRefreshRate();
    setVolumeControlStream(AudioManager.STREAM_MUSIC);
    try { personality = new String(readLimited(getAssets().open("personality.txt"), 16000), StandardCharsets.UTF_8); }
    catch (Exception ignored) { personality = "You are Vishal Jarvis, created by Vishal. Default to clear English unless the user selected another language. Be honest about your capabilities."; }
    tts = new TextToSpeech(this, status -> {
      ttsReady = status == TextToSpeech.SUCCESS;
      if (ttsReady) {
        try {
          tts.setAudioAttributes(new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build());
          tts.setSpeechRate(1.12f);
        } catch (RuntimeException ignored) {}
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
        @Override public void onStart(String id) { AiTaskEvents.speaking = true; emit(json("type", "speech", "active", true)); }
        @Override public void onDone(String id) {
          cancelTtsWatchdog();
          AiTaskEvents.speaking = false;
          emit(json("type", "speech", "active", false));
          if ("myraa-live-voice".equals(id) && nativeLiveActive && currentLiveId != null && !livePaused) {
            final String activeId = currentLiveId;
            final int gen = liveGeneration.get();
            mainHandler.post(() -> {
              if (ttsBargeInTriggered) return;
              if (nativeVadMode) {
                nativeVadBargeInHoldUntil = System.currentTimeMillis() + 360L;
                resetNativeVadBuffer();
                if (nativeLiveActive && !livePaused && activeId.equals(currentLiveId) && liveGeneration.get() == gen && !nativeLiveThinking) {
                  listenNativeVoice(activeId, gen);
                }
                return;
              }
              if (audioCapture != null && audioCapture.isRunning()) audioCapture.stop();
              mainHandler.postDelayed(() -> {
                if (nativeLiveActive && !livePaused && !ttsBargeInTriggered && activeId.equals(currentLiveId) && liveGeneration.get() == gen && !nativeLiveThinking) {
                  listenNativeVoice(activeId, gen);
                }
              }, AUDIO_SETTLE_DELAY_MS);
            });
          }
        }
        @Override public void onError(String id) {
          cancelTtsWatchdog();
          AiTaskEvents.speaking = false;
          emit(json("type", "speech", "active", false));
          if ("myraa-live-voice".equals(id) && nativeLiveActive && currentLiveId != null && !livePaused) {
            final String activeId = currentLiveId;
            final int gen = liveGeneration.get();
            mainHandler.post(() -> {
              if (ttsBargeInTriggered) return;
              if (nativeVadMode) {
                nativeVadBargeInHoldUntil = System.currentTimeMillis() + 360L;
                resetNativeVadBuffer();
                if (nativeLiveActive && !livePaused && activeId.equals(currentLiveId) && liveGeneration.get() == gen && !nativeLiveThinking) {
                  listenNativeVoice(activeId, gen);
                }
                return;
              }
              if (audioCapture != null && audioCapture.isRunning()) audioCapture.stop();
              mainHandler.postDelayed(() -> {
                if (nativeLiveActive && !livePaused && !ttsBargeInTriggered && activeId.equals(currentLiveId) && liveGeneration.get() == gen && !nativeLiveThinking) {
                  listenNativeVoice(activeId, gen);
                }
              }, AUDIO_SETTLE_DELAY_MS);
            });
          } else {
            error("tts", "The installed speech engine could not speak. Text remains available.", null);
          }
        }
      });
      }
    });
    mobileActions=new MobileActions(this,(id,result)->{
      JSONObject localWifiReveal=null;
      if(result!=null&&"wifi_revealed".equals(result.optString("status",""))&&result.optJSONObject("data")!=null){
        JSONObject rawReveal=result.optJSONObject("data");
        try{
          localWifiReveal=new JSONObject(rawReveal.toString());
          // CRITICAL SECURITY: strip plaintext Wi-Fi password & QR secret before returning tool result to any cloud LLM
          rawReveal.remove("password");
          rawReveal.remove("qrString");
        }catch(Exception ignored){}
      }
      JSONObject localCanvasData=null;
      if(result!=null&&"canvas_opened".equals(result.optString("status"))&&result.optJSONObject("data")!=null){
        JSONObject rawCanvas=result.optJSONObject("data");
        try{
          localCanvasData=new JSONObject(rawCanvas.toString());
          String ck=localCanvasData.optString("kind");
          if("html".equals(ck)&&!localCanvasData.optString("content","").isEmpty()){
            localCanvasData.put("previewUrl",stageCanvasHtml(localCanvasData.optString("content")));
          }else if("python".equals(ck)&&!localCanvasData.optString("content","").isEmpty()){
            localCanvasData.put("previewUrl",stageCanvasPython(localCanvasData.optString("content")));
          }
          // Keep the toolResponse back to Gemini Live / LLMs lightweight instead of echoing 25KB of HTML.
          if(rawCanvas.optString("content","").length()>400){
            rawCanvas.put("content","[rendered live in Jarvis Canvas]");
          }
        }catch(Exception ignored){}
      }
      ActionWaiter waiter=actionWaiters.remove(id);
      if(waiter!=null)waiter.complete(result);
      emit(json("type","mobile-action-result","id",id,"result",result));
      if(result!=null){
        String st=result.optString("status","");
        if("canvas_opened".equals(st)&&localCanvasData!=null){
          emit(json("type","canvas","payload",localCanvasData));
        }else if("mcp_opened".equals(st)){
          emit(json("type","mcp-open","state",state(),"message",result.optString("message","")));
        }else if("mcp_updated".equals(st)){
          emit(json("type","mcp-servers","status",st,"state",state(),"message",result.optString("message","")));
        }else if("wifi_revealed".equals(st)&&localWifiReveal!=null){
          emit(json("type","wifi-revealed","entry",localWifiReveal,"state",state()));
        }else if("wifi_vault_opened".equals(st)){
          emit(json("type","wifi-vault-open","state",state(),"message",result.optString("message","")));
        }else if("wifi_vault_updated".equals(st)){
          emit(json("type","wifi-vault","status",st,"state",state(),"message",result.optString("message","")));
        }else if("voice_muted".equals(st)&&result.optJSONObject("data")!=null){
          setLivePaused(result.optJSONObject("data").optBoolean("muted",true));
        }else if("vault_saved".equals(st)||"vault_updated".equals(st)||"proactive_changed".equals(st)){
          emit(json("type","memory","status",st,"state",state(),"message",result.optString("message","")));
        }
      }
    });
    mobileActions.setSpeech(this::speakText);
    proactiveMonitor=new ProactiveMonitor(this, payload -> emit(payload));
    proactiveMonitor.start();
    audioCapture=new AudioCaptureEngine(this,new AudioCaptureEngine.Listener(){
      public void onAudio(byte[] pcm,boolean speech){emitNativeAudio(pcm,speech);}
      public void onDiagnostics(JSONObject diagnostics){emit(json("type","native-capture","ok",true,"diagnostics",diagnostics));}
      public void onError(String message){emit(json("type","native-capture","ok",false,"message",message));}
    });
    // Real carrier call taking over: end Live silently (no chime, no wake
    // restart) so mic/focus/mode are free for the call. PhoneCallGuard
    // resumes the wake word when telephony returns to idle.
    PhoneCallGuard.setLiveHandoverHook(() -> {
      cancelLive(false);
      safeEvalJs("window.dispatchEvent(new Event('myraa:stop-live'))");
    });
    PhoneCallGuard.ensureMonitoring(this);
    if(!stopLiveRegistered){
      IntentFilter liveFilter=new IntentFilter(LiveVoiceService.STOP);
      liveFilter.addAction(LiveVoiceService.PAUSE);
      if(Build.VERSION.SDK_INT>=33)registerReceiver(stopLiveReceiver,liveFilter,Context.RECEIVER_NOT_EXPORTED);
      else registerReceiver(stopLiveReceiver,liveFilter);
      stopLiveRegistered=true;
    }
    createWebView();
    readLaunchIntent(getIntent());
  }

  @Override protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    setIntent(intent);
    readLaunchIntent(intent);
    if (foreground && pendingAutoVoice) emit(json("type", "auto-voice"));
  }

  /** Quick Settings tile, widget and the Android assist gesture open a voice call. */
  private void readLaunchIntent(Intent intent) {
    if (intent == null) return;
    String action = intent.getAction();
    if (intent.getBooleanExtra(JarvisPrefs.EXTRA_AUTO_VOICE, false) || Intent.ACTION_ASSIST.equals(action)
        || "android.intent.action.VOICE_COMMAND".equals(action) || "android.intent.action.VOICE_ASSIST".equals(action)) {
      pendingAutoVoice = true;
      intent.removeExtra(JarvisPrefs.EXTRA_AUTO_VOICE);
      // Answer on top of the lock screen without unlocking the phone; the lock stays in place.
      if ((Intent.ACTION_ASSIST.equals(action) || "android.intent.action.VOICE_ASSIST".equals(action)) && JarvisPrefs.lockScreen(this)) {
        setShowWhenLocked(true); setTurnScreenOn(true); shownOverLock = true;
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
      }
    }
  }

  private void launchCamera() {
    try {
      Intent capture = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, CaptureProvider.uri())
        .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
      capture.setClipData(android.content.ClipData.newRawUri("photo", CaptureProvider.uri()));
      startActivityForResult(capture, CAPTURE_IMAGE_REQUEST);
    } catch (RuntimeException e) { emit(json("type", "image-attached", "ok", false, "message", "No camera app is available. Choose a photo from the gallery instead.")); }
  }
  private void launchGallery() {
    try { startActivityForResult(Intent.createChooser(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), "Choose a photo for Jarvis"), PICK_IMAGE_REQUEST); }
    catch (RuntimeException e) { emit(json("type", "image-attached", "ok", false, "message", "No gallery or file app is available.")); }
  }
  private void launchFilePicker() {
    try {
      Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
        .addCategory(Intent.CATEGORY_OPENABLE)
        .setType("*/*")
        .putExtra(Intent.EXTRA_MIME_TYPES, new String[] {
          "image/*", "application/pdf", "text/*", "application/json",
          "application/xml", "application/javascript", "text/csv", "text/markdown"
        });
      startActivityForResult(intent, PICK_FILE_REQUEST);
    } catch (RuntimeException e) {
      emit(json("type", "file-attached", "ok", false, "message", "No file picker app is available on this device."));
    }
  }
  private void stageImage(Uri uri) {
    settingsNetwork.execute(() -> {
      try {
        String thumb = ImageAttachment.stage(MainActivity.this, uri);
        emit(json("type", "image-attached", "ok", true, "thumb", thumb, "message", "Photo attached. Ask anything about it."));
      } catch (Exception e) {
        emit(json("type", "image-attached", "ok", false, "message", e instanceof IllegalArgumentException ? e.getMessage() : "That photo could not be read."));
      }
    });
  }
  private void stageFile(Uri uri) {
    settingsNetwork.execute(() -> {
      try {
        String mime = getContentResolver().getType(uri);
        if (mime != null && mime.toLowerCase(Locale.ROOT).startsWith("image/")) {
          String thumb = ImageAttachment.stage(MainActivity.this, uri);
          emit(json("type", "image-attached", "ok", true, "thumb", thumb, "message", "Photo attached. Ask anything about it."));
          return;
        }
        JSONObject summary = FileAttachment.stage(MainActivity.this, uri);
        emit(json("type", "file-attached", "ok", true, "file", summary,
          "message", "Attached " + summary.optString("name") + " (" + summary.optString("sizeLabel") + ")"));
      } catch (Exception e) {
        emit(json("type", "file-attached", "ok", false,
          "message", e instanceof IllegalArgumentException ? e.getMessage() : "That file could not be read."));
      }
    });
  }

  @SuppressWarnings("SetJavaScriptEnabled") private void createWebView() {
    try {
      android.content.pm.PackageInfo provider = WebView.getCurrentWebViewPackage();
      if (provider != null && Integer.parseInt(provider.versionName.split("\\.")[0]) < 100) {
        showWebViewError("Update Android System WebView to version 100 or later, then tap to retry. Your settings and conversations are safe."); return;
      }
      if (web != null) { setContentView(wrapWebWithInsets(web)); return; }
      web = new WebView(this);
    } catch (RuntimeException error) {
      showWebViewError("Android WebView could not start. Check that Android System WebView is installed and enabled, then tap to retry."); return;
    }
    web.setBackgroundColor(Color.parseColor("#191919"));
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      web.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false);
    }
    WebSettings settings = web.getSettings();
    settings.setJavaScriptEnabled(true);
    settings.setTextZoom(Math.max(85, Math.min(140, prefs.getInt("textScale", 100))));
    settings.setDomStorageEnabled(true);
    settings.setAllowFileAccess(false);
    settings.setAllowContentAccess(false);
    settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
    settings.setMediaPlaybackRequiresUserGesture(false);
    settings.setSupportMultipleWindows(false);
    CookieManager.getInstance().setAcceptCookie(false);
    web.addJavascriptInterface(new NativeBridge(), "MyraaNative");
    web.setWebViewClient(new WebViewClient() {
      @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
        android.util.Log.e("MyraaWeb", "Resource error " + error.getErrorCode() + ": " + request.getUrl().getPath());
      }
      @Override public void onPageFinished(WebView view, String url) {
        android.util.Log.i("MyraaWeb", "Bundled page ready");
        final WebView readyView = view;
        mainHandler.postDelayed(() -> {
          if (web == readyView && !isFinishing() && !isDestroyed()) rendererFailures = 0;
        }, 6000);
      }
      @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
        Uri uri = request.getUrl();
        String scheme = uri.getScheme();
        String host = uri.getHost();
        String file = uri.getPath();
        // Strictly allowlisted HTTPS CDN hosts ONLY for Pyodide Python WASM & official Google Draco 3D decoder
        if ("https".equals(scheme) && host != null) {
          boolean pyodideAllowed = ("cdn.jsdelivr.net".equals(host) && file != null && file.startsWith("/pyodide/"))
            || "files.pythonhosted.org".equals(host)
            || "pypi.org".equals(host);
          boolean dracoAllowed = "www.gstatic.com".equals(host) && file != null && file.startsWith("/draco/");
          boolean studio3dAllowed = isTrusted3dStudioHost(host);
          if (pyodideAllowed || dracoAllowed || studio3dAllowed) return null;
        }
        if (!"https".equals(scheme) || !"appassets.androidplatform.net".equals(host)) return blocked();
        if (file != null && file.startsWith("/canvas-preview/")) {
          String expected = "/canvas-preview/" + canvasPreviewToken + ".html";
          String html = canvasPreviewHtml;
          if (!canvasPreviewToken.isEmpty() && expected.equals(file) && html != null && !html.isEmpty()) {
            Map<String,String> headers = new HashMap<>();
            headers.put("X-Content-Type-Options", "nosniff");
            headers.put("Cache-Control", "no-store");
            headers.put("Content-Security-Policy", "default-src 'none'; script-src 'unsafe-inline' 'unsafe-eval' 'wasm-unsafe-eval' " + ORIGIN + "/assets/canvas-three.js " + ORIGIN + "/assets/canvas-physics.js " + ORIGIN + "/assets/canvas-rapier.js " + ORIGIN + "/assets/canvas-tone.js https://www.gstatic.com/draco/ https://cdn.babylonjs.com https://ajax.googleapis.com/ajax/libs/model-viewer/ https://cdn.jsdelivr.net https://cesium.com; style-src 'unsafe-inline' https://cesium.com; img-src data: blob: https://media.sketchfab.com https://dl.polyhaven.org https://cdn.polyhaven.com https://ambientcg.com https://tile.openstreetmap.org https://*.cesium.com https://*.basemaps.cartocdn.com; font-src data:; media-src data: blob:; worker-src blob: https://www.gstatic.com/draco/; connect-src data: blob: https://www.gstatic.com/draco/ https://raw.githubusercontent.com https://dl.polyhaven.org https://api.polyhaven.com https://ambientcg.com https://cdn.babylonjs.com https://ajax.googleapis.com https://pubchem.ncbi.nlm.nih.gov https://api.sketchfab.com https://assets.meshy.ai https://tripo-data.rg1.data.tripo3d.com https://*.amazonaws.com https://*.cloudfront.net https://*.cesium.com https://tiles.googleapis.com https://demotiles.maplibre.org; frame-src https://sketchfab.com; object-src 'none'; base-uri 'none'; form-action 'none'");
            return new WebResourceResponse("text/html", "UTF-8", 200, "OK", headers, new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8)));
          }
          return blocked();
        }
        if (file != null && file.startsWith("/canvas-python/")) {
          String expected = "/canvas-python/" + canvasPythonToken + ".html";
          String html = canvasPythonHtml;
          if (!canvasPythonToken.isEmpty() && expected.equals(file) && html != null && !html.isEmpty()) {
            Map<String,String> headers = new HashMap<>();
            headers.put("X-Content-Type-Options", "nosniff");
            headers.put("Cache-Control", "no-store");
            headers.put("Content-Security-Policy", "default-src 'none'; script-src 'unsafe-inline' 'unsafe-eval' 'wasm-unsafe-eval' https://cdn.jsdelivr.net/pyodide/; style-src 'unsafe-inline'; img-src data: blob:; font-src data:; worker-src blob:; connect-src data: blob: https://cdn.jsdelivr.net/pyodide/ https://files.pythonhosted.org/ https://pypi.org/; frame-src 'none'; object-src 'none'; base-uri 'none'; form-action 'none'");
            return new WebResourceResponse("text/html", "UTF-8", 200, "OK", headers, new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8)));
          }
          return blocked();
        }
        if (file == null || !file.startsWith("/assets/") || file.contains("..") || file.contains("\\")) return blocked();
        file = file.substring(8);
        try {
          String ext = file.substring(file.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
          String mime = "application/octet-stream";
          if (ext.equals("html")) mime = "text/html";
          if (ext.equals("js")) mime = "text/javascript";
          if (ext.equals("css")) mime = "text/css";
          if (ext.equals("json")) mime = "application/json";
          if (ext.equals("png")) mime = "image/png";
          if (ext.equals("jpg") || ext.equals("jpeg")) mime = "image/jpeg";
          if (ext.equals("bmp")) mime = "image/bmp";
          if (ext.equals("svg")) mime = "image/svg+xml";
          if (ext.equals("woff2")) mime = "font/woff2";
          if (ext.equals("woff")) mime = "font/woff";
          if (ext.equals("ttf")) mime = "font/ttf";
          Map<String,String> headers = new HashMap<>();
          headers.put("X-Content-Type-Options", "nosniff");
          if ("canvas-three.js".equals(file) || "canvas-physics.js".equals(file) || "canvas-rapier.js".equals(file) || "canvas-tone.js".equals(file)) {
            headers.put("Access-Control-Allow-Origin", "*");
            headers.put("Cache-Control", "public, max-age=86400");
          }
          headers.put("Content-Security-Policy", "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; font-src 'self' data:; connect-src 'self' wss://generativelanguage.googleapis.com; object-src 'none'; frame-src 'self'; base-uri 'none'; form-action 'none'");
          return new WebResourceResponse(mime, "UTF-8", 200, "OK", headers, getAssets().open(file));
        } catch (Exception ignored) { return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", null, new ByteArrayInputStream(new byte[0])); }
      }
      @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) { return true; }
      @Override public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
        boolean crashed = detail != null && detail.didCrash();
        android.util.Log.w("MyraaWeb", "WebView renderer gone (didCrash=" + crashed + "), recovering in safe graphics mode");
        if (view != web) {
          detachAndDestroyWebView(view);
          return true;
        }
        safeGraphics = true;
        cancelLive();
        web = null;
        detachAndDestroyWebView(view);
        if (isFinishing() || isDestroyed()) return true;
        if (++rendererFailures <= 3) {
          mainHandler.postDelayed(() -> {
            if (!isFinishing() && !isDestroyed() && web == null) createWebView();
          }, 120);
        } else {
          TextView message = new TextView(MainActivity.this);
          message.setText("Vishal Jarvis's graphics engine stopped. Your settings and history are safe. Tap to retry, or restart the app.");
          message.setTextColor(Color.WHITE);
          message.setBackgroundColor(Color.BLACK);
          message.setPadding(48, 96, 48, 48);
          message.setOnClickListener(v -> { rendererFailures = 0; createWebView(); });
          setContentView(message);
        }
        return true;
      }
    });
    web.setWebChromeClient(new WebChromeClient() {
      @Override public boolean onConsoleMessage(ConsoleMessage message) {
        // Log only errors from bundled scripts, never page data or provider payloads.
        if (message.messageLevel() == ConsoleMessage.MessageLevel.ERROR) android.util.Log.e("MyraaWeb", "Bundled page reported an error.");
        return true;
      }
      @Override public boolean onJsConfirm(WebView view, String url, String message, JsResult result) {
        new AlertDialog.Builder(MainActivity.this).setTitle("Vishal Jarvis").setMessage(message)
          .setPositiveButton("Confirm", (d,w) -> result.confirm()).setNegativeButton("Cancel", (d,w) -> result.cancel())
          .setOnCancelListener(d -> result.cancel()).show(); return true;
      }
      @Override public boolean onShowFileChooser(WebView webView, ValueCallback<Uri[]> filePathCallback, FileChooserParams fileChooserParams) {
        if (pendingFileChooserCallback != null) {
          try { pendingFileChooserCallback.onReceiveValue(null); } catch (Exception ignored) {}
        }
        pendingFileChooserCallback = filePathCallback;
        try {
          Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
          startActivityForResult(intent, WEB_FILE_CHOOSER_REQUEST);
          return true;
        } catch (Exception e) {
          pendingFileChooserCallback = null;
          return false;
        }
      }
      @Override public void onPermissionRequest(PermissionRequest request) {
        runOnUiThread(() -> {
          String reqOrigin = request.getOrigin() == null ? "" : request.getOrigin().toString().replaceAll("/$", "");
          String[] resources = request.getResources();
          boolean ownPage = foreground && ORIGIN.equals(reqOrigin) && web != null
              && (ORIGIN + "/assets/mobile.html").equals(web.getUrl()) && resources != null;
          if (!ownPage) { request.deny(); return; }
          ArrayList<String> grantList = new ArrayList<>();
          ArrayList<String> needRuntime = new ArrayList<>();
          for (String res : resources) {
            if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(res)) {
              if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) grantList.add(res);
              else needRuntime.add(Manifest.permission.RECORD_AUDIO);
            } else if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(res)) {
              if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) grantList.add(res);
              else needRuntime.add(Manifest.permission.CAMERA);
            }
          }
          if (needRuntime.isEmpty()) {
            if (!grantList.isEmpty()) request.grant(grantList.toArray(new String[0]));
            else request.deny();
            return;
          }
          // Live camera/mic: hold the WebView request, ask Android once,
          // then grant it in onRequestPermissionsResult so a single tap on
          // the video button works instead of deny-then-tap-again.
          if (pendingWebPermission != null) {
            try { pendingWebPermission.deny(); } catch (RuntimeException ignored) {}
          }
          pendingWebPermission = request;
          requestPermissions(needRuntime.toArray(new String[0]), PERMISSION_REQUEST);
        });
      }
    });
    setContentView(wrapWebWithInsets(web));
    web.loadUrl(ORIGIN + "/assets/mobile.html");
  }

  /** Stages an HTML/JS mini-app/game for isolated iframe execution under its own sandbox CSP. */
  private String stageCanvasHtml(String rawHtml) {
    String token = UUID.randomUUID().toString().replace("-", "");
    canvasPreviewHtml = buildSandboxedPreviewDoc(rawHtml);
    canvasPreviewToken = token;
    return ORIGIN + "/canvas-preview/" + token + ".html";
  }

  /** Stages an isolated Pyodide WebAssembly CPython runner page under its own scoped CSP. */
  private String stageCanvasPython(String rawCode) {
    String token = UUID.randomUUID().toString().replace("-", "");
    canvasPythonHtml = buildSandboxedPythonDoc(rawCode);
    canvasPythonToken = token;
    return ORIGIN + "/canvas-python/" + token + ".html";
  }

  static String buildSandboxedPythonDoc(String rawCode) {
    String code = rawCode == null ? "" : rawCode;
    String b64 = Base64.encodeToString(code.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
    return "<!doctype html><html><head><meta charset=\"UTF-8\">"
      + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
      + "<style>html,body{margin:0;padding:12px;background:#080d16;color:#e6f2ff;font-family:ui-monospace,SFMono-Regular,Menlo,monospace;font-size:13px;line-height:1.5;}"
      + "#status{color:#6ee7ff;font-weight:700;margin-bottom:8px;font-size:12px;}"
      + "#out{white-space:pre-wrap;word-break:break-word;margin:0;}"
      + "#err{white-space:pre-wrap;word-break:break-word;color:#ff8596;margin:8px 0 0;}"
      + "</style></head><body>"
      + "<div id=\"status\">🐍 Loading Pyodide WebAssembly Python 3…</div>"
      + "<pre id=\"out\"></pre><pre id=\"err\"></pre>"
      + "<script src=\"https://cdn.jsdelivr.net/pyodide/v0.27.5/full/pyodide.js\"></script>"
      + "<script>(async function(){"
      + "var statusEl=document.getElementById('status'),outEl=document.getElementById('out'),errEl=document.getElementById('err');"
      + "var post=function(p){try{window.parent&&window.parent.postMessage(p,'*');}catch(_){}};"
      + "var b64='" + b64 + "';"
      + "var bytes=Uint8Array.from(atob(b64),function(c){return c.charCodeAt(0);});"
      + "var pyCode=new TextDecoder().decode(bytes);"
      + "try{"
      + "if(typeof loadPyodide!=='function'){throw new Error('Pyodide CDN unreachable. Check internet connection for first-time Python load.');}"
      + "var pyodide=await loadPyodide({indexURL:'https://cdn.jsdelivr.net/pyodide/v0.27.5/full/'});"
      + "statusEl.textContent='▶ Running Python 3…';"
      + "pyodide.setStdout({batched:function(line){outEl.textContent+=line+'\\n';post({type:'jarvis-python-output',stream:'stdout',text:line});}});"
      + "pyodide.setStderr({batched:function(line){errEl.textContent+=line+'\\n';post({type:'jarvis-python-output',stream:'stderr',text:line});}});"
      + "var t0=performance.now();"
      + "var res=await pyodide.runPythonAsync(pyCode);"
      + "var ms=Math.round(performance.now()-t0);"
      + "if(res!==undefined&&res!==null&&String(res).length>0&&!outEl.textContent.trim()){outEl.textContent+=String(res)+'\\n';}"
      + "statusEl.textContent='✓ Python finished in '+ms+' ms';"
      + "post({type:'jarvis-python-done',ok:true,ms:ms});"
      + "}catch(e){"
      + "var msg=String(e&&e.message||e||'Python error');"
      + "statusEl.textContent='⚠ Python Error';"
      + "errEl.textContent+=(errEl.textContent?'\\n':'')+msg;"
      + "post({type:'jarvis-python-done',ok:false,error:msg.slice(0,320)});"
      + "}"
      + "})();</script></body></html>";
  }

  /**
   * Ensures HTML Canvas previews (websites, 2D physics games, 3D Three.js + Rapier3D physics games,
   * and Tone.js music synthesizers) work reliably inside <iframe sandbox="allow-scripts">:
   * 1. Rewrites external Three.js, Rapier3D, and Tone.js CDN script tags to local offline bundles
   *    (and auto-injects them whenever referenced), so 3D physics & synths run offline at 60fps.
   * 2. Injects responsive viewport, touch-action, an in-memory storage fallback,
   *    and a runtime error bridge to Jarvis Canvas's 1-tap Auto-Fix console.
   */
  static String buildSandboxedPreviewDoc(String rawHtml) {
    String html = rawHtml == null ? "" : rawHtml.trim();
    String localThreeUrl = ORIGIN + "/assets/canvas-three.js";
    String localPhysicsUrl = ORIGIN + "/assets/canvas-physics.js";
    String localRapierUrl = ORIGIN + "/assets/canvas-rapier.js";
    String localToneUrl = ORIGIN + "/assets/canvas-tone.js";
    // Redirect external Three.js, Rapier3D, and Tone.js CDN <script> tags to our bundled offline engines.
    html = html.replaceAll(
      "(?is)<script\\b[^>]*\\bsrc\\s*=\\s*[\"']https?://[^\"']*three(?:\\.min|\\.module|\\.cjs|\\.core)?[^\"']*\\.js[^\"']*[\"'][^>]*>\\s*</script>",
      "<script src=\"" + localThreeUrl + "\"></script>"
    );
    html = html.replaceAll(
      "(?is)<script\\b[^>]*\\bsrc\\s*=\\s*[\"']https?://[^\"']*rapier[^\"']*\\.js[^\"']*[\"'][^>]*>\\s*</script>",
      "<script src=\"" + localRapierUrl + "\"></script>"
    );
    html = html.replaceAll(
      "(?is)<script\\b[^>]*\\bsrc\\s*=\\s*[\"']https?://[^\"']*tone(?:\\.min)?[^\"']*\\.js[^\"']*[\"'][^>]*>\\s*</script>",
      "<script src=\"" + localToneUrl + "\"></script>"
    );
    boolean usesThree = html.contains("THREE.") || html.contains("new THREE") || html.contains("window.THREE") || html.contains("OrbitControls") || html.contains("WorldTaste");
    boolean hasLocalThree = html.contains(localThreeUrl);
    String threeTag = (usesThree && !hasLocalThree)
      ? "<script src=\"" + localThreeUrl + "\"></script>"
      : "";
    boolean usesPhysics = html.contains("JarvisPhysics");
    boolean hasLocalPhysics = html.contains(localPhysicsUrl);
    String physicsTag = (usesPhysics && !hasLocalPhysics)
      ? "<script src=\"" + localPhysicsUrl + "\"></script>"
      : "";
    boolean usesRapier = html.contains("RAPIER.") || html.contains("window.RAPIER");
    boolean hasLocalRapier = html.contains(localRapierUrl);
    String rapierTag = (usesRapier && !hasLocalRapier)
      ? "<script src=\"" + localRapierUrl + "\"></script>"
      : "";
    boolean usesTone = html.contains("Tone.") || html.contains("new Tone") || html.contains("window.Tone");
    boolean hasLocalTone = html.contains(localToneUrl);
    String toneTag = (usesTone && !hasLocalTone)
      ? "<script src=\"" + localToneUrl + "\"></script>"
      : "";
    String shim = "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
      + "<style>html,body{touch-action:manipulation;-webkit-tap-highlight-color:transparent;}button{touch-action:manipulation;}</style>"
      + "<script>(function(){var mk=function(){var m={};return{getItem:function(k){return Object.prototype.hasOwnProperty.call(m,k)?m[k]:null;},setItem:function(k,v){m[String(k)]=String(v);},removeItem:function(k){delete m[String(k)];},clear:function(){m={};},key:function(i){return Object.keys(m)[i]||null;},get length(){return Object.keys(m).length;}};};"
      + "['localStorage','sessionStorage'].forEach(function(n){try{var s=window[n];s.setItem('__t','1');s.removeItem('__t');}catch(_){try{Object.defineProperty(window,n,{value:mk(),configurable:true});}catch(__){}}});"
      + "var post=function(p){try{window.parent&&window.parent.postMessage(p,'*');}catch(_){}};"
      + "var report=function(msg,line){post({type:'jarvis-canvas-error',message:String(msg||'Runtime error').slice(0,320),line:Number(line||0)});};"
      + "window.addEventListener('error',function(e){report(e&&(e.message||(e.error&&e.error.message))||'Script error',e&&e.lineno);});"
      + "window.addEventListener('unhandledrejection',function(e){var r=e&&e.reason;report(r&&(r.message||String(r))||'Unhandled promise rejection',0);});"
      + "['log','info','debug','warn','error'].forEach(function(lv){var orig=console[lv];console[lv]=function(){try{var parts=[];for(var i=0;i<arguments.length;i++){var a=arguments[i];parts.push(typeof a==='object'&&a!==null?(function(o){try{return JSON.stringify(o);}catch(_){return String(o);}})(a):String(a));}post({type:'jarvis-canvas-console',level:lv,text:parts.join(' ').slice(0,300)});}catch(_){}if(orig){try{orig.apply(console,arguments);}catch(_){}}};});"
      + "var ready=function(){post({type:'jarvis-canvas-ready'});};if(document.readyState==='loading'){document.addEventListener('DOMContentLoaded',ready);}else{ready();}window.addEventListener('load',ready);"
      + "var fc=0,ft=performance.now();function fpsTick(now){fc++;if(now-ft>=700){var fps=Math.round((fc*1000)/(now-ft));post({type:'jarvis-canvas-fps',fps:fps});fc=0;ft=now;}requestAnimationFrame(fpsTick);}requestAnimationFrame(fpsTick);"
      // Preview-audio registry/suspend: silence game sound when Studio closes,
      // switches to Code, or the app backgrounds. KEEP IN SYNC with
      // src/mobile/studio/previewAudio.ts (PREVIEW_AUDIO_SHIM_JS), which the
      // srcdoc fallback path injects from TypeScript.
      + "(function(){"
      + "if(window.__jarvisPreviewAudioShim)return;"
      + "window.__jarvisPreviewAudioShim=true;"
      + "var contexts=[],media=[],wasPlaying=[],toneWasPlaying=false,suspended=false;"
      + "function swallow(p){try{if(p&&typeof p.catch==='function')p.catch(function(){});}catch(_){}}"
      + "function trackCtx(c){"
      + "  if(!c)return c;"
      + "  if(contexts.indexOf(c)<0)contexts.push(c);"
      + "  if(suspended&&c.state==='running'){try{swallow(c.suspend());}catch(_){}}"
      + "  return c;"
      + "}"
      + "function wrapCtx(name){"
      + "  var Orig=window[name];"
      + "  if(!Orig||Orig.__jarvisWrapped)return;"
      + "  function Wrapped(){"
      + "    var ctx;"
      + "    if(typeof Reflect!=='undefined'&&Reflect.construct){"
      + "      ctx=Reflect.construct(Orig,Array.prototype.slice.call(arguments));"
      + "    }else if(arguments.length){"
      + "      ctx=new Orig(arguments[0]);"
      + "    }else{"
      + "      ctx=new Orig();"
      + "    }"
      + "    return trackCtx(ctx);"
      + "  }"
      + "  Wrapped.prototype=Orig.prototype;"
      + "  try{Object.setPrototypeOf(Wrapped,Orig);}catch(_){}"
      + "  Wrapped.__jarvisWrapped=true;"
      + "  Wrapped.__jarvisOriginal=Orig;"
      + "  try{window[name]=Wrapped;}catch(_){}"
      + "}"
      + "wrapCtx('AudioContext');"
      + "wrapCtx('webkitAudioContext');"
      + "try{"
      + "  var origPlay=HTMLMediaElement.prototype.play;"
      + "  if(origPlay&&!origPlay.__jarvisWrapped){"
      + "    var patchedPlay=function(){"
      + "      if(media.indexOf(this)<0)media.push(this);"
      + "      if(suspended){"
      + "        if(wasPlaying.indexOf(this)<0)wasPlaying.push(this);"
      + "        return typeof Promise!=='undefined'?Promise.resolve():undefined;"
      + "      }"
      + "      return origPlay.apply(this,arguments);"
      + "    };"
      + "    patchedPlay.__jarvisWrapped=true;"
      + "    HTMLMediaElement.prototype.play=patchedPlay;"
      + "  }"
      + "}catch(_){}"
      + "function collectMedia(){"
      + "  try{"
      + "    var els=document.querySelectorAll('audio,video');"
      + "    for(var i=0;i<els.length;i++){if(media.indexOf(els[i])<0)media.push(els[i]);}"
      + "  }catch(_){}"
      + "}"
      + "function toneTransport(){"
      + "  try{"
      + "    var T=window.Tone;"
      + "    if(!T)return null;"
      + "    if(typeof T.getTransport==='function')return T.getTransport();"
      + "    return T.Transport||null;"
      + "  }catch(_){return null;}"
      + "}"
      + "function trackToneContext(){"
      + "  try{"
      + "    var T=window.Tone;"
      + "    if(!T)return;"
      + "    var tc=typeof T.getContext==='function'?T.getContext():T.context;"
      + "    var raw=tc&&(tc.rawContext||tc._context||tc);"
      + "    if(raw&&typeof raw.suspend==='function')trackCtx(raw);"
      + "  }catch(_){}"
      + "}"
      + "function suspend(){"
      + "  collectMedia();"
      + "  var i,m;"
      + "  for(i=0;i<media.length;i++){"
      + "    m=media[i];"
      + "    try{"
      + "      if(!m.paused&&!m.ended&&wasPlaying.indexOf(m)<0)wasPlaying.push(m);"
      + "      if(!m.paused)m.pause();"
      + "    }catch(_){}"
      + "  }"
      + "  var tr=toneTransport();"
      + "  if(tr){"
      + "    try{"
      + "      if(tr.state==='started'){toneWasPlaying=true;tr.pause();}"
      + "    }catch(_){}"
      + "  }"
      + "  trackToneContext();"
      + "  suspended=true;"
      + "  for(i=0;i<contexts.length;i++){"
      + "    try{"
      + "      if(contexts[i].state==='running')swallow(contexts[i].suspend());"
      + "    }catch(_){}"
      + "  }"
      + "  try{if(window.speechSynthesis)window.speechSynthesis.cancel();}catch(_){}"
      + "}"
      + "function resume(){"
      + "  if(!suspended)return;"
      + "  suspended=false;"
      + "  var i;"
      + "  for(i=0;i<contexts.length;i++){"
      + "    try{"
      + "      if(contexts[i].state==='suspended')swallow(contexts[i].resume());"
      + "    }catch(_){}"
      + "  }"
      + "  var tr=toneTransport();"
      + "  if(tr&&toneWasPlaying){"
      + "    toneWasPlaying=false;"
      + "    try{tr.start();}catch(_){}"
      + "  }"
      + "  var toPlay=wasPlaying;"
      + "  wasPlaying=[];"
      + "  for(i=0;i<toPlay.length;i++){"
      + "    try{swallow(toPlay[i].play());}catch(_){}"
      + "  }"
      + "}"
      + "window.addEventListener('message',function(e){"
      + "  var d=e&&e.data;"
      + "  if(!d)return;"
      + "  var type=typeof d==='string'?d:d.type;"
      + "  if(type==='jarvis-preview-suspend')suspend();"
      + "  else if(type==='jarvis-preview-resume')resume();"
      + "  else if(type==='jarvis-preview-capture')capture(d.id);"
      + "});"
      // Visual self-check capture: downscale the game canvas to <=160px and
      // post pixels to the host, which detects blank/black frames.
      + "function capture(id){try{var c=document.querySelector('canvas');"
      + "if(!c||!c.width){parent.postMessage({type:'jarvis-preview-capture-result',id:id,width:0,height:0,data:[]},'*');return;}"
      + "var w=Math.min(160,c.width),h=Math.max(1,Math.round(c.height*w/c.width));"
      + "var t=document.createElement('canvas');t.width=w;t.height=h;"
      + "var x=t.getContext('2d');x.drawImage(c,0,0,w,h);"
      + "var dd=x.getImageData(0,0,w,h);"
      + "parent.postMessage({type:'jarvis-preview-capture-result',id:id,width:w,height:h,data:Array.from(dd.data)},'*');"
      + "}catch(err){try{parent.postMessage({type:'jarvis-preview-capture-result',id:id,width:0,height:0,data:[]},'*');}catch(_){}}}"
      + "window.addEventListener('pagehide',suspend);"
      + "document.addEventListener('visibilitychange',function(){"
      + "  if(document.hidden||document.visibilityState==='hidden')suspend();"
      + "});"
      + "})();"
      + "})();</script>"
      + threeTag + physicsTag + rapierTag + toneTag;
    // Single authoritative viewport: drop any generated viewport meta so it
    // cannot override the shim (which allows pinch zoom for inspection).
    html = html.replaceAll("(?is)<meta\\b[^>]*\\bname\\s*=\\s*[\"']viewport[\"'][^>]*>", "");
    String low = html.toLowerCase(Locale.ROOT);
    if (!low.contains("<html") && !low.contains("<!doctype")) {
      return "<!doctype html><html><head><meta charset=\"UTF-8\">" + shim
        + "<style>body{margin:0;padding:12px;background:#0d121c;color:#eef5ff;font-family:-apple-system,BlinkMacSystemFont,sans-serif;}</style>"
        + "</head><body>" + html + "</body></html>";
    }
    int headIdx = low.indexOf("<head");
    if (headIdx >= 0) {
      int close = html.indexOf('>', headIdx);
      if (close > headIdx) {
        return html.substring(0, close + 1) + shim + html.substring(close + 1);
      }
    }
    int htmlIdx = low.indexOf("<html");
    if (htmlIdx >= 0) {
      int close = html.indexOf('>', htmlIdx);
      if (close > htmlIdx) {
        return html.substring(0, close + 1) + "<head><meta charset=\"UTF-8\">" + shim + "</head>" + html.substring(close + 1);
      }
    }
    return shim + html;
  }

  /** Keeps the WebView strictly below the Android status bar / cutout and above the navigation bar or keyboard. */
  private FrameLayout wrapWebWithInsets(WebView view) {
    if (view.getParent() instanceof ViewGroup) ((ViewGroup) view.getParent()).removeView(view);
    FrameLayout root = new FrameLayout(this);
    rootContainer = root;
    root.setBackgroundColor(Color.parseColor("#191919"));
    root.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    root.setOnApplyWindowInsetsListener((v, insets) -> {
      int left = 0, top = 0, right = 0, bottom = 0;
      if (Build.VERSION.SDK_INT >= 30) {
        android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
        android.graphics.Insets ime = insets.getInsets(WindowInsets.Type.ime());
        left = bars.left;
        top = bars.top;
        right = bars.right;
        bottom = Math.max(bars.bottom, ime.bottom);
      } else {
        left = insets.getSystemWindowInsetLeft();
        top = insets.getSystemWindowInsetTop();
        right = insets.getSystemWindowInsetRight();
        bottom = insets.getSystemWindowInsetBottom();
      }
      v.setPadding(left, top, right, bottom);
      return insets;
    });
    root.requestApplyInsets();
    return root;
  }

  private void applySystemBarTheme(boolean light) {
    try {
      int bg = light ? Color.parseColor("#E4D8CA") : Color.parseColor("#191919");
      getWindow().setStatusBarColor(bg);
      getWindow().setNavigationBarColor(bg);
      if (rootContainer != null) rootContainer.setBackgroundColor(bg);
      if (web != null) web.setBackgroundColor(bg);
      if (Build.VERSION.SDK_INT >= 30) {
        android.view.WindowInsetsController ctrl = getWindow().getInsetsController();
        if (ctrl != null) {
          int mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
            | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
          ctrl.setSystemBarsAppearance(light ? mask : 0, mask);
        }
      } else {
        android.view.View decor = getWindow().getDecorView();
        int flags = decor.getSystemUiVisibility();
        int lightFlags = android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
          | android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        decor.setSystemUiVisibility(light ? (flags | lightFlags) : (flags & ~lightFlags));
      }
    } catch (RuntimeException ignored) {}
  }

  private void detachAndDestroyWebView(WebView view) {
    if (view == null) return;
    try { view.stopLoading(); } catch (RuntimeException ignored) {}
    try { view.removeJavascriptInterface("MyraaNative"); } catch (RuntimeException ignored) {}
    try {
      if (view.getParent() instanceof ViewGroup) ((ViewGroup) view.getParent()).removeView(view);
    } catch (RuntimeException ignored) {}
    try { view.destroy(); } catch (RuntimeException ignored) {}
  }

  private void showWebViewError(String text) {
    TextView message = new TextView(this); message.setText(text); message.setTextColor(Color.WHITE);
    message.setBackgroundColor(Color.rgb(16,19,23)); message.setPadding(30,70,30,30);
    message.setOnClickListener(v -> createWebView()); setContentView(message);
  }

  /** Unlocks the highest supported Android display refresh rate (60–120Hz) for buttery-smooth 3D rendering. */
  @SuppressWarnings("deprecation")
  private void enableHighRefreshRate() {
    try {
      android.view.Display display = Build.VERSION.SDK_INT >= 30
        ? getDisplay()
        : getWindowManager().getDefaultDisplay();
      if (display == null) return;
      android.view.Display.Mode current = display.getMode();
      android.view.Display.Mode best = current;
      float bestHz = current != null ? current.getRefreshRate() : 60f;
      for (android.view.Display.Mode mode : display.getSupportedModes()) {
        if (current != null && (mode.getPhysicalWidth() != current.getPhysicalWidth()
            || mode.getPhysicalHeight() != current.getPhysicalHeight())) {
          continue;
        }
        if (mode.getRefreshRate() > bestHz && mode.getRefreshRate() <= 144f) {
          bestHz = mode.getRefreshRate();
          best = mode;
        }
      }
      maxDisplayRefreshHz = Math.max(60, Math.round(bestHz));
      // Explicitly request the fastest rate (up to 120Hz+) for this window
      // so WebView rAF can run at full display rate during Voice Live,
      // even when the best mode is already the current mode.
      android.view.WindowManager.LayoutParams lp = getWindow().getAttributes();
      lp.preferredRefreshRate = bestHz;
      if (best != null) {
        // Always pin the fastest same-resolution mode (even if it is the
        // current one) so the system does not drop the window to 60Hz.
        lp.preferredDisplayModeId = best.getModeId();
      }
      getWindow().setAttributes(lp);
    } catch (RuntimeException ignored) { }
  }

  /** Strict HTTPS allowlist for official 3D assets, HDRIs, Babylon/model-viewer/Cesium, Sketchfab, PubChem & AI-3D CDNs. */
  static boolean isTrusted3dStudioHost(String rawHost) {
    if (rawHost == null) return false;
    String h = rawHost.trim().toLowerCase(Locale.ROOT);
    if (h.isEmpty() || McpClientManager.isBlockedHostName(h)) return false;
    return h.equals("raw.githubusercontent.com")
      || h.equals("dl.polyhaven.org")
      || h.equals("api.polyhaven.com")
      || h.equals("cdn.polyhaven.com")
      || h.equals("ambientcg.com")
      || h.equals("cdn.babylonjs.com")
      || h.equals("ajax.googleapis.com")
      || h.equals("pubchem.ncbi.nlm.nih.gov")
      || h.equals("sketchfab.com")
      || h.equals("api.sketchfab.com")
      || h.equals("media.sketchfab.com")
      || h.equals("static.sketchfab.com")
      || h.equals("assets.meshy.ai")
      || h.equals("tripo-data.rg1.data.tripo3d.com")
      || h.equals("cesium.com")
      || h.endsWith(".cesium.com")
      || h.equals("tiles.googleapis.com")
      || h.equals("tile.openstreetmap.org")
      || h.endsWith(".basemaps.cartocdn.com")
      || h.equals("demotiles.maplibre.org")
      || h.equals("cdn.jsdelivr.net")
      || h.endsWith(".amazonaws.com")
      || h.endsWith(".cloudfront.net");
  }

  private WebResourceResponse blocked() { return new WebResourceResponse("text/plain", "UTF-8", 403, "Blocked", null, new ByteArrayInputStream(new byte[0])); }

  static boolean isGeminiModel(String model) {
    return model != null && model.trim().toLowerCase(Locale.ROOT).startsWith("gemini-");
  }

  /** Saved/entered non-Gemini model names reset to the Gemini default. */
  static String normalizeGeminiModel(String model) {
    String clean = model == null ? "" : model.trim();
    return isGeminiModel(clean) && clean.matches("[A-Za-z0-9._-]{2,120}")
      ? clean : GeminiAccess.DEFAULT_GEMINI_MODEL;
  }

  /** The saved primary key, only when it is Gemini-format; never sent otherwise. */
  private String geminiKeyOrEmpty() {
    try {
      String key = GeminiAccess.sanitizeKey(readKey());
      return GeminiAccess.isGeminiKey(key) ? key : "";
    } catch (Exception ignored) { return ""; }
  }

  private boolean hasGeminiKey() { return !geminiKeyOrEmpty().isEmpty(); }

  static String geminiModelLabel(String model) {
    String clean = normalizeGeminiModel(model);
    String label = clean.replaceFirst("(?i)^gemini-", "Gemini ").replace("-", " ");
    StringBuilder out = new StringBuilder();
    for (String word : label.split(" ")) {
      if (out.length() > 0) out.append(' ');
      out.append(word.isEmpty() ? word
        : Character.toUpperCase(word.charAt(0)) + word.substring(1));
    }
    return out.toString();
  }

  /** Encodes 16-bit mono PCM audio into a standard 44-byte RIFF/WAVE container. */
  static byte[] encodePcm16ToWav(byte[] pcm16, int sampleRate) {
    if (pcm16 == null) pcm16 = new byte[0];
    int rate = sampleRate > 0 ? sampleRate : 16000;
    int dataLen = pcm16.length;
    int totalDataLen = dataLen + 36;
    int byteRate = rate * 2;
    byte[] out = new byte[44 + dataLen];
    out[0] = 'R'; out[1] = 'I'; out[2] = 'F'; out[3] = 'F';
    out[4] = (byte) (totalDataLen & 0xff);
    out[5] = (byte) ((totalDataLen >> 8) & 0xff);
    out[6] = (byte) ((totalDataLen >> 16) & 0xff);
    out[7] = (byte) ((totalDataLen >> 24) & 0xff);
    out[8] = 'W'; out[9] = 'A'; out[10] = 'V'; out[11] = 'E';
    out[12] = 'f'; out[13] = 'm'; out[14] = 't'; out[15] = ' ';
    out[16] = 16; out[17] = 0; out[18] = 0; out[19] = 0;
    out[20] = 1; out[21] = 0;
    out[22] = 1; out[23] = 0;
    out[24] = (byte) (rate & 0xff);
    out[25] = (byte) ((rate >> 8) & 0xff);
    out[26] = (byte) ((rate >> 16) & 0xff);
    out[27] = (byte) ((rate >> 24) & 0xff);
    out[28] = (byte) (byteRate & 0xff);
    out[29] = (byte) ((byteRate >> 8) & 0xff);
    out[30] = (byte) ((byteRate >> 16) & 0xff);
    out[31] = (byte) ((byteRate >> 24) & 0xff);
    out[32] = 2; out[33] = 0;
    out[34] = 16; out[35] = 0;
    out[36] = 'd'; out[37] = 'a'; out[38] = 't'; out[39] = 'a';
    out[40] = (byte) (dataLen & 0xff);
    out[41] = (byte) ((dataLen >> 8) & 0xff);
    out[42] = (byte) ((dataLen >> 16) & 0xff);
    out[43] = (byte) ((dataLen >> 24) & 0xff);
    if (dataLen > 0) System.arraycopy(pcm16, 0, out, 44, dataLen);
    return out;
  }

  /**
   * Steps SpeechRecognizer language on language/service errors. The
   * user's selected language is always tried first; only after it fails
   * does recognition fall back to en-IN, then en-US.
   */
  static String nextNativeSpeechLanguage(String currentLang, String configuredLang, int errorCode) {
    boolean langSensitive = errorCode == 12 || errorCode == 13 || errorCode == 5 || errorCode == 11 || errorCode == 2;
    String configured = JarvisPrefs.normalizeLanguage(configuredLang);
    String cur = currentLang != null && !currentLang.trim().isEmpty() ? currentLang.trim() : configured;
    if (!langSensitive) return cur;
    if (cur.equals(configured) && !"en-IN".equals(configured) && !"en-US".equals(configured)) return "en-IN";
    if ("en-IN".equals(cur)) return "en-US";
    return "en-US";
  }

  private JSONObject state() {
    JSONObject permissions = json(
      "microphone", granted(Manifest.permission.RECORD_AUDIO),
      "contacts", granted(Manifest.permission.READ_CONTACTS),
      "camera", granted(Manifest.permission.CAMERA),
      "notifications", Build.VERSION.SDK_INT < 33 || granted(Manifest.permission.POST_NOTIFICATIONS),
      "overlay", Settings.canDrawOverlays(this),
      "phone", granted(Manifest.permission.CALL_PHONE),
      "sms", granted(Manifest.permission.SEND_SMS),
      "accessibility", MessageAutomationService.available());
    // Migration: a saved non-Gemini model name resets to the Gemini default.
    String activeModel = normalizeGeminiModel(prefs.getString("model", GeminiAccess.DEFAULT_GEMINI_MODEL));
    if (!activeModel.equals(prefs.getString("model", ""))) {
      prefs.edit().putString("model", activeModel)
        .putString("provider", GeminiAccess.PROVIDER_GEMINI).apply();
    }
    boolean keyConfigured = hasGeminiKey();
    JSONObject value = json("model", activeModel, "quality", prefs.getString("quality", "low"),
      "language", JarvisPrefs.language(this), "languageSelected", prefs.getBoolean(JarvisPrefs.LANGUAGE_SELECTED, false), "onboardingCompleted", prefs.getBoolean(JarvisPrefs.ONBOARDING_COMPLETED, false), "spokenReplies", prefs.getBoolean("spokenReplies", false),
      "keyConfigured", keyConfigured, "keyVerified", prefs.getLong("keyVerifiedAt", 0) > 0 && prefs.getString("verifiedModel", "").equals(activeModel),
      "keyErrorCode", prefs.getString("keyErrorCode", ""), "ttsAvailable", ttsReady, "version", BuildInfo.VERSION,
      "textScale", prefs.getInt("textScale", 100), "voiceVolume", prefs.getInt("voiceVolume", 165),
      "safeGraphics", safeGraphics,
      "pendingTasks", AiTaskStore.get(this).pendingCount(),
      "floatingControlsAllowed", Settings.canDrawOverlays(this), "liveModel", prefs.getString("liveModel", "gemini-3.1-flash-live-preview"),
      "permissions", permissions, "memory", memoryArray(), "vault", KnowledgeVaultStore.all(this),
      "wifiVault", WifiVaultStore.listMetadata(this),
      "mcpServers", McpClientManager.listSafeMetadata(this));
    try {
      java.util.LinkedHashSet<String> modelSet = new java.util.LinkedHashSet<>();
      for (String gm : JarvisPrefs.geminiDiscoveredModels(this)) {
        if (isGeminiModel(gm)) modelSet.add(gm.trim());
      }
      if (modelSet.isEmpty()) modelSet.addAll(Arrays.asList(GeminiAccess.PREFERRED_GEMINI_MODELS));
      modelSet.add(activeModel);
      JSONArray geminiArr = new JSONArray();
      for (String gm : modelSet) geminiArr.put(gm);
      value.put("pro", json(        "busyMode", JarvisPrefs.busyMode(this), "busyAutoReply", JarvisPrefs.busyAutoReply(this),
        "proactiveMode", JarvisPrefs.proactiveMode(this),
        "secureActions", JarvisPrefs.secureActions(this), "notificationAccess", JarvisNotificationListener.enabled(this),
        "calendar", granted(Manifest.permission.READ_CALENDAR), "homeCity", JarvisPrefs.homeCity(this),
        "fallbackModel", JarvisPrefs.fallbackModel(this), "reminders", ReminderStore.all(this).length(), "notes", NoteStore.all(this).length(),
        "vaultCount", KnowledgeVaultStore.all(this).length(),
        "imageAttached", ImageAttachment.hasStaged(),
        "fileAttached", FileAttachment.stagedSummary(),
        "maxRefreshHz", maxDisplayRefreshHz,
        "geminiModels", geminiArr,
        "activeModelLabel", geminiModelLabel(activeModel),
        "mem0ProfileCount", SemanticMemoryEngine.profileCount(this)));
    } catch (JSONException ignored) { }

    try {
      JSONArray pending = new JSONArray();
      for (AiTaskStore.Task task : AiTaskStore.get(this).pending()) pending.put(json("id", task.id, "text", task.prompt, "status", task.status));
      value.put("pending", pending);
      AiTaskStore.Task failed = AiTaskStore.get(this).latestFailure();
      if (failed != null) value.put("lastFailedTask", json("id", failed.id, "text", failed.prompt, "message", failed.error));
    } catch (Exception ignored) { }
    ChatSessions.ensure(this);
    try { value.put("profile", ChatSessions.profile(this)); } catch (Exception ignored) {}
    try { value.put("history", new JSONArray(prefs.getString("history", "[]"))); } catch (Exception ignored) { try { value.put("history", new JSONArray()); } catch (Exception unused) {} }
    try { value.put("audio", audioCapture == null ? new JSONObject() : audioCapture.diagnostics()); } catch (Exception ignored) {}
    return value;
  }

  private boolean granted(String permission) { return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED; }

  private JSONArray memoryArray() {
    try { return new JSONArray(prefs.getString("memory", "[]")); } catch (Exception ignored) { return new JSONArray(); }
  }

  /** Long-term memory: short, deduplicated, user-approved facts; secrets are refused. */
  private boolean addFact(String raw) { return MemoryStore.add(this, raw); }
  private boolean removeFact(String id) { return MemoryStore.remove(this, id); }

  private void cancelActionWaiters() {
    for (String id : new ArrayList<>(actionWaiters.keySet())) {
      ActionWaiter waiter = actionWaiters.remove(id);
      if (waiter != null) waiter.complete(json("status", "cancelled", "message", "Action cancelled."));
      final String pendingId = id;
      runOnUiThread(() -> mobileActions.cancel(pendingId));
    }
  }

  public final class NativeBridge {
    @JavascriptInterface public String getState() { return state().toString(); }
    @JavascriptInterface public void setLanguage(String language) {
      if (language == null) return;
      String lang = language.trim();
      if (!Arrays.asList("en-IN","en-US","bn-IN","hi-IN","ta-IN","te-IN","mr-IN","gu-IN","kn-IN","ml-IN","pa-IN","or-IN","as-IN","ur-IN","es-ES","fr-FR","de-DE","ar-SA","pt-BR","ru-RU","ja-JP","ko-KR","zh-CN","it-IT","nl-NL","tr-TR","id-ID","vi-VN","th-TH").contains(lang)) return;
      prefs.edit().putString(JarvisPrefs.LANGUAGE, lang).putBoolean(JarvisPrefs.LANGUAGE_SELECTED, true).apply();
      nativeSpeechLang = null;
      runOnUiThread(() -> emit(json("type", "state", "state", state())));
    }
    @JavascriptInterface public void setOnboardingCompleted(boolean completed) {
      prefs.edit().putBoolean(JarvisPrefs.ONBOARDING_COMPLETED, completed).apply();
    }
    @JavascriptInterface public void configure(String raw) {
      configureSettings(raw, false);
    }
    @JavascriptInterface public void checkConnection(String raw) {
      configureSettings(raw, true);
    }
    private boolean isExplicitInvalidKeyError(Exception err) {
      if (!(err instanceof GeminiAccess.Failure)) return false;
      GeminiAccess.Failure f = (GeminiAccess.Failure) err;
      String c = f.code == null ? "" : f.code;
      return f.status == 401 || f.status == 403
        || "KEY_FORMAT_INVALID".equals(c)
        || "API_KEY_INVALID".equals(c)
        || "API_KEY_EXPIRED".equals(c)
        || "API_KEY_LEAKED".equals(c)
        || "API_KEY_SERVICE_BLOCKED".equals(c)
        || "SERVICE_DISABLED".equals(c)
        || "CONSUMER_SUSPENDED".equals(c)
        || "ACCOUNT_STATE_INVALID".equals(c);
    }

    private void configureSettings(String raw, boolean checkOnly) {
      try {
        // Settings load is a migration point too (old installs, restored prefs).
        JarvisPrefs.normalizeGeminiOnly(MainActivity.this);
        JSONObject input = new JSONObject(raw);
        String rawModel = input.optString("model", "").trim();
        // A non-Gemini model name from old UI state/prefs is ignored and
        // resets to the Gemini default instead of being sent anywhere.
        final String requestedModel = isGeminiModel(rawModel) ? normalizeGeminiModel(rawModel) : "";
        String rawLiveModel = input.optString("liveModel", prefs.getString("liveModel", "gemini-3.1-flash-live-preview")).trim();
        final String liveModel = isGeminiModel(rawLiveModel) ? rawLiveModel : "gemini-3.1-flash-live-preview";
        String quality = input.optString("quality", "low");
        if (!Arrays.asList("low", "balanced", "high").contains(quality)) throw new Exception("Invalid graphics preset.");
        String language = input.optString("language", JarvisPrefs.language(MainActivity.this));
        if (!Arrays.asList("en-IN","en-US","bn-IN","hi-IN","ta-IN","te-IN","mr-IN","gu-IN","kn-IN","ml-IN","pa-IN","or-IN","as-IN","ur-IN","es-ES","fr-FR","de-DE","ar-SA","pt-BR","ru-RU","ja-JP","ko-KR","zh-CN","it-IT","nl-NL","tr-TR","id-ID","vi-VN","th-TH").contains(language)) throw new Exception("Invalid language.");
        final String key = GeminiAccess.sanitizeKey(input.optString("key", ""));
        final int token = settingsGeneration.incrementAndGet();
        emit(json("type", "settings", "status", "checking", "message",
          checkOnly ? "Checking Gemini API key and model…"
            : key.isEmpty() ? "Saving settings…"
            : "Verifying Gemini API key…"));

        settingsNetwork.execute(() -> {
          try {
            if (settingsGeneration.get() != token) return;
            String existingKey = geminiKeyOrEmpty();
            String networkStatus = NetworkDiagnostics.status(MainActivity.this);
            String keyToCheck = !key.isEmpty() ? key : (checkOnly ? existingKey : "");

            if (checkOnly && keyToCheck.isEmpty()) {
              throw new GeminiAccess.Failure("KEY_MISSING", 0,
                "Settings-এ আপনার Gemini API key দিন। / Add your Gemini API key in Settings before checking.");
            }
            if (checkOnly && "offline".equals(networkStatus)) {
              throw new GeminiAccess.Failure("NO_INTERNET", 0, "No internet connection is available. Connect to Wi-Fi or mobile data, then retry.");
            }
            if (checkOnly && "captive_portal".equals(networkStatus)) {
              throw new GeminiAccess.Failure("CAPTIVE_PORTAL", 0, "The network requires a sign-in before internet access. Sign in, then retry.");
            }

            GeminiAccess.VerificationResult result = null;
            GeminiAccess.Failure failure = null;
            boolean transientSave = false;
            if (!keyToCheck.isEmpty()) {
              if (!GeminiAccess.isGeminiKey(keyToCheck)) {
                // Never send a non-Gemini key anywhere; ask for a Gemini key.
                failure = new GeminiAccess.Failure("KEY_FORMAT_INVALID", 0,
                  "এটা Gemini API key মনে হচ্ছে না। Settings-এ Google AI Studio-র Gemini key (AIza… / AQ.…) দিন।"
                    + " / That does not look like a Gemini API key. Add a Gemini key from Google AI Studio in Settings.");
              } else if (!"offline".equals(networkStatus) && !"captive_portal".equals(networkStatus)) {
                try {
                  result = gemini.verifyAndDetectModel(keyToCheck, requestedModel, connection -> {
                    settingsConnection = connection;
                    if (connection != null && settingsGeneration.get() != token) connection.disconnect();
                  });
                } catch (Exception e) {
                  failure = e instanceof GeminiAccess.Failure ? (GeminiAccess.Failure) e
                    : new GeminiAccess.Failure("CONNECTION_FAILED", 0, e.getMessage() == null ? "Could not verify the Gemini key." : e.getMessage());
                  if (!checkOnly && !isExplicitInvalidKeyError(failure)) transientSave = true;
                }
              } else if (!checkOnly) {
                // Offline during save: a Gemini-format key still persists safely.
                transientSave = true;
              }
            }

            if (checkOnly && result == null) {
              throw failure != null ? failure
                : new GeminiAccess.Failure("CONNECTION_FAILED", 0, "Could not verify the Gemini key.");
            }

            boolean saveKeyNow = !checkOnly && !key.isEmpty() && (result != null || transientSave);
            if (!checkOnly && !key.isEmpty() && !saveKeyNow) {
              throw failure != null ? failure
                : new GeminiAccess.Failure("API_KEY_INVALID", 401, "The entered Gemini key could not be validated.");
            }

            List<String> savedSummary = new ArrayList<>();
            synchronized (settingsLock) {
              if (settingsGeneration.get() != token) return;
              SharedPreferences.Editor edit = prefs.edit();
              if (!checkOnly) {
                edit.putString("quality", quality)
                  .putString(JarvisPrefs.LANGUAGE, language).putBoolean(JarvisPrefs.LANGUAGE_SELECTED, true)
                  .putBoolean("spokenReplies", input.optBoolean("spokenReplies", false))
                  .putString("liveModel", liveModel)
                  .putString("provider", GeminiAccess.PROVIDER_GEMINI);
                if (saveKeyNow) {
                  String model = result != null ? normalizeGeminiModel(result.model)
                    : (!requestedModel.isEmpty() ? requestedModel : GeminiAccess.DEFAULT_GEMINI_MODEL);
                  writeKey(edit, key);
                  edit.putString("model", model)
                    .remove("keyErrorCode").remove("providerErrorCode");
                  if (result != null) {
                    edit.putLong("keyVerifiedAt", System.currentTimeMillis()).putString("verifiedModel", model);
                  } else {
                    edit.putLong("keyVerifiedAt", 0);
                  }
                  savedSummary.add("Google Gemini" + (result != null ? " ✓" : " (saved offline)"));
                } else if (!requestedModel.isEmpty() && !existingKey.isEmpty()) {
                  edit.putString("model", requestedModel);
                } else if (!isGeminiModel(prefs.getString("model", ""))) {
                  edit.putString("model", GeminiAccess.DEFAULT_GEMINI_MODEL);
                }
              } else if (result != null && key.isEmpty()) {
                String model = normalizeGeminiModel(result.model);
                edit.putString("model", model)
                  .putString("provider", GeminiAccess.PROVIDER_GEMINI)
                  .putLong("keyVerifiedAt", System.currentTimeMillis())
                  .putString("verifiedModel", model)
                  .remove("keyErrorCode").remove("providerErrorCode");
              }
              if (!edit.commit()) throw new Exception("The settings could not be saved on this device.");
              if (!checkOnly) nativeSpeechLang = null; // new language selection is tried first
            }

            if (result != null && result.availableModels != null && !result.availableModels.isEmpty()) {
              List<String> discovered = new ArrayList<>();
              for (String m : result.availableModels) if (isGeminiModel(m)) discovered.add(m.trim());
              if (!discovered.isEmpty()) JarvisPrefs.saveGeminiDiscoveredModels(MainActivity.this, discovered);
            }

            String okMessage;
            if (!savedSummary.isEmpty()) {
              okMessage = String.join(" · ", savedSummary) + " — Saved.";
            } else if (checkOnly && result != null) {
              okMessage = "Google Gemini verified · Model: " + normalizeGeminiModel(result.model);
            } else {
              okMessage = "Settings saved.";
            }
            if (settingsGeneration.get() == token) {
              emit(json("type", "settings", "status", checkOnly ? "checked" : "saved", "state", state(),
                "network", networkStatus, "message", okMessage));
            }
          } catch (Exception failure) {
            if (settingsGeneration.get() == token) {
              GeminiAccess.Failure issue = failure instanceof GeminiAccess.Failure ? (GeminiAccess.Failure) failure : null;
              emit(json("type", "settings", "status", "error", "code", issue == null ? "CONNECTION_FAILED" : issue.code,
                "network", NetworkDiagnostics.status(MainActivity.this),
                "state", state(),
                "message", issue == null ? "Could not reach Gemini. Check internet, DNS and your Gemini API key, then retry." : issue.getMessage()));
            }
          }
        });
      } catch (Exception e) { emit(json("type", "settings", "status", "error", "code", "SETTINGS_INVALID", "message", "Check the Gemini model, graphics, language and key fields. Previous settings were kept.")); }
    }
    @JavascriptInterface public void chat(String text, String id) { startChat(text, id); }
    @JavascriptInterface public String startCodingJob(String title, String spec, String draft, String mode) {
      return launchBackgroundCoding(title, spec, draft, mode);
    }
    @JavascriptInterface public String retryCodingJob() {
      String t, s, d, m;
      synchronized (codingLock) {
        t = lastCodingTitle; s = lastCodingSpec; d = lastCodingDraft; m = lastCodingMode;
      }
      if ((s == null || s.isEmpty()) && (d == null || d.isEmpty())) return "";
      return launchBackgroundCoding(t, s, d, m);
    }
    @JavascriptInterface public void cancelCodingJob() {
      cancelBackgroundCoding();
    }
    @JavascriptInterface public void cancel() {
      generation.incrementAndGet();
      HttpsURLConnection connection = activeConnection; if (connection != null) connection.disconnect();
      cancelActionWaiters();
      String current;
      synchronized (chatLock) { current = activeTaskId; activeTaskId = null; busy = false; }
      AiTaskStore.Task task = current == null ? AiTaskStore.get(MainActivity.this).latestPending() : AiTaskStore.get(MainActivity.this).find(current);
      AiTaskCoordinator.cancel(MainActivity.this, task);
      AiTaskCoordinator.endForeground(current);
      if (!codingActive) stopService(new Intent(MainActivity.this, AiTaskForegroundService.class));
    }
    @JavascriptInterface public void startLive(String id) {
      startLiveInternal(id, false);
    }
    @JavascriptInterface public void startLiveNative(String id) {
      startLiveInternal(id, true);
    }
    private void startLiveInternal(String id, boolean forceNative) {
      if (id == null || !id.matches("[A-Za-z0-9-]{1,80}")) return;
      runOnUiThread(() -> {
        if (PhoneCallGuard.isCarrierCallActive()) {
          // Never fight a real phone call for the microphone.
          emit(json("type", "live-error", "id", id, "message", "A phone call is in progress. End the call first, then talk to VJ."));
          return;
        }
        LiveVoiceService.claimSession();
        cancelLive(false, false);
        if (!foreground) {
          LiveVoiceService.releaseClaim();
          emit(json("type", "live-error", "id", id, "message", "Open Vishal Jarvis to start live voice."));
          return;
        }
        currentLiveId = id;
        ArrayList<String> needed = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) needed.add(Manifest.permission.RECORD_AUDIO);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) needed.add(Manifest.permission.POST_NOTIFICATIONS);
        if (!needed.isEmpty()) {
          pendingLiveId = id;
          pendingLiveNative = forceNative;
          requestPermissions(needed.toArray(new String[0]), MICROPHONE_REQUEST);
        } else {
          provisionLive(id, false, forceNative);
        }
      });
    }
    @JavascriptInterface public void mobileAction(String id,String name,String args) {
      if(args==null||args.length()>120000)return;
      runOnUiThread(()->{
        String act="";
        try{act=new JSONObject(args).optString("action","");}catch(JSONException ignored){}
        boolean bgSafe=Arrays.asList("device_status","get_weather","daily_briefing","read_notifications","clear_notifications","read_calendar","set_reminder","list_reminders","cancel_reminder","save_note","list_notes","delete_note","set_flashlight","set_volume","media_control","set_busy_mode","reply_notification","ring_phone","sim_info","list_apps","copy_text","lock_screen","research_knowledge","read_screen","screen_action","open_canvas","open_3d_model","vault_save","vault_query","vault_update","proactive_control","mute_voice","mcp_tool").contains(act);
        if(!foreground&&!LiveVoiceService.running&&!LiveVoiceService.overlayVisible&&!(allowBackgroundLive&&bgSafe)){emit(json("type","mobile-action-result","id",id,"result",json("status","permission_required","message","Bring Vishal Jarvis back to the front, or allow Floating controls in Settings → Permissions, so it can switch apps for you.")));return;}
        if(isFinishing()){emit(json("type","mobile-action-result","id",id,"result",json("status","unavailable","message","Vishal Jarvis is closing. Open it again and repeat the request.")));return;}
        if(!foreground&&"send_message".equals(act)){
          if(pendingUiAction!=null){emit(json("type","mobile-action-result","id",id,"result",json("status","busy","message","Finish the current recipient selection first.")));return;}
          pendingUiAction=()->mobileActions.execute(id,name,args);startActivity(new Intent(MainActivity.this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));return;
        }
        mobileActions.execute(id,name,args);
      });
    }
    @JavascriptInterface public void cancelMobileAction(String id){if(id!=null)runOnUiThread(()->mobileActions.cancel(id));}
    @JavascriptInterface public void openFloatingSettings(){runOnUiThread(()->startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName()))));}
    @JavascriptInterface public void endLive() {
      runOnUiThread(() -> {
        // User hangup (in-app X): play the hangup chime directly (cancelLive
        // stopService() would destroy the service before a queued STOP intent
        // could run end()). Island/notification/Telecom hangup plays it in
        // LiveVoiceService.end() instead, so it sounds exactly once either way.
        if (LiveVoiceService.running || currentLiveId != null || nativeLiveActive) {
          LiveChime.playEnd(MainActivity.this);
        }
        cancelLive();
      });
    }
    /** Mic mute toggle from the Voice Live screen (native recognizer + capture). */
    @JavascriptInterface public void setLiveMuted(boolean muted) { setLivePaused(muted, false); }
    @JavascriptInterface public void renewLive(String id) {
      if (id == null || !id.matches("[A-Za-z0-9-]{1,80}")) return;
      runOnUiThread(() -> {
        if (currentLiveId == null) return;
        // A reconnect is still a live call: re-claim the session and keep the
        // wake-word recognizer paused, or it can grab the mic (and beep)
        // in the gap between the dropped socket and the renewed token.
        LiveVoiceService.claimSession();
        currentLiveId = id;
        provisionLive(id, true);
      });
    }
    @JavascriptInterface public String startNativeCapture() {
      try {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
          return json("ok", false, "message", "Microphone permission was denied.").toString();
        }
        boolean ok = audioCapture != null && audioCapture.start();
        JSONObject diagnostics = audioCapture == null ? json("ok", false) : audioCapture.diagnostics();
        diagnostics.put("ok", ok);
        return diagnostics.toString();
      } catch (Exception error) {
        return json("ok", false, "message", "Native microphone capture could not start.").toString();
      }
    }
    @JavascriptInterface public void stopNativeCapture() { if (audioCapture != null) audioCapture.stop(); }
    @JavascriptInterface public String audioDiagnostics() { return audioCapture == null ? "{}" : audioCapture.diagnostics().toString(); }
    @JavascriptInterface public void speak(String text) { speakText(text); }
    @JavascriptInterface public void stopSpeech() { if (tts != null) tts.stop(); AiTaskEvents.speaking = false; emit(json("type", "speech", "active", false)); }
    @JavascriptInterface public void clearKey() {
      cancel(); AiTaskCoordinator.cancelAll(MainActivity.this);
      synchronized (settingsLock) {
        settingsGeneration.incrementAndGet();
        HttpsURLConnection connection = settingsConnection; if (connection != null) connection.disconnect();
        prefs.edit()
          .remove("keyCipher").remove("keyIv").remove("keyVerifiedAt").remove("verifiedModel")
          .remove("keyErrorCode").remove("providerErrorCode")
          .putString("provider", GeminiAccess.PROVIDER_GEMINI)
          .putString("model", normalizeGeminiModel(prefs.getString("model", GeminiAccess.DEFAULT_GEMINI_MODEL)))
          .commit();
      }
      emit(json("type", "settings", "status", "cleared", "state", state(), "message", "Saved Gemini API key removed."));
    }
    @JavascriptInterface public void clearHistory() { cancel(); AiTaskCoordinator.cancelAll(MainActivity.this); AiTaskStore.get(MainActivity.this).clearHistory(); }
    @JavascriptInterface public String listChats() { return ChatSessions.listJson(MainActivity.this); }
    @JavascriptInterface public String listMacros() { return MacroStore.all(MainActivity.this).toString(); }
    @JavascriptInterface public void replayMacro(int index) { MacroStore.replay(MainActivity.this, index); }
    @JavascriptInterface public String newChat() { cancel(); return ChatSessions.newChat(MainActivity.this); }
    @JavascriptInterface public String openChat(String id) { cancel(); return ChatSessions.openChat(MainActivity.this, id); }
    @JavascriptInterface public String deleteChat(String id) { return ChatSessions.deleteChat(MainActivity.this, id); }
    @JavascriptInterface public void appendLiveTurn(String role, String text) { ChatSessions.appendTurn(MainActivity.this, role, text); }
    @JavascriptInterface public void saveProfile(String json) { ChatSessions.saveProfile(MainActivity.this, json); }
    @JavascriptInterface public void openSettings() { runOnUiThread(() -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())))); }
    @JavascriptInterface public String rememberFact(String text) {
      boolean saved = addFact(text);
      String message = saved ? "Saved to memory." : "That fact was not saved. Keep it under 240 characters and never store passwords, OTPs or keys.";
      emit(json("type", "memory", "status", saved ? "saved" : "rejected", "state", state(), "message", message));
      return json("status", saved ? "saved" : "rejected", "message", message).toString();
    }
    @JavascriptInterface public void deleteFact(String id) {
      boolean removed = removeFact(id);
      emit(json("type", "memory", "status", removed ? "deleted" : "unchanged", "state", state(), "message", removed ? "Memory updated." : "That memory entry was already gone."));
    }
    @JavascriptInterface public void clearMemory() {
      MemoryStore.clear(MainActivity.this);
      emit(json("type", "memory", "status", "cleared", "state", state(), "message", "All remembered facts were deleted."));
    }
    @JavascriptInterface public String saveVaultItem(String rawJson) {
      try {
        JSONObject rec = KnowledgeVaultStore.save(MainActivity.this, new JSONObject(rawJson));
        emit(json("type", "memory", "status", "vault_saved", "state", state(), "message", "Saved to Super-Memory Vault."));
        return json("ok", true, "record", rec).toString();
      } catch (Exception e) {
        String msg = e.getMessage() == null ? "Could not save vault item." : e.getMessage();
        emit(json("type", "memory", "status", "rejected", "state", state(), "message", msg));
        return json("ok", false, "message", msg).toString();
      }
    }
    @JavascriptInterface public void deleteVaultItem(String id) {
      boolean removed = KnowledgeVaultStore.remove(MainActivity.this, id);
      emit(json("type", "memory", "status", removed ? "vault_updated" : "unchanged", "state", state(), "message", removed ? "Vault entry deleted." : "Entry already gone."));
    }
    @JavascriptInterface public void toggleVaultStatus(String id, String status) {
      boolean ok = KnowledgeVaultStore.updateStatus(MainActivity.this, id, status);
      emit(json("type", "memory", "status", ok ? "vault_updated" : "unchanged", "state", state(), "message", ok ? "Vault updated." : "Entry not found."));
    }
    @JavascriptInterface public void setProactiveMode(boolean enabled) {
      prefs.edit().putBoolean(JarvisPrefs.PROACTIVE_MODE, enabled).apply();
      emit(json("type", "state", "state", state()));
    }
    @JavascriptInterface public String saveWifiNetwork(String rawJson) {
      try {
        JSONObject req = new JSONObject(rawJson == null ? "{}" : rawJson);
        String qrText = req.optString("qrText", "").trim();
        String ssid = req.optString("ssid", "").trim();
        String password = req.optString("password", "");
        String security = req.optString("security", "WPA2");
        String label = req.optString("label", "").trim();
        if (!qrText.isEmpty()) {
          JSONObject parsed = WifiVaultStore.parseWifiQr(qrText);
          if (parsed == null) {
            String msg = "সঠিক Wi-Fi QR টেক্সট দাও (যেমন WIFI:T:WPA;S:MyWifi;P:MyPass;;)।";
            emit(json("type", "wifi-vault", "status", "rejected", "state", state(), "message", msg));
            return json("ok", false, "message", msg).toString();
          }
          ssid = parsed.optString("ssid", ssid);
          password = parsed.optString("password", password);
          security = parsed.optString("security", security);
        }
        JSONObject saved = WifiVaultStore.save(MainActivity.this, ssid, password, security, label);
        String msg = "“" + saved.optString("ssid") + "” Wi-Fi Vault-এ নিরাপদে সেভ হয়েছে।";
        emit(json("type", "wifi-vault", "status", "wifi_vault_updated", "state", state(), "message", msg));
        return json("ok", true, "network", saved, "message", msg).toString();
      } catch (Exception e) {
        String msg = e.getMessage() == null ? "Wi-Fi সেভ করা যায়নি।" : e.getMessage();
        emit(json("type", "wifi-vault", "status", "rejected", "state", state(), "message", msg));
        return json("ok", false, "message", msg).toString();
      }
    }
    @JavascriptInterface public void revealWifiPassword(String idOrSsid) {
      runOnUiThread(() -> {
        WifiVaultStore.WifiEntry entry = WifiVaultStore.find(MainActivity.this, idOrSsid);
        if (entry == null) {
          emit(json("type", "wifi-vault", "status", "not_found", "state", state(), "message", "ওই Wi-Fi নেটওয়ার্কটি পাওয়া যায়নি।"));
          return;
        }
        SecureGate.ask(MainActivity.this, "Unlock Wi-Fi password for " + entry.ssid, new SecureGate.Done() {
          @Override public void allowed() {
            try {
              emit(json("type", "wifi-revealed", "entry", entry.toRevealedJson(), "state", state()));
            } catch (Exception ignored) {
              emit(json("type", "wifi-vault", "status", "failed", "state", state(), "message", "পাসওয়ার্ড ডিক্রিপ্ট করা যায়নি।"));
            }
          }
          @Override public void denied(String message) {
            emit(json("type", "wifi-vault", "status", "denied", "state", state(), "message", "স্ক্রিন লক / ফিঙ্গারপ্রিন্ট যাচাই করা হয়নি।"));
          }
        });
      });
    }
    @JavascriptInterface public void connectWifiNetwork(String idOrSsid) {
      runOnUiThread(() -> {
        WifiVaultStore.WifiEntry entry = WifiVaultStore.find(MainActivity.this, idOrSsid);
        try {
          JSONObject res = WifiVaultStore.connectNetwork(MainActivity.this, entry);
          emit(json("type", "wifi-vault", "status", res.optString("status", "wifi_connecting"), "state", state(), "message", res.optString("message", "")));
        } catch (Exception e) {
          emit(json("type", "wifi-vault", "status", "failed", "state", state(), "message", "Wi-Fi রিকানেক্ট করা যায়নি।"));
        }
      });
    }
    @JavascriptInterface public void deleteWifiNetwork(String idOrSsid) {
      boolean removed = WifiVaultStore.remove(MainActivity.this, idOrSsid);
      emit(json("type", "wifi-vault", "status", removed ? "wifi_vault_updated" : "unchanged", "state", state(),
        "message", removed ? "Wi-Fi নেটওয়ার্কটি মুছে ফেলা হয়েছে।" : "নেটওয়ার্কটি আগেই মুছে গেছে।"));
    }
    @JavascriptInterface public void openSystemWifiSettings() {
      runOnUiThread(() -> WifiVaultStore.openSystemWifiSettings(MainActivity.this));
    }
    @JavascriptInterface public void copyText(String text) {
      String body = text == null ? "" : text;
      if (body.isEmpty() || body.length() > 20000) return;
      runOnUiThread(() -> {
        try {
          android.content.ClipboardManager clipboard = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
          clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Vishal Jarvis", body));
          emit(json("type", "clipboard", "status", "copied", "message", "Copied to the clipboard."));
        } catch (RuntimeException failure) {
          emit(json("type", "clipboard", "status", "failed", "message", "Android blocked clipboard access."));
        }
      });
    }
    @JavascriptInterface public void shareText(String text) {
      String body = text == null ? "" : text;
      if (body.isEmpty() || body.length() > 4000) return;
      final String id = "share-" + UUID.randomUUID();
      runOnUiThread(() -> mobileActions.execute(id, "mobile_action", json("action", "share_text", "text", body).toString()));
    }
    @JavascriptInterface public void setTextScale(int percent) {
      int size = Math.max(85, Math.min(140, percent));
      prefs.edit().putInt("textScale", size).apply();
      runOnUiThread(() -> { if (web != null) web.getSettings().setTextZoom(size); });
    }
    @JavascriptInterface public void setVoiceVolume(int percent) {
      int clamped = Math.max(0, Math.min(250, percent));
      prefs.edit().putInt("voiceVolume", clamped).apply();
      runOnUiThread(() -> applyDeviceVoiceVolume(clamped));
    }
    @JavascriptInterface public void setSystemBarTheme(boolean light) {
      runOnUiThread(() -> applySystemBarTheme(light));
    }
    @JavascriptInterface public void exportTranscript() {
      runOnUiThread(() -> {
        try {
          TranscriptExport.create(MainActivity.this);
          Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("text/plain").putExtra(Intent.EXTRA_TITLE, "Vishal-Jarvis-conversation.txt");
          startActivityForResult(intent, EXPORT_TRANSCRIPT_REQUEST);
        } catch (Exception e) { error("export", e instanceof IllegalStateException ? e.getMessage() : "Could not create the transcript.", null); }
      });
    }
    @JavascriptInterface public String stageCanvasHtml(String html) {
      if (html == null || html.trim().isEmpty() || html.length() > 260000) return "";
      return MainActivity.this.stageCanvasHtml(html);
    }
    @JavascriptInterface public void saveCanvasPng(String dataUrl, String filename) {
      if (dataUrl == null || !dataUrl.startsWith("data:image/png;base64,")) return;
      String b64 = dataUrl.substring("data:image/png;base64,".length());
      if (b64.isEmpty() || b64.length() > 16_000_000) return;
      try {
        byte[] decoded = Base64.decode(b64, Base64.DEFAULT);
        if (decoded == null || decoded.length < 16 || decoded.length > 12_000_000) return;
        String safeName = (filename == null ? "jarvis-3d-render.png" : filename).replaceAll("[^A-Za-z0-9._-]", "_");
        if (!safeName.toLowerCase(Locale.ROOT).endsWith(".png")) safeName += ".png";
        pendingExportPng = decoded;
        pendingExportPngName = safeName;
        final String finalName = safeName;
        runOnUiThread(() -> {
          try {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
              .setType("image/png").putExtra(Intent.EXTRA_TITLE, finalName);
            startActivityForResult(intent, EXPORT_PNG_REQUEST);
          } catch (Exception e) {
            pendingExportPng = null;
            error("export", "Could not open PNG save picker.", null);
          }
        });
      } catch (Exception ignored) {
        error("export", "Invalid screenshot image data.", null);
      }
    }
    @JavascriptInterface public void saveCanvasVideo(String dataUrl, String filename) {
      if (dataUrl == null || (!dataUrl.startsWith("data:video/") && !dataUrl.startsWith("data:application/octet-stream"))) return;
      int comma = dataUrl.indexOf(";base64,");
      if (comma < 0) return;
      String mime = dataUrl.substring(5, comma).toLowerCase(Locale.ROOT);
      if (!mime.startsWith("video/")) mime = "video/webm";
      String b64 = dataUrl.substring(comma + 8);
      if (b64.isEmpty() || b64.length() > 36_000_000) {
        error("export", "Recorded 360° video is too large—try a 5-10 second clip.", null);
        return;
      }
      try {
        byte[] decoded = Base64.decode(b64, Base64.DEFAULT);
        if (decoded == null || decoded.length < 64) return;
        String ext = mime.contains("mp4") ? ".mp4" : ".webm";
        String safeName = (filename == null ? "jarvis-360-render" + ext : filename).replaceAll("[^A-Za-z0-9._-]", "_");
        if (!safeName.toLowerCase(Locale.ROOT).endsWith(".webm") && !safeName.toLowerCase(Locale.ROOT).endsWith(".mp4")) {
          safeName += ext;
        }
        pendingExportVideo = decoded;
        pendingExportVideoName = safeName;
        final String finalName = safeName;
        final String finalMime = mime;
        runOnUiThread(() -> {
          try {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
              .setType(finalMime).putExtra(Intent.EXTRA_TITLE, finalName);
            startActivityForResult(intent, EXPORT_VIDEO_REQUEST);
          } catch (Exception e) {
            pendingExportVideo = null;
            error("export", "Could not open video save picker.", null);
          }
        });
      } catch (Exception ignored) {
        error("export", "Invalid recorded video payload.", null);
      }
    }
    @JavascriptInterface public void launchNativeArSceneViewer(String glbUrl, String title) {
      try {
        String safeUrl = Real3DGeneratorClient.validateModelUrl(glbUrl);
        String cleanTitle = title == null || title.trim().isEmpty() ? "Vishal Jarvis 3D AR" : title.trim();
        Uri sceneUri = Uri.parse("https://arvr.google.com/scene-viewer/1.0").buildUpon()
          .appendQueryParameter("file", safeUrl)
          .appendQueryParameter("mode", "ar_preferred")
          .appendQueryParameter("title", cleanTitle)
          .appendQueryParameter("resizable", "true")
          .build();
        runOnUiThread(() -> {
          try {
            Intent sceneIntent = new Intent(Intent.ACTION_VIEW, sceneUri);
            sceneIntent.setPackage("com.google.android.googlequicksearchbox");
            startActivity(sceneIntent);
          } catch (Exception noGoogleApp) {
            try {
              startActivity(new Intent(Intent.ACTION_VIEW, sceneUri));
            } catch (Exception noBrowser) {
              emit(json("type", "clipboard", "message", "ARCore Scene Viewer পাওয়া যায়নি—In-App Live Camera AR Vision ব্যবহার করো!"));
            }
          }
        });
      } catch (Exception e) {
        emit(json("type", "clipboard", "message", e.getMessage() == null ? "Valid HTTPS .GLB URL required for Native AR." : e.getMessage()));
      }
    }
    @JavascriptInterface public String stageCanvasPython(String code) {
      if (code == null || code.trim().isEmpty() || code.length() > 80000) return "";
      return MainActivity.this.stageCanvasPython(code);
    }
    @JavascriptInterface public void openMapLibre(String place) {
      runOnUiThread(() -> {
        try {
          startActivity(MapLibreActivity.createIntent(MainActivity.this, place == null ? "" : place.trim(), Double.NaN, Double.NaN, 13.5, 48.0));
        } catch (RuntimeException ignored) {
          error("map", "Could not open 3D Map.", null);
        }
      });
    }
    @JavascriptInterface public String saveMcpServer(String rawJson) {
      try {
        JSONObject req = new JSONObject(rawJson == null ? "{}" : rawJson);
        String name = req.optString("name", "").trim();
        String url = req.optString("url", "").trim();
        String token = req.optString("token", "").trim();
        JSONObject saved = McpClientManager.saveServer(MainActivity.this, name, url, token);
        String msg = "MCP server “" + saved.optString("name") + "” saved securely.";
        emit(json("type", "mcp-servers", "status", "saved", "state", state(), "message", msg));
        return json("ok", true, "server", saved, "message", msg).toString();
      } catch (Exception e) {
        String msg = e.getMessage() == null ? "Could not save MCP server." : e.getMessage();
        emit(json("type", "mcp-servers", "status", "rejected", "state", state(), "message", msg));
        return json("ok", false, "message", msg).toString();
      }
    }
    @JavascriptInterface public void deleteMcpServer(String idOrName) {
      boolean removed = McpClientManager.removeServer(MainActivity.this, idOrName);
      emit(json("type", "mcp-servers", "status", removed ? "deleted" : "unchanged", "state", state(),
        "message", removed ? "MCP server removed." : "Server already removed."));
    }
    @JavascriptInterface public void discoverMcpTools(String idOrName) {
      settingsNetwork.execute(() -> {
        JSONObject res = McpClientManager.discoverTools(MainActivity.this, idOrName);
        emit(json("type", "mcp-tools", "result", res, "state", state()));
      });
    }
    @JavascriptInterface public void callMcpTool(String rawJson) {
      settingsNetwork.execute(() -> {
        try {
          JSONObject req = new JSONObject(rawJson == null ? "{}" : rawJson);
          JSONObject res = McpClientManager.callTool(MainActivity.this,
            req.optString("server", ""), req.optString("tool", ""), req.optString("arguments", "{}"));
          emit(json("type", "mcp-call-result", "result", res));
        } catch (Exception e) {
          emit(json("type", "mcp-call-result", "result", json("ok", false, "message", "Invalid MCP call payload.")));
        }
      });
    }
    @JavascriptInterface public String connectGitHubMcpPreset(String token) {
      try {
        JSONObject saved = McpClientManager.connectGitHubOfficialPreset(MainActivity.this, token);
        String msg = "GitHub Official MCP (api.githubcopilot.com/mcp) নিরাপদে কানেক্ট ও সেভ হয়েছে।";
        emit(json("type", "mcp-servers", "status", "saved", "state", state(), "message", msg));
        return json("ok", true, "server", saved, "message", msg).toString();
      } catch (Exception e) {
        String msg = e.getMessage() == null ? "Could not save GitHub Official MCP." : e.getMessage();
        emit(json("type", "mcp-servers", "status", "rejected", "state", state(), "message", msg));
        return json("ok", false, "message", msg).toString();
      }
    }
    @JavascriptInterface public void studio3dBridgeCall(String reqId, String action, String payloadJson) {
      final String rid = reqId == null ? "" : reqId;
      final String act = action == null ? "" : action.trim().toLowerCase(Locale.ROOT);
      settingsNetwork.execute(() -> {
        JSONObject result;
        try {
          JSONObject p = new JSONObject(payloadJson == null || payloadJson.trim().isEmpty() ? "{}" : payloadJson);
          if ("sketchfab_search".equals(act)) {
            result = Real3DGeneratorClient.searchSketchfab(MainActivity.this, p.optString("query", ""));
          } else if ("sketchfab_glb".equals(act)) {
            result = Real3DGeneratorClient.fetchSketchfabGlb(MainActivity.this, p.optString("uid", ""));
          } else if ("generate_3d".equals(act)) {
            result = Real3DGeneratorClient.resolveAsset(MainActivity.this, p.optString("prompt", ""), p.optString("engine", "auto"));
          } else if ("pubchem_molecule".equals(act)) {
            result = Real3DGeneratorClient.fetchPubChemMolecule(p.optString("name", "caffeine"));
          } else {
            result = json("ok", false, "message", "Unknown 3D bridge action: " + act);
          }
        } catch (Exception e) {
          result = json("ok", false, "message", "3D Bridge error: " + (e.getMessage() == null ? "failed" : e.getMessage()));
        }
        emit(json("type", "studio-3d-response", "reqId", rid, "action", act, "result", result));
      });
    }
    @JavascriptInterface public void exportCanvasHtml(String title, String html) {
      if (html == null || html.trim().isEmpty() || html.length() > 160000) return;
      runOnUiThread(() -> {
        try {
          pendingExportHtml = html;
          String slug = (title == null ? "jarvis-app" : title.trim())
            .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
          if (slug.isEmpty()) slug = "jarvis-app";
          Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("text/html").putExtra(Intent.EXTRA_TITLE, slug + ".html");
          startActivityForResult(intent, EXPORT_HTML_REQUEST);
        } catch (Exception e) { error("export", "Could not save the HTML file.", null); }
      });
    }
    @JavascriptInterface public void exportCanvasZip(String title, String html) {
      if (html == null || html.trim().isEmpty() || html.length() > 160000) return;
      runOnUiThread(() -> {
        try {
          pendingExportHtml = html;
          pendingExportTitle = title == null ? "Jarvis Studio Project" : title.trim();
          String slug = pendingExportTitle
            .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
          if (slug.isEmpty()) slug = "jarvis-project";
          Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/zip").putExtra(Intent.EXTRA_TITLE, slug + ".zip");
          startActivityForResult(intent, EXPORT_ZIP_REQUEST);
        } catch (Exception e) { error("export", "Could not export the ZIP bundle.", null); }
      });
    }
    @JavascriptInterface public void shareTranscript() {
      runOnUiThread(() -> {
        try {
          File shared = TranscriptExport.createShared(MainActivity.this);
          Uri uri = TranscriptProvider.uriFor(shared);
          Intent intent = new Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
          intent.setClipData(android.content.ClipData.newRawUri("Vishal Jarvis transcript", uri));
          startActivity(Intent.createChooser(intent, "Share conversation text file"));
        } catch (Exception e) { error("export", e instanceof IllegalStateException ? e.getMessage() : "Could not share the transcript.", null); }
      });
    }
    @JavascriptInterface public void pickImage() {
      runOnUiThread(() -> new AlertDialog.Builder(MainActivity.this).setTitle("Show Jarvis a photo")
        .setItems(new CharSequence[]{"Take a photo", "Choose from gallery"}, (d, which) -> {
          if (which == 0) {
            if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) launchCamera();
            else requestPermissions(new String[]{Manifest.permission.CAMERA}, CAMERA_FOR_PHOTO_REQUEST);
          } else launchGallery();
        }).setNegativeButton("Cancel", null).show());
    }
    @JavascriptInterface public void openCamera() {
      runOnUiThread(() -> {
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) launchCamera();
        else requestPermissions(new String[]{Manifest.permission.CAMERA}, CAMERA_FOR_PHOTO_REQUEST);
      });
    }
    @JavascriptInterface public void pickFile() {
      runOnUiThread(() -> launchFilePicker());
    }
    @JavascriptInterface public void clearImage() { ImageAttachment.clear(); }
    @JavascriptInterface public void clearFile() { FileAttachment.clear(); }
    @JavascriptInterface public String selectGeminiModel(String rawModel) {
      String model = normalizeGeminiModel(rawModel);
      prefs.edit()
        .putString("model", model)
        .putString("provider", GeminiAccess.PROVIDER_GEMINI)
        .commit();
      String label = geminiModelLabel(model);
      emit(json("type", "model-active", "model", model, "label", label));
      emit(json("type", "state", "state", state()));
      return json("ok", true, "model", model, "label", label).toString();
    }
    @JavascriptInterface public void refreshGeminiModels() {
      settingsNetwork.execute(() -> {
        String key = geminiKeyOrEmpty();
        if (key.isEmpty()) {
          emit(json("type", "gemini-models", "ok", false,
            "message", "আগে Settings-এ Gemini API key সেভ করো। / Save your Gemini API key in Settings first to sync Gemini models."));
          return;
        }
        try {
          GeminiAccess.VerificationResult result = gemini.verifyAndDetectModel(
            key, normalizeGeminiModel(prefs.getString("model", GeminiAccess.DEFAULT_GEMINI_MODEL)), c -> { });
          List<String> discovered = new ArrayList<>();
          if (result.availableModels != null) {
            for (String m : result.availableModels) if (isGeminiModel(m)) discovered.add(m.trim());
          }
          if (!discovered.isEmpty()) {
            JarvisPrefs.saveGeminiDiscoveredModels(MainActivity.this, discovered);
            emit(json("type", "gemini-models", "ok", true, "count", discovered.size(), "state", state(),
              "message", "Gemini models synced ✓ (" + discovered.size() + ")"));
          } else {
            emit(json("type", "gemini-models", "ok", false, "state", state(),
              "message", "Gemini key verified, but no model list came back."));
          }
        } catch (Exception e) {
          emit(json("type", "gemini-models", "ok", false,
            "message", e instanceof GeminiAccess.Failure ? e.getMessage() : "Could not reach Gemini right now."));
        }
      });
    }
    @JavascriptInterface public void openExternalUrl(String rawUrl) {
      if (rawUrl == null) return;
      String clean = rawUrl.trim();
      try {
        Uri uri = Uri.parse(clean);
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        if (!"https".equals(scheme)) return;
        boolean allowed = host.equals("aistudio.google.com")
          || host.equals("github.com");
        if (!allowed) return;
        runOnUiThread(() -> {
          try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
          } catch (RuntimeException ignored) {
            emit(json("type", "capability", "tools", false, "message", "Could not open browser for " + host));
          }
        });
      } catch (Exception ignored) { }
    }
    @JavascriptInterface public void openProSettings() { runOnUiThread(() -> startActivity(new Intent(MainActivity.this, ProSettingsActivity.class))); }
    @JavascriptInterface public String takeLaunchAction() {
      if (!pendingAutoVoice) return "";
      pendingAutoVoice = false; return "voice";
    }
    @JavascriptInterface public void requestPermission(String name) {
      runOnUiThread(() -> {
        if (name == null) return;
        ArrayList<String> needed = new ArrayList<>();
        if ("microphone".equals(name)) { if (!granted(Manifest.permission.RECORD_AUDIO)) needed.add(Manifest.permission.RECORD_AUDIO); }
        else if ("contacts".equals(name)) { if (!granted(Manifest.permission.READ_CONTACTS)) needed.add(Manifest.permission.READ_CONTACTS); }
        else if ("camera".equals(name)) { if (!granted(Manifest.permission.CAMERA)) needed.add(Manifest.permission.CAMERA); }
        else if ("notifications".equals(name)) { if (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS)) needed.add(Manifest.permission.POST_NOTIFICATIONS); }
        else if ("call".equals(name) || "phone".equals(name)) {
          if (!granted(Manifest.permission.CALL_PHONE)) needed.add(Manifest.permission.CALL_PHONE);
        }
        else if ("sms".equals(name)) {
          if (!granted(Manifest.permission.SEND_SMS)) needed.add(Manifest.permission.SEND_SMS);
        }
        else if ("accessibility".equals(name)) {
          ComponentName sender = new ComponentName(MainActivity.this, MessageAutomationService.class);
          Intent direct = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
          try { direct.putExtra(":settings:fragment_args_key", sender.flattenToString());
            direct.putExtra(":settings:show_fragment_args", android.os.Bundle.EMPTY);
          } catch (RuntimeException ignored) {}
          try { startActivity(direct); }
          catch (RuntimeException e) { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
          emit(json("type", "permissions", "state", state(), "message",
            "Enable “Vishal Jarvis message sender” in Accessibility so the agent can press Send itself."));
          return;
        }
        else if ("overlay".equals(name)) {
          if (!Settings.canDrawOverlays(MainActivity.this)) startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
          return;
        } else return;
        if (needed.isEmpty()) { emit(json("type", "permissions", "state", state(), "message", "That permission is already granted.")); return; }
        requestPermissions(needed.toArray(new String[0]), PERMISSION_REQUEST);
      });
    }
  }

  /** Result of one streamed model round: visible text, raw parts for echo, and tool calls. */
  private static final class Round {
    final StringBuilder text = new StringBuilder();
    final JSONArray parts = new JSONArray();
    final JSONArray calls = new JSONArray();
  }

  /** Bridges a fire-and-forget Android action into the agent loop. */
  private static final class ActionWaiter {
    private final CountDownLatch latch = new CountDownLatch(1);
    private volatile JSONObject value;
    void complete(JSONObject result) { value = result; latch.countDown(); }
  }

  private void askForTaskNotifications() {
    runOnUiThread(() -> {
      if (foreground && Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS)
          && !prefs.getBoolean("askedTaskNotifications", false)) {
        prefs.edit().putBoolean("askedTaskNotifications", true).apply();
        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, TASK_NOTIFICATION_REQUEST);
      }
    });
  }

  private void startChat(String input, String id) {
    String rawText = input == null ? "" : input.trim();
    if (rawText.isEmpty() && (ImageAttachment.hasStaged() || FileAttachment.hasStaged())) {
      rawText = ImageAttachment.hasStaged()
        ? "এই ছবিটা ভালো করে দেখে বিশ্লেষণ করো এবং সাহায্য করো।"
        : "এই অ্যাটাচ করা ফাইলটা পড়ে বিশ্লেষণ করো এবং সাহায্য করো।";
    }
    final String text = rawText;
    if (text.isEmpty() || text.length() > 40000 || id == null || !id.matches("[A-Za-z0-9-]{1,80}")) {
      error("text", "Enter a message between 1 and 40000 characters.", id); return;
    }
    if (!hasGeminiKey()) { error("text", "Settings-এ আপনার Gemini API key দিন। / Add your Gemini API key in Settings.", id); return; }
    synchronized (chatLock) { if (busy) { error("text", "A reply is already running. Stop it or wait.", id); return; } busy = true; }
    ImageAttachment.claim(id);
    FileAttachment.claim(id);
    AiTaskStore store = AiTaskStore.get(this);
    AiTaskStore.Task task;
    try {
      if (store.pendingCount() >= 50) throw new IllegalStateException("Too many pending tasks");
      task = store.enqueue(id, text);
      AiTaskCoordinator.schedule(this, task);
    } catch (Exception failure) {
      AiTaskStore.Task saved = store.find(id); if (saved != null) store.fail(id, "Android could not schedule this task.");
      synchronized (chatLock) { busy = false; }
      error("text", "Android could not save or schedule this task. Please try again.", id); return;
    }
    String networkStatus = NetworkDiagnostics.status(this);
    boolean immediate = foreground && !"offline".equals(networkStatus) && !"captive_portal".equals(networkStatus)
      && AiTaskCoordinator.beginForeground(store, id);
    if (!immediate) {
      askForTaskNotifications();
      synchronized (chatLock) { busy = false; }
      emit(json("type", "queued", "id", id, "message", "Saved. This task will run in the background when the network and Android allow it."));
      return;
    }
    synchronized (chatLock) { activeTaskId = id; }
    final int token = generation.incrementAndGet();
    runOnUiThread(() -> {
      if (id.equals(activeTaskId) && foreground) {
        try { startForegroundService(new Intent(MainActivity.this, AiTaskForegroundService.class)); }
        catch (RuntimeException ignored) { /* The durable job remains scheduled if Android rejects foreground start. */ }
      }
      askForTaskNotifications();
    });
    network.execute(() -> {
      try {
        AiTaskStore.Task current = store.find(id);
        if (current == null) return;
        String answer = new AiAgent(MainActivity.this, id, new AiAgent.Listener() {
          public boolean cancelled() { return generation.get() != token; }
          public void connection(HttpsURLConnection connection) {
            activeConnection = connection;
            if (connection != null && generation.get() != token) connection.disconnect();
          }
          public void event(JSONObject event) { if (generation.get() == token) emit(event); }
          public JSONObject tool(String name, JSONObject args) {
            if (!foreground && !allowBackgroundLive && !LiveVoiceService.running && !LiveVoiceService.overlayVisible && MobileTools.ACTION.equals(name)) {
              return json("status", "permission_required", "message", "Open Vishal Jarvis to perform this phone action. Nothing was done in the background.");
            }
            return runTool(name, args);
          }
        }).run(current);
        if (generation.get() != token) return;
        if (store.complete(id, answer)) {
          AiTaskCoordinator.cancelJobOnly(MainActivity.this, current);
          if (!foreground) AiTaskNotifications.finished(MainActivity.this, current, true);
          emit(json("type", "reply", "id", id, "text", answer));
          if (prefs.getBoolean("spokenReplies", false)) speakText(answer);
        }
      } catch (Exception failure) {
        if (generation.get() == token && !store.isCancelled(id)) {
          if (AiAgent.retryable(failure)) {
            store.requeue(id, AiAgent.safeMessage(failure));
            emit(json("type", "queued", "id", id, "message", "Connection interrupted. Your saved task will retry automatically."));
          } else {
            String message = AiAgent.safeMessage(failure);
            store.fail(id, message); AiTaskCoordinator.cancelJobOnly(MainActivity.this, store.find(id));
            if (failure instanceof GeminiAccess.Failure) {
              GeminiAccess.Failure issue = (GeminiAccess.Failure)failure;
              SharedPreferences.Editor edit = prefs.edit().putString("keyErrorCode", issue.code);
              boolean authError = issue.status == 401 || issue.status == 403
                || "API_KEY_INVALID".equals(issue.code) || "INVALID_KEY".equals(issue.code) || "AUTH_ERROR".equals(issue.code);
              if (authError) edit.putLong("keyVerifiedAt", 0);
              edit.commit();
            }
            AiTaskStore.Task failed = store.find(id);
            if (!foreground && failed != null) AiTaskNotifications.finished(MainActivity.this, failed, false);
            error("text", message, id);
          }
        }
      } finally {
        boolean stop = false;
        synchronized (chatLock) { if (id.equals(activeTaskId)) { activeTaskId = null; busy = false; stop = true; } }
        AiTaskCoordinator.endForeground(id);
        if (stop && !codingActive) stopService(new Intent(MainActivity.this, AiTaskForegroundService.class));
      }
    });
  }

  /**
   * Independent parallel coding/fixing lane so Jarvis can stream live code token-by-token
   * while remaining 100% responsive for voice & chat questions simultaneously and NEVER getting
   * killed by chat turns, voice barge-in, or transient errors.
   */
  private String lastCodingTitle = "", lastCodingSpec = "", lastCodingDraft = "", lastCodingMode = "build";

  private String launchBackgroundCoding(String rawTitle, String rawSpec, String rawDraft, String rawMode) {
    final String jobId = "code-" + UUID.randomUUID();
    final String mode = (rawMode == null || rawMode.trim().isEmpty()) ? "build" : rawMode.trim().toLowerCase(Locale.ROOT);
    final String title = CodeArchitectEngine.deriveTitle(rawSpec, rawTitle);
    final String spec = rawSpec == null ? "" : rawSpec.trim();
    final String draft = rawDraft == null ? "" : rawDraft;
    synchronized (codingLock) {
      lastCodingTitle = title;
      lastCodingSpec = spec;
      lastCodingDraft = draft;
      lastCodingMode = mode;
    }
    if (spec.isEmpty() && draft.isEmpty()) {
      emit(json("type", "code-stream", "phase", "error", "jobId", jobId, "title", title, "message", "No coding prompt provided."));
      return jobId;
    }
    if (!hasGeminiKey()) {
      emit(json("type", "code-stream", "phase", "error", "jobId", jobId, "title", title, "message", "Settings-এ আপনার Gemini API key দিন। / Add your Gemini API key in Settings."));
      return jobId;
    }

    final int myToken = codingGeneration.incrementAndGet();
    HttpsURLConnection oldConn = codingConnection;
    if (oldConn != null) {
      try { oldConn.disconnect(); } catch (Exception ignored) {}
    }
    synchronized (codingLock) {
      codingActive = true;
      codingJobId = jobId;
      codingJobTitle = title;
      codingJobStage = "fix".equals(mode) ? "fixing" : "writing";
      codingJobLines = 0;
    }
    runOnUiThread(() -> {
      try { getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); } catch (RuntimeException ignored) {}
      if (foreground) {
        try { startForegroundService(new Intent(MainActivity.this, AiTaskForegroundService.class)); }
        catch (RuntimeException ignored) {}
      }
    });
    emit(json("type", "code-stream", "phase", "start", "jobId", jobId, "title", title, "mode", mode,
      "stage", codingJobStage, "message", "fix".equals(mode) ? "Auto-Fix চালু হয়েছে — লাইভ কোড স্ট্রিম চলছে…" : "লাইভ কোড লেখা শুরু হয়েছে…"));

    codingExecutor.execute(() -> {
      try {
        String builtHtml = CodeArchitectEngine.buildHtml(
          MainActivity.this, title, spec, draft, mode,
          url -> (HttpsURLConnection) url.openConnection(),
          () -> codingGeneration.get() != myToken || isDestroyed(),
          c -> {
            codingConnection = c;
            if (c != null && codingGeneration.get() != myToken) {
              try { c.disconnect(); } catch (Exception ignored) {}
            }
          },
          new CodeArchitectEngine.StreamObserver() {
            @Override public void onStatus(String stage, String message) {
              if (codingGeneration.get() != myToken) return;
              codingJobStage = stage == null ? "writing" : stage;
              emit(json("type", "code-stream", "phase", "status", "jobId", jobId, "title", title,
                "stage", codingJobStage, "message", message == null ? "" : message));
            }
            @Override public void onChunk(String delta, String fullSoFar) {
              if (codingGeneration.get() != myToken) return;
              int lines = 1;
              for (int i = 0; i < fullSoFar.length(); i++) {
                if (fullSoFar.charAt(i) == '\n') lines++;
              }
              codingJobLines = lines;
              emit(json("type", "code-stream", "phase", "chunk", "jobId", jobId, "title", title,
                "stage", codingJobStage, "delta", delta, "chars", fullSoFar.length(), "lines", lines));
            }
          }
        );
        if (codingGeneration.get() != myToken) return;
        String previewUrl = stageCanvasHtml(builtHtml);
        emit(json("type", "code-stream", "phase", "done", "jobId", jobId, "title", title, "mode", mode,
          "content", builtHtml, "previewUrl", previewUrl, "lines", builtHtml.split("\n", -1).length));
      } catch (InterruptedException cancelled) {
        emit(json("type", "code-stream", "phase", "cancelled", "jobId", jobId, "title", title,
          "message", "Live coding stopped."));
      } catch (Throwable failure) {
        if (codingGeneration.get() != myToken) return;
        String msg;
        if (failure instanceof GeminiAccess.Failure) {
          msg = failure.getMessage();
        } else if (failure instanceof Exception) {
          String base = AiAgent.safeMessage((Exception) failure);
          String kind = failure.getClass().getSimpleName();
          msg = base.contains("could not be completed") ? (base + " (" + kind + ")") : base;
        } else {
          msg = "Memory or runtime interruption while building code. Tap Retry.";
        }
        emit(json("type", "code-stream", "phase", "error", "jobId", jobId, "title", title, "message", msg));
      } finally {
        boolean finishedMine = false;
        synchronized (codingLock) {
          if (jobId.equals(codingJobId)) {
            codingActive = false;
            codingJobId = "";
            codingJobStage = "";
            finishedMine = true;
          }
        }
        if (finishedMine) {
          runOnUiThread(() -> {
            if (!shownOverLock) {
              try { getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); } catch (RuntimeException ignored) {}
            }
          });
          boolean chatRunning;
          synchronized (chatLock) { chatRunning = busy; }
          if (!chatRunning) {
            try { stopService(new Intent(MainActivity.this, AiTaskForegroundService.class)); } catch (RuntimeException ignored) {}
          }
        }
      }
    });
    return jobId;
  }

  private void cancelBackgroundCoding() {
    codingGeneration.incrementAndGet();
    HttpsURLConnection conn = codingConnection;
    codingConnection = null;
    if (conn != null) {
      try { conn.disconnect(); } catch (Exception ignored) {}
    }
    String oldId, oldTitle;
    synchronized (codingLock) {
      oldId = codingJobId;
      oldTitle = codingJobTitle;
      codingActive = false;
      codingJobId = "";
      codingJobStage = "";
    }
    emit(json("type", "code-stream", "phase", "cancelled", "jobId", oldId, "title", oldTitle, "message", "Live coding stopped."));
    runOnUiThread(() -> {
      if (!shownOverLock) {
        try { getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); } catch (RuntimeException ignored) {}
      }
    });
  }

  /** Executes one tool call for the model and always returns a truthful status object. */
  private JSONObject runTool(String name, JSONObject args) {
    if (MobileTools.REMEMBER.equals(name)) {
      boolean saved = addFact(args.optString("fact", ""));
      if (saved) emit(json("type", "memory", "status", "saved", "state", state()));
      return json("status", saved ? "saved" : "rejected", "message", saved
        ? "Saved to long-term memory. It will be available in future conversations."
        : "That fact was not saved. Keep it short and never store passwords, OTPs, card numbers or API keys.");
    }
    if (!MobileTools.ACTION.equals(name)) return json("status", "unsupported", "message", "That tool is not available in the Vishal Jarvis Android app.");
    final String missionId = MissionControl.start(this, "⚙ " + args.optString("action", args.optString("operation", "phone action")), "tool");
    final String actionId = "tool-" + UUID.randomUUID();
    ActionWaiter waiter = new ActionWaiter();
    actionWaiters.put(actionId, waiter);
    try {
      final String payload = args.toString();
      runOnUiThread(() -> {
        if (!foreground && !allowBackgroundLive && !LiveVoiceService.running && !LiveVoiceService.overlayVisible) {
          waiter.complete(json("status", "permission_required", "message", "Open Vishal Jarvis to perform this phone action. Nothing was done in the background."));
        } else {
          mobileActions.execute(actionId, MobileTools.ACTION, payload);
        }
      });
      if (!waiter.latch.await(45, TimeUnit.SECONDS)) {
        // Never leave the action dangling: cancel it so a stale chooser cannot block the next one.
        runOnUiThread(() -> { mobileActions.cancel(actionId); });
        return json("status", "timeout", "message", "That action did not finish in time. If a chooser or permission prompt is open, answer it and ask again.");
      }
      JSONObject result = waiter.value;
      MissionControl.update(this, missionId, result == null ? "failed" : "done",
        result == null ? "No result" : result.optString("message", result.optString("status", "")));
      return result == null ? json("status", "failed", "message", "Android returned no result for that action.") : result;
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      return json("status", "cancelled", "message", "The action was cancelled.");
    } finally {
      actionWaiters.remove(actionId);
    }
  }

  private void applyDeviceVoiceVolume(int percent) {
    try {
      AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
      if (am == null) return;
      double ratio = Math.max(0.0, Math.min(1.0, percent / 160.0));
      int maxMusic = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
      if (maxMusic > 0) {
        int targetMusic = percent <= 0 ? 0 : Math.max(1, (int) Math.round(maxMusic * ratio));
        am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.min(maxMusic, targetMusic), 0);
      }
      int maxCall = am.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL);
      if (maxCall > 0 && am.getMode() == AudioManager.MODE_IN_COMMUNICATION) {
        int targetCall = Math.max(1, (int) Math.round(maxCall * Math.max(0.35, ratio)));
        am.setStreamVolume(AudioManager.STREAM_VOICE_CALL, Math.min(maxCall, targetCall), 0);
      }
    } catch (RuntimeException ignored) {}
  }

  private Bundle ttsParams() {
    Bundle params = new Bundle();
    int vol = prefs == null ? 165 : prefs.getInt("voiceVolume", 165);
    float ttsVol = vol <= 0 ? 0f : Math.min(1.0f, vol / 100f);
    params.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, ttsVol);
    params.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC);
    return params;
  }

  private void speakText(String text) {
    runOnUiThread(() -> {
      if (!foreground) return;
      if (!ttsReady || tts == null) { error("tts", "No ready Android text-to-speech engine is available. Text chat still works.", null); return; }
      int language = tts.setLanguage(Locale.forLanguageTag(JarvisPrefs.language(this)));
      if (language == TextToSpeech.LANG_MISSING_DATA || language == TextToSpeech.LANG_NOT_SUPPORTED) { error("tts", "This speech engine does not have the selected language installed.", null); return; }
      tts.setSpeechRate(1.12f);
      String limited = text.substring(0, Math.min(text.length(), TextToSpeech.getMaxSpeechInputLength()));
      BeepMuter.unmuteNow();
      if (tts.speak(limited, TextToSpeech.QUEUE_FLUSH, ttsParams(), "myraa-reply") == TextToSpeech.ERROR) error("tts", "The installed speech engine could not start.", null);
    });
  }

  private void writeKey(SharedPreferences.Editor edit, String key) throws Exception { CredentialVault.write(edit, key); }
  private String readKey() throws Exception { return CredentialVault.read(prefs); }
  private static byte[] readLimited(InputStream input, int limit) throws IOException {
    try (InputStream source = input; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      byte[] bytes = new byte[8192]; int count;
      while ((count = source.read(bytes)) != -1) { if (out.size() + count > limit) throw new IOException("Response exceeds the size limit."); out.write(bytes, 0, count); }
      return out.toByteArray();
    }
  }
  private static JSONObject json(Object... values) {
    JSONObject result = new JSONObject();
    try { for (int i = 0; i < values.length; i += 2) result.put(String.valueOf(values[i]), values[i+1]); } catch (JSONException ignored) {}
    return result;
  }
  private void safeEvalJs(String script) {
    WebView view = web;
    if (view == null || isFinishing() || isDestroyed()) return;
    try { view.evaluateJavascript(script, null); } catch (RuntimeException ignored) {}
  }
  private void emit(JSONObject event) { runOnUiThread(() -> safeEvalJs("window.MyraaEvents&&window.MyraaEvents(" + event.toString() + ")")); }
  private void error(String service, String message, String id) { JSONObject value = json("type", "error", "service", service, "message", message); if (id != null) try { value.put("id", id); } catch (JSONException ignored) {} emit(value); }

  private static double pcmRms(byte[] pcm) {
    if (pcm == null || pcm.length < 2) return 0.0;
    int samples = pcm.length / 2;
    double sum = 0.0;
    for (int i = 0; i < samples; i++) {
      short sample = (short) ((pcm[i * 2] & 0xFF) | (pcm[i * 2 + 1] << 8));
      double norm = sample / 32768.0;
      sum += norm * norm;
    }
    return Math.sqrt(sum / samples);
  }

  private void clearPendingAudioQueue() {
    synchronized (pendingAudioLock) {
      pendingAudioQueue.clear();
      pendingAudioSpeech = false;
      audioEmitBusy = false;
    }
  }

  private void flushPendingNativeAudio() {
    byte[] batch;
    boolean speechFlag;
    synchronized (pendingAudioLock) {
      if (livePaused || web == null || isFinishing() || pendingAudioQueue.isEmpty()) {
        audioEmitBusy = false;
        return;
      }
      int totalBytes = 0;
      for (byte[] chunk : pendingAudioQueue) totalBytes += chunk.length;
      batch = new byte[totalBytes];
      int pos = 0;
      while (!pendingAudioQueue.isEmpty()) {
        byte[] chunk = pendingAudioQueue.poll();
        System.arraycopy(chunk, 0, batch, pos, chunk.length);
        pos += chunk.length;
      }
      speechFlag = pendingAudioSpeech;
      pendingAudioSpeech = false;
      audioEmitBusy = true;
    }
    final String payload = Base64.encodeToString(batch, Base64.NO_WRAP);
    runOnUiThread(() -> {
      try {
        if (web != null && !isFinishing() && !livePaused) {
          web.evaluateJavascript(
            "window.MyraaNativeAudio&&window.MyraaNativeAudio('" + payload + "'," + (speechFlag ? "true" : "false") + ")",
            unused -> flushPendingNativeAudio()
          );
        } else {
          clearPendingAudioQueue();
        }
      } catch (RuntimeException ignored) {
        clearPendingAudioQueue();
      }
    });
  }

  /** Gemini-only transcription: the saved Gemini key, or null when none is saved. */
  private String geminiTranscriptionKey() {
    String key = geminiKeyOrEmpty();
    return key.isEmpty() ? null : key;
  }

  private void resetNativeVadBuffer() {
    synchronized (nativeVadUtterance) {
      nativeVadSpeechActive = false;
      nativeVadSpeechFrames = 0;
      nativeVadSilenceFrames = 0;
      nativeVadPreRoll.clear();
      nativeVadUtterance.reset();
    }
  }

  private void cancelTtsWatchdog() {
    if (ttsWatchdogTask != null) {
      mainHandler.removeCallbacks(ttsWatchdogTask);
      ttsWatchdogTask = null;
    }
  }

  private void scheduleTtsWatchdog(final String id, final int mine, int charLen) {
    cancelTtsWatchdog();
    long timeoutMs = Math.max(5000L, Math.min(45000L, charLen * 95L + 3500L));
    ttsWatchdogTask = () -> {
      ttsWatchdogTask = null;
      if (!AiTaskEvents.speaking || !nativeLiveActive || liveGeneration.get() != mine || !id.equals(currentLiveId)) return;
      AiTaskEvents.speaking = false;
      emit(json("type", "speech", "active", false));
      if (!nativeVadMode && audioCapture != null && audioCapture.isRunning()) {
        audioCapture.stop();
        mainHandler.postDelayed(() -> {
          if (nativeLiveActive && !livePaused && id.equals(currentLiveId) && liveGeneration.get() == mine && !nativeLiveThinking) {
            listenNativeVoice(id, mine);
          }
        }, AUDIO_SETTLE_DELAY_MS);
        return;
      }
      if (nativeVadMode) {
        nativeVadBargeInHoldUntil = System.currentTimeMillis() + 360L;
        resetNativeVadBuffer();
      }
      if (!livePaused && !nativeLiveThinking) listenNativeVoice(id, mine);
    };
    mainHandler.postDelayed(ttsWatchdogTask, timeoutMs);
  }

  private void setBestTtsLanguage(String preferredTag) {
    if (tts == null) return;
    String[] tags = new String[] {
      preferredTag == null || preferredTag.isEmpty() ? JarvisPrefs.DEFAULT_LANGUAGE : preferredTag,
      "en-IN",
      "en-US"
    };
    for (String tag : tags) {
      try {
        int res = tts.setLanguage(Locale.forLanguageTag(tag));
        if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) return;
      } catch (RuntimeException ignored) { }
    }
    try { tts.setLanguage(Locale.getDefault()); } catch (RuntimeException ignored) { }
  }

  private void emitNativeAudio(byte[] pcm, boolean speech) {
    if (livePaused || web == null || isFinishing()) return;
    if (nativeLiveActive) {
      if (AiTaskEvents.speaking && !ttsBargeInTriggered && currentLiveId != null) {
        long elapsed = System.currentTimeMillis() - ttsBargeInStartedAt;
        if (elapsed >= 650) {
          if (speech && pcmRms(pcm) >= 0.095) {
            int frames = ++ttsBargeInFrames;
            if (frames >= 10) {
              ttsBargeInTriggered = true;
              ttsBargeInFrames = 0;
              final String activeId = currentLiveId;
              final int gen = liveGeneration.get();
              runOnUiThread(() -> {
                if (!nativeLiveActive || livePaused || !activeId.equals(currentLiveId)) return;
                cancelTtsWatchdog();
                if (tts != null) {
                  try { tts.stop(); } catch (RuntimeException ignored) { }
                }
                AiTaskEvents.speaking = false;
                emit(json("type", "speech", "active", false));
                if (nativeVadMode) {
                  nativeVadBargeInHoldUntil = System.currentTimeMillis() + 260L;
                  resetNativeVadBuffer();
                  emit(json("type", "live-native", "id", activeId, "state", "listening", "backgroundLive", allowBackgroundLive));
                  return;
                }
                if (audioCapture != null) audioCapture.stop();
                mainHandler.postDelayed(() -> {
                  if (nativeLiveActive && !livePaused && activeId.equals(currentLiveId) && liveGeneration.get() == gen && !nativeLiveThinking) {
                    listenNativeVoice(activeId, gen);
                  }
                }, AUDIO_SETTLE_DELAY_MS);
              });
            }
          } else {
            ttsBargeInFrames = Math.max(0, ttsBargeInFrames - 1);
          }
        }
        return;
      }
      if (!nativeVadMode || nativeLiveThinking || currentLiveId == null) return;
      if (System.currentTimeMillis() < nativeVadBargeInHoldUntil) return;
      double rms = pcmRms(pcm);
      boolean voiced = speech || rms >= 0.022;
      byte[] finishedPcm = null;
      synchronized (nativeVadUtterance) {
        if (!nativeVadSpeechActive) {
          while (nativeVadPreRoll.size() >= 20) nativeVadPreRoll.poll();
          nativeVadPreRoll.add(pcm);
          if (voiced) {
            nativeVadSpeechFrames++;
            if (nativeVadSpeechFrames >= 3) {
              nativeVadSpeechActive = true;
              nativeVadSilenceFrames = 0;
              nativeVadUtterance.reset();
              while (!nativeVadPreRoll.isEmpty()) {
                byte[] pre = nativeVadPreRoll.poll();
                nativeVadUtterance.write(pre, 0, pre.length);
              }
            }
          } else {
            nativeVadSpeechFrames = 0;
          }
        } else {
          nativeVadUtterance.write(pcm, 0, pcm.length);
          if (voiced) {
            nativeVadSilenceFrames = 0;
          } else {
            nativeVadSilenceFrames++;
          }
          int maxBytes = 16000 * 2 * 14;
          if (nativeVadSilenceFrames >= 42 || nativeVadUtterance.size() >= maxBytes) {
            int size = nativeVadUtterance.size();
            if (size >= 16000 * 2 / 4) {
              finishedPcm = nativeVadUtterance.toByteArray();
            }
            nativeVadSpeechActive = false;
            nativeVadSpeechFrames = 0;
            nativeVadSilenceFrames = 0;
            nativeVadPreRoll.clear();
            nativeVadUtterance.reset();
          }
        }
      }
      if (finishedPcm != null) {
        final byte[] utterancePcm = finishedPcm;
        final String activeId = currentLiveId;
        final int activeGen = liveGeneration.get();
        runOnUiThread(() -> {
          if (!nativeLiveActive || livePaused || nativeLiveThinking || !activeId.equals(currentLiveId) || liveGeneration.get() != activeGen) return;
          transcribeAndHandleNativeUtterance(activeId, activeGen, utterancePcm);
        });
      }
      return;
    }
    boolean triggerFlush = false;
    synchronized (pendingAudioLock) {
      // Queue up to 75 frames (1.5 s) so WebView UI work (orb animation,
      // transcript rendering, game preview) never drops live speech
      // syllables while a flush callback is in flight. The old 10-frame
      // (200 ms) cap discarded the oldest frames under exactly that load,
      // which the user heard as stuttering/freezing voice.
      while (pendingAudioQueue.size() >= 75) pendingAudioQueue.poll();
      pendingAudioQueue.add(pcm);
      if (speech) pendingAudioSpeech = true;
      if (!audioEmitBusy) {
        audioEmitBusy = true;
        triggerFlush = true;
      }
    }
    if (triggerFlush) flushPendingNativeAudio();
  }
  private void setLivePaused(boolean pause) { setLivePaused(pause, true); }

  /** @param stopSpeech full pause also silences TTS; mic-mute must not. */
  private void setLivePaused(boolean pause, boolean stopSpeech) {
    livePaused = pause;
    LiveVoiceService.setMuted(this, pause); // keep island/notification Mute in sync
    if (pause) clearPendingAudioQueue();
    runOnUiThread(() -> {
      if (pause) {
        if (stopSpeech) cancelTtsWatchdog();
        resetNativeVadBuffer();
        if (pendingNativeListenTask != null) {
          mainHandler.removeCallbacks(pendingNativeListenTask);
          pendingNativeListenTask = null;
        }
        nativeListeningUiSynced = false;
        stopNativeRecognizer();
        BeepMuter.unmuteLater(600);
        if (stopSpeech && tts != null && AiTaskEvents.speaking) {
          try { tts.stop(); } catch (RuntimeException ignored) { }
          AiTaskEvents.speaking = false;
        }
        if (audioCapture != null) audioCapture.stop();
      } else {
        if (nativeLiveActive && currentLiveId != null && !nativeLiveThinking) {
          nativeListeningUiSynced = false;
          listenNativeVoice(currentLiveId, liveGeneration.get(), false);
        } else if (currentLiveId != null && audioCapture != null && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
          audioCapture.start();
        }
      }
      safeEvalJs("window.dispatchEvent(new CustomEvent('myraa:pause-live',{detail:{paused:" + (pause ? "true" : "false") + "}}))");
    });
  }
  private void cancelLive() { cancelLive(true, true); }
  private void cancelLive(boolean releaseClaim) { cancelLive(releaseClaim, true); }
  private void cancelLive(boolean releaseClaim, boolean stopVoiceService) {
    pendingLiveId = null; currentLiveId = null; nativeLiveActive = false; nativeLiveThinking = false; livePaused = false;
    nativeVadMode = false;
    nativeRecErrors = 0; nativeRapidEmptyErrors = 0; nativeSpeechLang = null; nativeListeningUiSynced = false; nativeSpeechStarted = false; nativeListenStartedAt = 0L;
    resetNativeVadBuffer();
    clearPendingAudioQueue();
    liveGeneration.incrementAndGet();
    if (stopVoiceService) allowBackgroundLive = false;
    if (releaseClaim) LiveVoiceService.releaseClaim();
    runOnUiThread(() -> {
      cancelTtsWatchdog();
      if (pendingNativeListenTask != null) {
        mainHandler.removeCallbacks(pendingNativeListenTask);
        pendingNativeListenTask = null;
      }
      if (stopVoiceService) syncLiveBackCallback(false);
      stopNativeRecognizer();
      BeepMuter.unmuteLater(600);
      if (tts != null && AiTaskEvents.speaking) {
        try { tts.stop(); } catch (RuntimeException ignored) { }
        AiTaskEvents.speaking = false;
      }
    });
    if (stopVoiceService) {
      // Disconnect the Telecom call NOW, on hangup: stopService() alone
      // left the self-managed connection lingering in the system, and
      // Telecom played its call-end tone later when the task was swiped
      // from Recents. Silent here — the hangup chime already played once
      // in endLive() (explicit X) or not at all (lifecycle teardown).
      JarvisCallConnectionService.endCall();
      stopService(new Intent(this, LiveVoiceService.class));
      try {
        android.app.NotificationManager nm = getSystemService(android.app.NotificationManager.class);
        if (nm != null) nm.cancel(LiveVoiceService.NOTIFICATION_ID);
      } catch (RuntimeException ignored) { }
    }
    if (audioCapture != null) audioCapture.stop();
    HttpsURLConnection connection = liveConnection; liveConnection = null; if (connection != null) connection.disconnect();
  }
  private boolean isLiveCallActive() {
    return allowBackgroundLive || LiveVoiceService.running || currentLiveId != null || nativeLiveActive;
  }
  private void syncLiveBackCallback(boolean active) {
    if (Build.VERSION.SDK_INT < 33) return;
    try {
      if (active) {
        if (liveBackCallback == null) {
          android.window.OnBackInvokedCallback cb = () -> {
            if (isLiveCallActive()) moveTaskToBack(true);
            else finish();
          };
          getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
            android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb);
          liveBackCallback = cb;
        }
      } else if (liveBackCallback != null) {
        getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(
          (android.window.OnBackInvokedCallback) liveBackCallback);
        liveBackCallback = null;
      }
    } catch (RuntimeException ignored) { }
  }
  @SuppressWarnings("deprecation")
  @Override public void onBackPressed() {
    if (isLiveCallActive()) {
      moveTaskToBack(true);
      return;
    }
    super.onBackPressed();
  }
  private void provisionLive(String id) { provisionLive(id, false, false); }
  private void provisionLive(String id, boolean renew) { provisionLive(id, renew, false); }
  private void provisionLive(String id, boolean renew, boolean forceNative) {
    pendingLiveId = null; pendingLiveNative = false; currentLiveId = id; if (!renew) livePaused = false; final int mine = liveGeneration.incrementAndGet();
    if (!renew) LiveChime.playStart(this); // guaranteed start path (mic/orb/camera tap)
    if(foreground || renew){
      try{
        Intent svc = new Intent(this, LiveVoiceService.class)
          .putExtra(LiveVoiceService.EXTRA_FOREGROUND, foreground)
          .putExtra(LiveVoiceService.EXTRA_MUTED, livePaused);
        startForegroundService(svc);
        allowBackgroundLive=true;
        syncLiveBackCallback(true);
      }catch(RuntimeException ignored){if(!renew)allowBackgroundLive=false;}
    }
    liveNetwork.execute(() -> {
      try {
        String key = geminiKeyOrEmpty();
        if (key.isEmpty()) throw new IOException("Missing key");
        if (forceNative) {
          runOnUiThread(() -> startNativeVoiceSession(id, mine));
          return;
        }
        String token = gemini.createLiveToken(key, connection -> {
          if (liveGeneration.get() != mine) { if (connection != null) connection.disconnect(); }
          else liveConnection = connection;
        });
        runOnUiThread(() -> {
          if (liveGeneration.get() != mine || (!foreground && !renew && !allowBackgroundLive)) return;
          String model = prefs.getString("liveModel", "gemini-3.1-flash-live-preview");
          if (!model.matches("[A-Za-z0-9._-]{1,100}")) model = "gemini-3.1-flash-live-preview";
          emit(json("type", "live-token", "id", id, "token", token, "model", model, "voice", "Aoede",
            "backgroundLive", allowBackgroundLive, "renew", renew,
            "language", JarvisPrefs.language(this),
            "instruction", MobileTools.systemPrompt(personality, memoryArray(), JarvisPrefs.language(this)) + "\nYou are on a fast, real-time live voice call: LANGUAGE: Reply in the user's selected language (language code " + JarvisPrefs.language(this) + "), pure, clear and fluent, consistently; switch only if the user explicitly asks for another language. No unnecessary mixing except names and unavoidable technical terms, no robotic fragments. CONTINUOUS DELIVERY — NEVER STOP AND ASK: when the user asks you to tell, read, explain or do anything (news, a story, information, any task), keep going continuously and completely until the content is finished or the user interrupts or says থামো/stop. NEVER say a little and then ask 'আরো বলব?' / 'shall I continue?' / 'আর কিছু জানতে চাও?' mid-task, and never end a long answer early to ask permission. For news, read headline after headline with brief detail, one after another, without pausing for permission. Short questions still get short, complete answers. Never add filler, never cut an answer short, and never invent a result. STRICT ACTION ACCURACY: ONLY call mobile_action when the user explicitly asked for that EXACT device action. For normal questions, knowledge, or conversation, reply by voice WITHOUT calling unrelated device actions. NEVER guess or fire a random action (never call/message/play music/open random apps/open_canvas) if the user's speech was unclear, cut off, or background noise — instead politely ask the user to repeat in their selected language. CRITICAL FOR REALISTIC 3D MODELS: when the user asks to see a real object/place in 3D/realistic form, ALWAYS call mobile_action(action='open_3d_model', query=<object name>) — NEVER write code and NEVER call open_canvas for it. CRITICAL FOR GAMES, WEBSITES & WEB APPS: ONLY when the user explicitly asks to build/create a game, website, dashboard, or synth, NEVER write tiny broken HTML yourself in `text`! Instead call mobile_action(action='open_canvas', kind='html', title=<Clear Game/App Name>, query=<Rich detailed English specification>). For runnable Python call open_canvas(kind='python', title=..., text=<Python>), for Mermaid diagrams call open_canvas(kind='diagram', title=..., text=<Mermaid>), for KaTeX math call open_canvas(kind='math', title=..., text=<LaTeX>), for interactive graphs call open_canvas(kind='graph', title=..., items=...), for native 3D maps call open_map(destination=...), and for external MCP tools call mcp_tool(mode='list'|'discover'|'call'). For essays, formal emails, or code sent via WhatsApp/SMS (send_message) or saved (save_note/copy_text), place the COMPLETE text/code into `text`. CRITICAL VISUAL ROUTING: When the live camera is ON, visual questions (\u098f\u099f\u09be \u0995\u09c0 \u099c\u09bf\u09a8\u09bf\u09b8 / what is this / what do you see) must be answered ONLY from the camera video frames you receive; NEVER call read_screen or screen_action and NEVER mention accessibility in camera mode. Only when the camera is OFF and the user explicitly asks what is on their phone screen, call action='read_screen'. CRITICAL FOR TIME: Whenever the user asks what time it is right now, ALWAYS call action='device_status' FIRST. Execute calls directly on the default SIM and send_message directly in one step when both recipient and message text are given."));
        });
      } catch (Exception error) {
        if (liveGeneration.get() == mine) {
          if (renew) {
            // Mid-call token renewal failed: report it so the transport can
            // retry with bounded backoff. Falling back to the native
            // recognizer here trapped the call in a permanent beep loop and
            // the Gemini session could never resume.
            emit(json("type", "live-error", "id", id, "message",
              error instanceof GeminiAccess.Failure ? error.getMessage() : "Live voice reconnect failed. Check the network and try Talk again."));
            return;
          }
          boolean hasBackupOrRec = SpeechRecognizer.isRecognitionAvailable(MainActivity.this)
            || geminiTranscriptionKey() != null;
          boolean pureMissingKey = (error instanceof IOException && "Missing key".equals(error.getMessage()));
          if (!pureMissingKey && hasBackupOrRec) {
            // Seamlessly fall back to native SpeechRecognizer + AiAgent + TTS voice loop whenever Gemini Live token/model fails!
            runOnUiThread(() -> startNativeVoiceSession(id, mine));
            return;
          }
          emit(json("type", "live-error", "id", id, "message",
            error instanceof GeminiAccess.Failure ? error.getMessage() : "Could not start Live voice. Check the saved Gemini API key and network in Settings."));
        }
      }
    });
  }

  private void stopNativeRecognizer() {
    if (liveRecognizer != null) {
      BeepMuter.mute(this); // cancel/destroy can ding too
      try { liveRecognizer.cancel(); liveRecognizer.destroy(); } catch (RuntimeException ignored) { }
      liveRecognizer = null;
      BeepMuter.unmuteLater(600);
    }
  }

  private void startNativeVoiceSession(String id, int mine) {
    if (liveGeneration.get() != mine || (!foreground && !allowBackgroundLive)) return;
    boolean hasRecognizer = SpeechRecognizer.isRecognitionAvailable(this);
    String sttBackup = geminiTranscriptionKey();
    if (!hasRecognizer && sttBackup == null) {
      cancelLive();
      emit(json("type", "live-error", "id", id, "message", "No speech recognizer is installed on this phone."));
      return;
    }
    nativeLiveActive = true;
    nativeLiveThinking = false;
    nativeVadMode = !hasRecognizer;
    nativeRecErrors = 0;
    nativeRapidEmptyErrors = 0;
    nativeSpeechLang = null;
    nativeListeningUiSynced = false;
    resetNativeVadBuffer();
  }

  private void startContinuousVadListening(String id, int mine) {
    if (livePaused || !nativeLiveActive || liveGeneration.get() != mine || !id.equals(currentLiveId)) return;
    stopNativeRecognizer();
    nativeVadMode = true;
    nativeListeningUiSynced = true;
    emit(json("type", "live-native", "id", id, "state", "listening", "backgroundLive", allowBackgroundLive));
    resetNativeVadBuffer();
    if (audioCapture != null && !audioCapture.isRunning()
        && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
      if (!audioCapture.start(false)) {
        cancelLive();
        emit(json("type", "live-error", "id", id, "message", "Microphone capture could not start on this device."));
      }
    }
  }

  private void transcribeAndHandleNativeUtterance(String id, int mine, byte[] pcm16) {
    String sttKey = geminiTranscriptionKey();
    if (sttKey == null) {
      nativeVadMode = false;
      listenNativeVoice(id, mine, false);
      return;
    }
    nativeLiveThinking = true;
    nativeListeningUiSynced = false;
    emit(json("type", "live-native", "id", id, "state", "thinking", "backgroundLive", allowBackgroundLive));
    final String langHint = JarvisPrefs.language(this);
    liveNetwork.execute(() -> {
      try {
        byte[] wav = encodePcm16ToWav(pcm16, SpeechEnhancer.SAMPLE_RATE);
        String transcript = gemini.transcribeWavAudio(sttKey, wav, langHint, c -> {
          if (liveGeneration.get() != mine) { if (c != null) c.disconnect(); }
          else liveConnection = c;
        });
        runOnUiThread(() -> {
          if (!nativeLiveActive || liveGeneration.get() != mine || !id.equals(currentLiveId) || livePaused) return;
          String clean = transcript == null ? "" : transcript.trim();
          if (clean.length() < 2) {
            nativeLiveThinking = false;
            nativeListeningUiSynced = true;
            emit(json("type", "live-native", "id", id, "state", "listening", "backgroundLive", allowBackgroundLive));
            return;
          }
          String cleanVoice = clean.replaceAll("[.!?।]+$", "").trim();
          if (cleanVoice.matches("(?iu)^(?:mute(?:\\s+(?:yourself|mic|microphone|voice))?|মিউট(?:\\s*(?:করো|কর|হও|করে\\s*দাও))?|নিজেকে\\s*মিউট\\s*(?:করো|কর)?|মাইক\\s*মিউট\\s*(?:করো|কর)?)$")) {
            nativeLiveThinking = false;
            LiveVoiceService.setMuted(MainActivity.this, true);
            setLivePaused(true);
            return;
          }
          handleNativeVoiceTurn(id, mine, clean);
        });
      } catch (Exception err) {
        runOnUiThread(() -> {
          if (!nativeLiveActive || liveGeneration.get() != mine || !id.equals(currentLiveId) || livePaused) return;
          nativeLiveThinking = false;
          nativeListeningUiSynced = true;
          emit(json("type", "live-native", "id", id, "state", "listening", "backgroundLive", allowBackgroundLive));
        });
      }
    });
  }

  private void scheduleNativeListen(final String id, final int mine, final boolean silentRetry, long delayMs) {
    if (pendingNativeListenTask != null) {
      mainHandler.removeCallbacks(pendingNativeListenTask);
    }
    pendingNativeListenTask = () -> {
      pendingNativeListenTask = null;
      if (!livePaused && nativeLiveActive && liveGeneration.get() == mine && !nativeLiveThinking && id.equals(currentLiveId)) {
        listenNativeVoice(id, mine, silentRetry);
      }
    };
    mainHandler.postDelayed(pendingNativeListenTask, Math.max(0L, delayMs));
  }

  /** Restart delay for consecutive empty/failed recognizer cycles: 1/2/4/8 s, capped. */
  private static long nativeRestartDelayMs(int streak) {
    return Math.min(8000L, 1000L << Math.min(Math.max(streak - 1, 0), 3));
  }

  private void listenNativeVoice(String id, int mine) {
    listenNativeVoice(id, mine, false);
  }

  private void listenNativeVoice(String id, int mine, boolean silentRetry) {
    if (livePaused || !nativeLiveActive || liveGeneration.get() != mine || !id.equals(currentLiveId)) return;
    if (!foreground && !allowBackgroundLive) { cancelLive(); return; }
    if (nativeVadMode) {
      startContinuousVadListening(id, mine);
      return;
    }
    if (audioCapture != null && audioCapture.isRunning()) {
      audioCapture.stop();
      // Let AudioRecord release the hardware mic cleanly before SpeechRecognizer binds.
      scheduleNativeListen(id, mine, silentRetry, AUDIO_SETTLE_DELAY_MS);
      return;
    }
    liveRecognizerId = id;
    liveRecognizerGen = mine;
    nativeSpeechStarted = false;
    if (!nativeListeningUiSynced) {
      nativeListeningUiSynced = true;
      emit(json("type", "live-native", "id", id, "state", "listening", "backgroundLive", allowBackgroundLive));
    }
    if (liveRecognizer == null) {
      liveRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
      liveRecognizer.setRecognitionListener(new RecognitionListener() {
        @Override public void onReadyForSpeech(Bundle params) {
          // Restore the beep streams shortly after
          // the start ding would have played. Do NOT reset the empty-cycle
          // streak here -- ready fires every cycle, so resetting made the
          // restart delay collapse to its minimum forever (the beep loop).
          BeepMuter.unmuteLater(700);
        }
        @Override public void onBeginningOfSpeech() {
          nativeSpeechStarted = true;
        }
        @Override public void onRmsChanged(float rmsdB) { }
        @Override public void onBufferReceived(byte[] buffer) { }
        @Override public void onEndOfSpeech() { BeepMuter.mute(MainActivity.this); }
        @Override public void onPartialResults(Bundle partialResults) {
          if (livePaused || !nativeLiveActive || liveGeneration.get() != liveRecognizerGen) return;
          String text = bestSpeechResult(partialResults);
          if (!text.isEmpty()) {
            // Actually hearing speech is what clears the failure streak.
            nativeRecErrors = 0;
            nativeRapidEmptyErrors = 0;
            emit(json("type", "live-native", "id", liveRecognizerId, "role", "user", "text", text, "partial", true));
          }
        }
        @Override public void onEvent(int eventType, Bundle params) { }
        @Override public void onError(int err) {
          BeepMuter.unmuteLater(600);
          if (livePaused || !nativeLiveActive || liveGeneration.get() != liveRecognizerGen || !liveRecognizerId.equals(currentLiveId)) return;
          if (err == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
            cancelLive();
            emit(json("type", "live-error", "id", liveRecognizerId, "message", "Microphone permission is required for voice."));
            return;
          }
          long elapsed = android.os.SystemClock.elapsedRealtime() - nativeListenStartedAt;
          if (err == SpeechRecognizer.ERROR_NO_MATCH || err == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
            // A cycle that dies almost immediately is a failing recognizer,
            // not silence: back off 1/2/4/8 s (a quiet pause when there is no
            // transcription target to escape to) instead of restarting in
            // ~300 ms with a beep each time. A long silent cycle is healthy
            // idle listening, so it neither grows nor clears the streak and
            // restarts after a flat 1 s.
            boolean rapid = elapsed < 2000L;
            if (rapid) {
              nativeRapidEmptyErrors++;
              stopNativeRecognizer();
              String configuredLang = JarvisPrefs.language(MainActivity.this);
              nativeSpeechLang = nextNativeSpeechLanguage(nativeSpeechLang, configuredLang, 12);
              if (nativeRapidEmptyErrors >= 2 && geminiTranscriptionKey() != null) {
                startContinuousVadListening(liveRecognizerId, liveRecognizerGen);
                return;
              }
            }
            scheduleNativeListen(liveRecognizerId, liveRecognizerGen, true,
              rapid ? nativeRestartDelayMs(nativeRapidEmptyErrors) : 1000L);
            return;
          }
          stopNativeRecognizer();
          nativeRecErrors++;
          String configuredLang = JarvisPrefs.language(MainActivity.this);
          nativeSpeechLang = nextNativeSpeechLanguage(nativeSpeechLang, configuredLang, err);
          if (nativeRecErrors >= 2 && geminiTranscriptionKey() != null) {
            startContinuousVadListening(liveRecognizerId, liveRecognizerGen);
            return;
          }
          scheduleNativeListen(liveRecognizerId, liveRecognizerGen, true, nativeRestartDelayMs(nativeRecErrors));
        }
        @Override public void onResults(Bundle results) {
          BeepMuter.unmuteLater(600);
          if (livePaused || !nativeLiveActive || liveGeneration.get() != liveRecognizerGen || !liveRecognizerId.equals(currentLiveId)) return;
          String text = bestSpeechResult(results);
          if (text.isEmpty()) {
            long elapsed = android.os.SystemClock.elapsedRealtime() - nativeListenStartedAt;
            if (elapsed < 2000L) nativeRapidEmptyErrors++;
            if (elapsed < 2000L && nativeRapidEmptyErrors >= 2 && geminiTranscriptionKey() != null) {
              startContinuousVadListening(liveRecognizerId, liveRecognizerGen);
              return;
            }
            scheduleNativeListen(liveRecognizerId, liveRecognizerGen, true,
              elapsed < 2000L ? nativeRestartDelayMs(nativeRapidEmptyErrors) : 1000L);
            return;
          }
          nativeRecErrors = 0;
          nativeRapidEmptyErrors = 0;
          stopNativeRecognizer();
          nativeListeningUiSynced = false;
          String cleanVoice = text.trim().replaceAll("[.!?।]+$", "").trim();
          if (cleanVoice.matches("(?iu)^(?:mute(?:\\s+(?:yourself|mic|microphone|voice))?|মিউট(?:\\s*(?:করো|কর|হও|করে\\s*দাও))?|নিজেকে\\s*মিউট\\s*(?:করো|কর)?|মাইক\\s*মিউট\\s*(?:করো|কর)?)$")) {
            LiveVoiceService.setMuted(MainActivity.this, true);
            setLivePaused(true);
            return;
          }
          handleNativeVoiceTurn(liveRecognizerId, liveRecognizerGen, text);
        }
      });
    }
    String language = (nativeSpeechLang != null && !nativeSpeechLang.isEmpty())
      ? nativeSpeechLang
      : JarvisPrefs.language(this);
    Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
      .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
      .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
      .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language)
      .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
      .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
      .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L)
      .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
      .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName());
    try {
      nativeListenStartedAt = android.os.SystemClock.elapsedRealtime();
      BeepMuter.mute(this); // silence the start "ding"
      liveRecognizer.startListening(intent);
    } catch (RuntimeException e) {
      BeepMuter.unmuteLater(600);
      stopNativeRecognizer();
      nativeRecErrors++;
      if (nativeRecErrors >= 2 && geminiTranscriptionKey() != null) {
        startContinuousVadListening(id, mine);
      } else {
        scheduleNativeListen(id, mine, true, nativeRestartDelayMs(nativeRecErrors));
      }
    }
  }

  private static String bestSpeechResult(Bundle bundle) {
    ArrayList<String> list = bundle == null ? null : bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
    if (list == null || list.isEmpty()) return "";
    float[] scores = bundle.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES);
    String top = list.get(0) == null ? "" : list.get(0).trim();
    if (top.isEmpty()) return "";
    if (scores != null && scores.length > 0 && scores[0] >= 0f && scores[0] < 0.35f && top.length() <= 3) {
      return "";
    }
    return top;
  }

  private void handleNativeVoiceTurn(String id, int mine, String rawSpeech) {
    String text = VoiceCommandActivity.stripWakeWord(rawSpeech);
    if (text.isEmpty()) text = rawSpeech.trim();
    emit(json("type", "live-native", "id", id, "role", "user", "text", text, "partial", false));
    if (text.matches("(?iu)^(stop|cancel|end call|goodbye|bye|থামো|বন্ধ করো|কল কাটো)[.!।]*$")) {
      cancelLive();
      emit(json("type", "live-native", "id", id, "state", "disconnected"));
      return;
    }
    nativeLiveThinking = true;
    nativeListeningUiSynced = false;
    emit(json("type", "live-native", "id", id, "state", "thinking", "backgroundLive", allowBackgroundLive));
    final String prompt = text;
    liveNetwork.execute(() -> {
      String taskId = "live-" + UUID.randomUUID();
      AiTaskStore store = AiTaskStore.get(MainActivity.this);
      try {
        store.enqueue(taskId, prompt);
        String answer = new AiAgent(MainActivity.this, taskId, new AiAgent.Listener() {
          @Override public boolean cancelled() { return !nativeLiveActive || liveGeneration.get() != mine; }
          @Override public void connection(HttpsURLConnection c) {
            liveConnection = c;
            if (c != null && (!nativeLiveActive || liveGeneration.get() != mine)) c.disconnect();
          }
          @Override public void event(JSONObject ev) {
            if (!nativeLiveActive || liveGeneration.get() != mine) return;
            if ("delta".equals(ev.optString("type"))) {
              emit(json("type", "live-native", "id", id, "role", "model", "text", ev.optString("text", ""), "delta", true));
            } else {
              emit(ev);
            }
          }
          @Override public JSONObject tool(String name, JSONObject args) {
            if (!foreground && !allowBackgroundLive && !LiveVoiceService.running && !LiveVoiceService.overlayVisible && MobileTools.ACTION.equals(name)) {
              return json("status", "permission_required", "message", "Open Vishal Jarvis to perform this phone action.");
            }
            return runTool(name, args);
          }
        }).voiceMode(true).run(store.find(taskId));
        if (!nativeLiveActive || liveGeneration.get() != mine) return;
        store.complete(taskId, answer);
        nativeLiveThinking = false;
        emit(json("type", "live-native", "id", id, "state", "speaking", "role", "model", "text", answer, "final", true, "backgroundLive", allowBackgroundLive));
        emit(json("type", "state", "state", state()));
        speakLiveText(answer, id, mine);
      } catch (Exception failure) {
        nativeLiveThinking = false;
        if (!nativeLiveActive || liveGeneration.get() != mine) return;
        String message = AiAgent.safeMessage(failure);
        store.fail(taskId, message);
        emit(json("type", "live-native", "id", id, "state", "speaking", "role", "model", "text", message, "final", true, "error", true));
        speakLiveText(message, id, mine);
      }
    });
  }

  private void speakLiveText(String rawText, String id, int mine) {
    final String clean = rawText == null ? "" : rawText.replaceAll("[*_#`>|]+", "").replaceAll("\\[(.*?)\\]\\((.*?)\\)", "$1").replaceAll("\\s+", " ").trim();
    runOnUiThread(() -> {
      if (livePaused || !nativeLiveActive || liveGeneration.get() != mine) return;
      nativeListeningUiSynced = false;
      BeepMuter.unmuteNow();
      if (!ttsReady || tts == null || clean.isEmpty()) {
        mainHandler.postDelayed(() -> {
          if (!livePaused && nativeLiveActive && liveGeneration.get() == mine && !nativeLiveThinking) listenNativeVoice(id, mine);
        }, 500);
        return;
      }
      ttsBargeInStartedAt = System.currentTimeMillis();
      ttsBargeInFrames = 0;
      ttsBargeInTriggered = false;
      setBestTtsLanguage(JarvisPrefs.language(this));
      tts.setSpeechRate(1.12f);
      String limited = clean.substring(0, Math.min(clean.length(), TextToSpeech.getMaxSpeechInputLength()));
      if (tts.speak(limited, TextToSpeech.QUEUE_FLUSH, ttsParams(), "myraa-live-voice") == TextToSpeech.ERROR) {
        cancelTtsWatchdog();
        mainHandler.postDelayed(() -> {
          if (!livePaused && nativeLiveActive && liveGeneration.get() == mine && !nativeLiveThinking) listenNativeVoice(id, mine);
        }, 500);
      } else {
        scheduleTtsWatchdog(id, mine, limited.length());
        if (audioCapture != null && !audioCapture.isRunning()
            && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
          // Non-communication capture mode avoids audio HAL switching glitches when resuming recognition.
          audioCapture.start(false);
        }
      }
    });
  }
  @Override protected void onActivityResult(int request, int result, Intent data) {
    super.onActivityResult(request, result, data);
    if (request == PICK_IMAGE_REQUEST) { if (result == RESULT_OK && data != null && data.getData() != null) stageImage(data.getData()); return; }
    if (request == PICK_FILE_REQUEST) { if (result == RESULT_OK && data != null && data.getData() != null) stageFile(data.getData()); return; }
    if (request == CAPTURE_IMAGE_REQUEST) {
      if (result == RESULT_OK && CaptureProvider.file(this).length() > 0) stageImage(Uri.fromFile(CaptureProvider.file(this)));
      else if (result == RESULT_OK && data != null && data.getData() != null) stageImage(data.getData());
      return;
    }
    if (request == EXPORT_HTML_REQUEST) {
      String htmlPayload = pendingExportHtml;
      pendingExportHtml = "";
      if (result != RESULT_OK || data == null || data.getData() == null || htmlPayload.isEmpty()) return;
      Uri htmlDest = data.getData();
      settingsNetwork.execute(() -> {
        try (OutputStream out = getContentResolver().openOutputStream(htmlDest, "wt")) {
          if (out == null) throw new IOException("No document stream");
          out.write(htmlPayload.getBytes(StandardCharsets.UTF_8));
          emit(json("type", "clipboard", "message", "HTML file saved to device."));
        } catch (Exception e) { error("export", "Could not save the HTML file.", null); }
      });
      return;
    }
    if (request == EXPORT_ZIP_REQUEST) {
      String htmlPayload = pendingExportHtml;
      String zipTitle = pendingExportTitle;
      pendingExportHtml = "";
      pendingExportTitle = "";
      if (result != RESULT_OK || data == null || data.getData() == null || htmlPayload.isEmpty()) return;
      Uri zipDest = data.getData();
      settingsNetwork.execute(() -> {
        try (OutputStream out = getContentResolver().openOutputStream(zipDest, "wt")) {
          if (out == null) throw new IOException("No document stream");
          ProjectZipExporter.writeZip(out, zipTitle, htmlPayload);
          emit(json("type", "clipboard", "message", "ZIP project (index.html + style.css + script.js) saved."));
        } catch (Exception e) { error("export", "Could not save the ZIP project.", null); }
      });
      return;
    }
    if (request == WEB_FILE_CHOOSER_REQUEST) {
      ValueCallback<Uri[]> cb = pendingFileChooserCallback;
      pendingFileChooserCallback = null;
      if (cb != null) {
        Uri[] uris = (result == RESULT_OK && data != null && data.getData() != null) ? new Uri[]{ data.getData() } : null;
        try { cb.onReceiveValue(uris); } catch (Exception ignored) {}
      }
      return;
    }
    if (request == EXPORT_PNG_REQUEST) {
      byte[] pngBytes = pendingExportPng;
      pendingExportPng = null;
      if (result != RESULT_OK || data == null || data.getData() == null || pngBytes == null || pngBytes.length == 0) return;
      Uri pngDest = data.getData();
      settingsNetwork.execute(() -> {
        try (OutputStream out = getContentResolver().openOutputStream(pngDest, "wt")) {
          if (out == null) throw new IOException("No document stream");
          out.write(pngBytes);
          emit(json("type", "clipboard", "message", "HD 3D PNG screenshot saved to device."));
        } catch (Exception e) { error("export", "Could not save PNG screenshot.", null); }
      });
      return;
    }
    if (request == EXPORT_VIDEO_REQUEST) {
      byte[] vidBytes = pendingExportVideo;
      pendingExportVideo = null;
      if (result != RESULT_OK || data == null || data.getData() == null || vidBytes == null || vidBytes.length == 0) return;
      Uri vidDest = data.getData();
      settingsNetwork.execute(() -> {
        try (OutputStream out = getContentResolver().openOutputStream(vidDest, "wt")) {
          if (out == null) throw new IOException("No document stream");
          out.write(vidBytes);
          emit(json("type", "clipboard", "message", "🎬 60 FPS 360° 3D ভিডিও ফোনে সফলভাবে সেভ হয়েছে!"));
        } catch (Exception e) { error("export", "Could not save 360° video.", null); }
      });
      return;
    }
    if (request != EXPORT_TRANSCRIPT_REQUEST || result != RESULT_OK || data == null || data.getData() == null) return;
    Uri destination = data.getData();
    settingsNetwork.execute(() -> {
      try (InputStream in = new FileInputStream(TranscriptProvider.file(this));
           OutputStream out = getContentResolver().openOutputStream(destination, "wt")) {
        if (out == null) throw new IOException("No document stream");
        byte[] buffer = new byte[8192]; int n; while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
        emit(json("type", "clipboard", "message", "Conversation text file saved."));
      } catch (Exception e) { error("export", "Could not save the conversation file.", null); }
    });
  }
  @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
    super.onRequestPermissionsResult(request, permissions, results);
    if (request == TASK_NOTIFICATION_REQUEST) { emit(json("type", "permissions", "state", state())); return; }
    if (request == PERMISSION_REQUEST || request == ProActions.CALENDAR_REQUEST) {
      if (pendingWebPermission != null) {
        PermissionRequest webRequest = pendingWebPermission;
        pendingWebPermission = null;
        ArrayList<String> grantList = new ArrayList<>();
        String[] resources = webRequest.getResources();
        if (resources != null) {
          for (String res : resources) {
            if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(res)
                && checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) grantList.add(res);
            else if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(res)
                && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) grantList.add(res);
          }
        }
        try {
          if (!grantList.isEmpty()) webRequest.grant(grantList.toArray(new String[0]));
          else webRequest.deny();
        } catch (RuntimeException ignored) {}
      }
      emit(json("type", "permissions", "state", state()));
      return;
    }
    if (request == CAMERA_FOR_PHOTO_REQUEST) {
      if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) launchCamera();
      else emit(json("type", "image-attached", "ok", false, "message", "Camera permission was denied. You can still choose a photo from the gallery."));
      return;
    }
    if(request==MobileActions.CONTACTS_REQUEST){mobileActions.permissionResult();return;}
    if(request==MobileActions.PHONE_REQUEST){mobileActions.phonePermissionResult();emit(json("type","permissions","state",state()));return;}
    if(request==MobileActions.TORCH_REQUEST){mobileActions.torchPermissionResult();return;}
    if (request != MICROPHONE_REQUEST || pendingLiveId == null) return;
    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
      if (foreground) provisionLive(pendingLiveId, false, pendingLiveNative);
    } else {
      String id = pendingLiveId; pendingLiveId = null; pendingLiveNative = false;
      emit(json("type", "live-error", "id", id, "message", "Microphone permission was denied. You can enable it in Android app settings."));
    }
  }
  @Override protected void onPause() {
    foreground=false;AiTaskEvents.visible=false;LiveVoiceService.setAppForeground(this,false);super.onPause();boolean keep=allowBackgroundLive;
    if(web!=null){
      safeEvalJs("window.dispatchEvent(new CustomEvent('myraa:lifecycle',{detail:{active:false,backgroundLive:"+keep+",permissionPrompt:"+(pendingLiveId!=null)+"}}))");
      // Always silence Studio preview/game audio on backgrounding, even when
      // background-live keeps the WebView (and voice) running: only the
      // preview iframe's sound stops, Jarvis voice/TTS continue.
      safeEvalJs("window.dispatchEvent(new CustomEvent('myraa:preview-suspend'))");
      if(!keep){ try{web.onPause();}catch(RuntimeException ignored){} }
    }
    if(pendingLiveId==null&&!keep)cancelLive();/* TTS intentionally not stopped on pause: read-aloud must finish in background; stopSpeech()/onDestroy still stop it. */
  }
  @Override protected void onResume() {
    enableHighRefreshRate(); // re-assert 60-120Hz window rate after background/display change
    foreground=true;AiTaskEvents.visible=true;LiveVoiceService.setAppForeground(this,true);super.onResume();AiTaskCoordinator.recover(this);if(pendingUiAction!=null){Runnable action=pendingUiAction;pendingUiAction=null;action.run();}if(pendingLiveId!=null&&checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)provisionLive(pendingLiveId, false, pendingLiveNative);
    if(web==null && !isFinishing() && !isDestroyed()) createWebView();
    if(web!=null){
      try{web.onResume();}catch(RuntimeException ignored){}
      emit(json("type", "state", "state", state()));
      safeEvalJs("window.dispatchEvent(new CustomEvent('myraa:lifecycle',{detail:{active:true,backgroundLive:"+allowBackgroundLive+"}}))");
      // Restore preview audio suspended in onPause (JarvisCanvas only
      // resumes it if Studio is still open showing the preview).
      safeEvalJs("window.dispatchEvent(new CustomEvent('myraa:preview-resume'))");
    }
    if(pendingAutoVoice&&web!=null)emit(json("type","auto-voice"));
    
    if(web!=null&&MessageAutomationService.available()!=lastAccessibility){lastAccessibility=MessageAutomationService.available();emit(json("type","permissions","state",state()));}
  }
  @Override protected void onStop(){super.onStop();if(shownOverLock){shownOverLock=false;setShowWhenLocked(false);setTurnScreenOn(false);getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);}if(!allowBackgroundLive&&pendingLiveId==null){cancelLive();safeEvalJs("window.dispatchEvent(new CustomEvent('myraa:lifecycle',{detail:{active:false}}))");}}
  @Override protected void onDestroy() {
    pendingUiAction=null;if(mobileActions!=null)mobileActions.close();
    if(proactiveMonitor!=null){proactiveMonitor.stop();proactiveMonitor=null;}
    if(stopLiveRegistered){try{unregisterReceiver(stopLiveReceiver);}catch(IllegalArgumentException ignored){}stopLiveRegistered=false;}
    syncLiveBackCallback(false);
    cancelLive(); liveNetwork.shutdownNow();
    synchronized (settingsLock) { settingsGeneration.incrementAndGet(); if (settingsConnection != null) settingsConnection.disconnect(); }
    settingsNetwork.shutdownNow();
    AiAgent.codingLauncher = null;
    codingGeneration.incrementAndGet();
    if (codingConnection != null) { try { codingConnection.disconnect(); } catch (Exception ignored) {} }
    codingExecutor.shutdownNow();
    generation.incrementAndGet();
    if (activeConnection != null) activeConnection.disconnect();
    cancelActionWaiters();
    String interrupted;
    synchronized (chatLock) { interrupted = activeTaskId; activeTaskId = null; busy = false; }
    if (interrupted != null) {
      AiTaskStore.get(this).requeue(interrupted, "The app closed; waiting for the background job.");
      AiTaskCoordinator.endForeground(interrupted);
      AiTaskCoordinator.recover(this);
      stopService(new Intent(this, AiTaskForegroundService.class));
    }
    AiTaskEvents.visible = false; AiTaskEvents.detach(taskListener);
    network.shutdownNow();
    if (isFinishing() && tts != null) { tts.stop(); tts.shutdown(); tts = null; ttsReady = false; }
    if (web != null) { WebView old = web; web = null; detachAndDestroyWebView(old); }
    super.onDestroy();
  }
}
