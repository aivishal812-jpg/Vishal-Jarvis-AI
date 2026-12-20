package com.myraa.mobile;

import android.Manifest;
import android.app.*;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.media.AudioManager;
import android.media.AudioRecordingConfiguration;
import android.os.*;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** "Hey Jarvis" hands-free wake word.
 *  Uses the phone's own speech recognizer in a self-healing loop while Vishal Jarvis is in the
 *  background, with watchdog recovery for silent Android recognizer stalls after screen-off,
 *  partial-result wake detection for outdoor noise, and instant handoff after Live voice ends. */
public final class WakeWordService extends Service {
  static final String STOP = "com.myraa.mobile.WAKE_STOP";
  static final String POKE = "com.myraa.mobile.WAKE_POKE";
  static final String PAUSE = "com.myraa.mobile.WAKE_PAUSE";
  static final String RESUME = "com.myraa.mobile.WAKE_RESUME";
  static volatile boolean manuallyPaused;
  private static final int NOTIFICATION_ID = 512;
  private static final String CHANNEL = "wake_word";
  private static final long WATCHDOG_INTERVAL_MS = 60000L; // battery: was 6s
  private static final long STUCK_LISTENING_MS = 18000L;
  private static final long STUCK_IDLE_MS = 15000L;
  private static final long PARTIAL_WAKE_GRACE_MS = 1400L;

  /** Loose on purpose: recognisers spell "Jarvis" many ways in Bengali, Hindi and English. */
  static final Pattern WAKE = Pattern.compile(
    "(?iu)((?:hey|hi|hay|হেই|হে|হাই|हे|है)\\s*(?:সার্ভিস|সারভিস|service|सर्विस|v\\s?j|vee\\s?jay|ভি\\s?জে|ভিজে|वी\\s?जे)|j\\s?[ae]+\\s?r?\\s?[vbw][iey]+[szhj]|jarv|jervis|jarbis|garvis|charvis|"
    + "[জযঝ]া?র?্?\\s?[ভব]্?[িী][সশষজ]|জার্ভ|জারভ|"
    + "[जझय]ा?र?्?\\s?[वबभ][िी][सशज]|जार्व|जारव)");
  static volatile boolean running;
  static volatile String lastStatus = "off";
  private static volatile WakeWordService activeInstance;
  private final Handler handler = new Handler(Looper.getMainLooper());
  private SpeechRecognizer recognizer;
  private WakeEngine engine;
  private boolean engineMode;
  private int engineRetries;
  private boolean listening;
  private long cooldownUntil;
  private long lastActivityAt;
  private long listenStartedAt;
  private int errorsInRow;
  private String language;
  private PowerManager.WakeLock wakeLock;
  private String lastHeard = "";
  private String shownText = "";
  /** Pending wake from partial results (for outdoor noisy environments where onEndOfSpeech stalls). */
  private String pendingPartialCommand;
  private final Runnable partialWakeTask = () -> {
    String cmd = pendingPartialCommand;
    pendingPartialCommand = null;
    if (cmd != null && running && SystemClock.elapsedRealtime() >= cooldownUntil) {
      wake(cmd);
    }
  };
  /** Periodic watchdog to recover if Android silently drops SpeechRecognizer callbacks after screen lock. */
  private final Runnable watchdogTask = new Runnable() {
    @Override public void run() {
      if (!running) return;
      long now = SystemClock.elapsedRealtime();
      ensureWakeLock();
      if (paused()) {
        // Double-check if another app already released the mic so otherMic never stays latched.
        if (otherMic && !LiveVoiceService.running && !VoiceCommandActivity.active) {
          try {
            if (audio != null && !otherAppRecording()) {
              otherMic = false;
              otherMicFreeSince = 0;
              handler.removeCallbacks(loopTask);
              handler.postDelayed(loopTask, 250);
            }
          } catch (RuntimeException ignored) { }
        }
      } else if (listening && engine != null && WakeEngine.diagAudioAt > 0
          && System.currentTimeMillis() - WakeEngine.diagAudioAt > 10000L) {
        // Engine thread died / mic froze: hard reset (heartbeat = audio frames).
        release();
        handler.removeCallbacks(loopTask);
        handler.postDelayed(loopTask, 300);
      } else if (listening && engine == null && now - lastActivityAt > STUCK_LISTENING_MS) {
        // Recognizer stalled silently (common 2-3 min after screen off / Live call end): hard reset.
        release();
        errorsInRow = 0;
        handler.removeCallbacks(loopTask);
        handler.postDelayed(loopTask, 300);
      } else if (!listening && now - lastActivityAt > STUCK_IDLE_MS) {
        handler.removeCallbacks(loopTask);
        handler.post(loopTask);
      }
      handler.postDelayed(this, WATCHDOG_INTERVAL_MS);
    }
  };
  private final Runnable loopTask = this::loop;

  /** Another app (for example the keyboard's voice typing) is recording; Jarvis stays out of its way. */
  private volatile boolean otherMic;
  private long otherMicFreeSince, ownMicStoppedAt;
  private AudioManager audio;
  private AudioManager.AudioRecordingCallback recordingCallback;
  private boolean screenReceiverRegistered;
  private final BroadcastReceiver screenReceiver = new BroadcastReceiver() {
    @Override public void onReceive(Context context, Intent intent) {
      if (!running || intent == null) return;
      String action = intent.getAction();
      if (Intent.ACTION_SCREEN_OFF.equals(action) || Intent.ACTION_SCREEN_ON.equals(action) || Intent.ACTION_USER_PRESENT.equals(action)) {
        ensureWakeLock();
        handler.postDelayed(() -> {
          if (!running || paused()) return;
          // Screen transitions on many OEM ROMs silently break active SpeechRecognizer bindings.
          long idle = SystemClock.elapsedRealtime() - lastActivityAt;
          boolean engineHealthy = engine != null && WakeEngine.diagAudioAt > 0
            && System.currentTimeMillis() - WakeEngine.diagAudioAt < 3000L;
          if (!engineHealthy && (!listening || idle > 5000L)) {
            release();
            otherMic = false;
            otherMicFreeSince = 0;
            handler.removeCallbacks(loopTask);
            handler.postDelayed(loopTask, 450);
          }
        }, 900L);
      }
    }
  };

  static void start(Context context) {
    if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { lastStatus = "needs microphone permission"; return; }
    try { context.startForegroundService(new Intent(context, WakeWordService.class)); }
    catch (RuntimeException e) { lastStatus = "Android blocked background start; open the app once"; }
  }

  /** Re-arm or start the background wake listener immediately (e.g. right after Live Talk or screen lock). */
  static void poke(Context context) {
    if (context == null || !JarvisPrefs.wakeWord(context)) return;
    if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return;
    try {
      Intent intent = new Intent(context, WakeWordService.class).setAction(POKE);
      context.startForegroundService(intent);
    } catch (RuntimeException ignored) { }
  }

  /** Synchronously releases WakeWord's SpeechRecognizer before a Live voice call starts. Returns true if it was active. */
  static boolean pauseForLive() {
    WakeWordService svc = activeInstance;
    if (svc == null) return false;
    boolean wasBusy = svc.listening || svc.recognizer != null;
    svc.handler.removeCallbacks(svc.loopTask);
    svc.handler.removeCallbacks(svc.partialWakeTask);
    svc.pendingPartialCommand = null;
    svc.listening = false;
    if (svc.engine != null) { svc.engine.stop(); svc.engine = null; }
    if (wasBusy) BeepMuter.mute(svc); // cancelling the wake recognizer can ding
    svc.release();
    if (wasBusy) BeepMuter.unmuteLater(600); else BeepMuter.unmuteNow();
    if (running) svc.status("Paused during the voice call");
    return wasBusy;
  }

  /**
   * Synchronously releases the wake recognizer for a real carrier call.
   * Unlike pauseForLive(), no BeepMuter mute: streams must stay audible
   * for the call, and PhoneCallGuard unmutes everything right after.
   * paused() keeps the loop from re-arming until the call ends.
   */
  static void pauseForPhoneCall() {
    WakeWordService svc = activeInstance;
    if (svc == null) return;
    svc.handler.removeCallbacks(svc.loopTask);
    svc.handler.removeCallbacks(svc.partialWakeTask);
    svc.pendingPartialCommand = null;
    svc.listening = false;
    if (svc.engine != null) { svc.engine.stop(); svc.engine = null; }
    svc.release();
    if (running) svc.status("Paused during phone call");
  }

  static void pauseForPayment(){
    WakeWordService svc=activeInstance; if(svc==null) return;
    svc.handler.removeCallbacks(svc.loopTask); svc.listening=false; svc.release();
    if(svc.engine!=null){ svc.engine.stop(); svc.engine=null; }
    if(running) svc.status("Paused during payment app");
  }
  static void resumeAfterPayment(Context ctx){ poke(ctx); }
  static void stop(Context context) { context.stopService(new Intent(context, WakeWordService.class)); lastStatus = "off"; }

  @Override public IBinder onBind(Intent intent) { return null; }
  @Override public int onStartCommand(Intent intent, int flags, int id) {
    activeInstance = this;
    if (intent != null && PAUSE.equals(intent.getAction())) {
      manuallyPaused = true; release();
      try { startForeground(NOTIFICATION_ID, foregroundNotification("Paused by you - mic is off. Tap Resume to listen again."),
        Build.VERSION.SDK_INT >= 30 ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE : 0); } catch (RuntimeException ignored) { }
      running = true; activeInstance = this; status("Paused by you - mic is off");
      return START_STICKY;
    }
    if (intent != null && RESUME.equals(intent.getAction())) manuallyPaused = false;
    if (intent != null && STOP.equals(intent.getAction())) {
      JarvisPrefs.get(this).edit().putBoolean(JarvisPrefs.WAKE_WORD, false).apply();
      stopForeground(true); stopSelf(); return START_NOT_STICKY;
    }
    try {
      Notification n = foregroundNotification("Say \"Hey Jarvis\" to talk");
      if (Build.VERSION.SDK_INT >= 30) startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
      else startForeground(NOTIFICATION_ID, n);
    } catch (RuntimeException e) { lastStatus = "Android blocked the microphone in background; open the app once"; stopSelf(); return START_NOT_STICKY; }
    running = true;
    // Clear the old permanent legacy latch: the on-device engine is the way.
    if (JarvisPrefs.get(this).getBoolean("wake.legacy", false))
      JarvisPrefs.get(this).edit().putBoolean("wake.legacy", false).apply();
    ensureWakeLock();
    if (!SpeechRecognizer.isRecognitionAvailable(this)) { lastStatus = "no speech recognizer on this phone (install Google app)"; stopSelf(); return START_NOT_STICKY; }
    BeepMuter.restore(this);
    watchMicrophone();
    registerScreenReceiver();
    if (intent != null && POKE.equals(intent.getAction())) {
      if (paused()) {
        handler.removeCallbacks(loopTask);
        release();
      } else {
        // Handoff from Live voice or VoiceCommandActivity: clear any stale latch and resume cleanly.
        cooldownUntil = 0;
        otherMic = false;
        otherMicFreeSince = 0;
        errorsInRow = 0;
        if (listening && SystemClock.elapsedRealtime() - lastActivityAt > 4000L) release();
        handler.removeCallbacks(loopTask);
        handler.postDelayed(loopTask, 350);
      }
    } else {
      handler.removeCallbacksAndMessages(null);
      lastActivityAt = SystemClock.elapsedRealtime();
      if (!paused()) handler.post(loopTask);
    }
    handler.removeCallbacks(watchdogTask);
    handler.postDelayed(watchdogTask, WATCHDOG_INTERVAL_MS);
    return START_STICKY;
  }

  private void ensureWakeLock() {
    try {
      if (wakeLock == null) {
        PowerManager pm = getSystemService(PowerManager.class);
        if (pm != null) {
          wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "VishalJarvis:wakeword");
          wakeLock.setReferenceCounted(false);
        }
      }
      if (wakeLock != null && !wakeLock.isHeld()) wakeLock.acquire(10000L); // battery: never hold permanently; FGS+AudioRecord keep us alive
    } catch (RuntimeException ignored) { }
  }

  private void registerScreenReceiver() {
    if (screenReceiverRegistered) return;
    try {
      IntentFilter filter = new IntentFilter();
      filter.addAction(Intent.ACTION_SCREEN_OFF);
      filter.addAction(Intent.ACTION_SCREEN_ON);
      filter.addAction(Intent.ACTION_USER_PRESENT);
      if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
      else registerReceiver(screenReceiver, filter);
      screenReceiverRegistered = true;
    } catch (RuntimeException ignored) { screenReceiverRegistered = false; }
  }

  @Override public void onTaskRemoved(Intent rootIntent) {
    super.onTaskRemoved(rootIntent);
    if (JarvisPrefs.wakeWord(this)) {
      try {
        Intent restart = new Intent(getApplicationContext(), WakeWordService.class).setAction(POKE);
        PendingIntent pi = PendingIntent.getForegroundService(getApplicationContext(), 19, restart,
          PendingIntent.FLAG_ONE_SHOT | PendingIntent.FLAG_IMMUTABLE);
        AlarmManager alarms = getSystemService(AlarmManager.class);
        if (alarms != null) alarms.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + 1500L, pi);
      } catch (RuntimeException ignored) { }
    }
  }

  private Notification foregroundNotification(String text) {
    NotificationManager manager = getSystemService(NotificationManager.class);
    manager.createNotificationChannel(new NotificationChannel(CHANNEL, "Hey Jarvis wake word", NotificationManager.IMPORTANCE_MIN));
    PendingIntent open = PendingIntent.getActivity(this, 11, new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(JarvisPrefs.EXTRA_AUTO_VOICE, true),
      PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    PendingIntent stop = PendingIntent.getService(this, 12, new Intent(this, WakeWordService.class).setAction(STOP), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    PendingIntent pauseResume = PendingIntent.getService(this, 14,
      new Intent(this, WakeWordService.class).setAction(manuallyPaused ? RESUME : PAUSE),
      PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    return new Notification.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.ic_btn_speak_now)
      .setContentTitle(manuallyPaused ? "VJ wake word paused" : "VJ is listening for its name").setContentText(text)
      .setContentIntent(open).setOngoing(true).setShowWhen(false)
      .addAction(new Notification.Action.Builder(null, manuallyPaused ? "Resume" : "Pause mic", pauseResume).build())
      .addAction(new Notification.Action.Builder(null, "Turn off", stop).build()).build();
  }

  /** Pause only while the mic is needed elsewhere: a Live call, Jarvis speaking, or right after a wake. */
  private boolean paused() { return manuallyPaused || PaymentGuard.active() || PhoneCallGuard.isCarrierCallActive() || LiveVoiceService.running || LiveVoiceService.liveSessionClaimed || VoiceCommandActivity.active || AiTaskEvents.speaking || micBusy() || SystemClock.elapsedRealtime() < cooldownUntil; }

  /** Watch other recordings so the keyboard microphone (Gboard voice typing etc.) always wins. */
  private void watchMicrophone() {
    if (recordingCallback != null) return;
    try {
      audio = getSystemService(AudioManager.class);
      recordingCallback = new AudioManager.AudioRecordingCallback() {
        @Override public void onRecordingConfigChanged(List<AudioRecordingConfiguration> configs) { onRecordings(configs); }
      };
      audio.registerAudioRecordingCallback(recordingCallback, handler);
    } catch (RuntimeException ignored) { recordingCallback = null; }
  }

  private void onRecordings(List<AudioRecordingConfiguration> configs) {
    // Ignore OUR OWN recording: previously the engine's own AudioRecord was
    // counted as "another app", latching otherMic forever after any release.
    int count = 0; boolean silenced = false;
    if (configs != null) for (AudioRecordingConfiguration c : configs) {
      if (isOwnRecording(c)) continue;
      count++;
      if (Build.VERSION.SDK_INT >= 29 && c.isClientSilenced()) silenced = true;
    }
    boolean ownTail = !listening && SystemClock.elapsedRealtime() - ownMicStoppedAt < 1200;
    boolean busy = listening ? (count >= 2 || silenced) : (count >= 1 && !ownTail);
    if (busy) {
      otherMicFreeSince = 0;
      if (!otherMic) { otherMic = true; release(); status("Paused: another app is using the microphone"); }
    } else if (otherMic && otherMicFreeSince == 0) {
      otherMicFreeSince = SystemClock.elapsedRealtime();
      handler.removeCallbacks(loopTask);
      handler.postDelayed(loopTask, 1200);
    }
  }

  /** Our own engine recording, identified by audio session id
   *  (getClientUid is a hidden SystemApi and does not compile). */
  private boolean isOwnRecording(AudioRecordingConfiguration c) {
    return WakeEngine.diagSessionId != 0
      && c.getClientAudioSessionId() == WakeEngine.diagSessionId;
  }

  private boolean otherAppRecording() {
    try {
      if (audio == null) return false;
      for (AudioRecordingConfiguration c : audio.getActiveRecordingConfigurations())
        if (!isOwnRecording(c)) return true;
    } catch (RuntimeException ignored) { }
    return false;
  }

  private boolean micBusy() {
    if (!otherMic) {
      try {
        if (!listening && audio != null && otherAppRecording()) {
          if (SystemClock.elapsedRealtime() - ownMicStoppedAt < 1200) return true;
          otherMic = true; otherMicFreeSince = 0;
        }
      } catch (RuntimeException ignored) { }
      return otherMic;
    }
    if (otherMicFreeSince != 0 && SystemClock.elapsedRealtime() - otherMicFreeSince > 1100) {
      try { if (audio != null && !audio.getActiveRecordingConfigurations().isEmpty()) { otherMicFreeSince = 0; return true; } } catch (RuntimeException ignored) { }
      otherMic = false; return false;
    }
    if (otherMicFreeSince == 0) {
      try { if (audio != null && audio.getActiveRecordingConfigurations().isEmpty()) otherMicFreeSince = SystemClock.elapsedRealtime(); } catch (RuntimeException ignored) { }
    }
    return true;
  }

  /** Show what the wake word is doing in the ongoing notification, so problems are visible. */
  private void status(String text) {
    lastStatus = text;
    String line = text + (lastHeard.isEmpty() ? "" : " · heard: \"" + lastHeard + "\"");
    if (line.equals(shownText)) return;
    shownText = line;
    try { getSystemService(NotificationManager.class).notify(NOTIFICATION_ID, foregroundNotification(line)); } catch (RuntimeException ignored) { }
  }

  private static String errorName(int error) {
    switch (error) {
      case SpeechRecognizer.ERROR_NETWORK: case SpeechRecognizer.ERROR_NETWORK_TIMEOUT: return "no internet for speech recognition";
      case SpeechRecognizer.ERROR_AUDIO: return "microphone is busy in another app";
      case SpeechRecognizer.ERROR_SERVER: return "speech server error";
      case SpeechRecognizer.ERROR_RECOGNIZER_BUSY: return "speech recognizer busy";
      case 10: return "too many requests, slowing down";
      case 11: return "speech server disconnected";
      case 12: case 13: return "language not available, switching to English";
      default: return "speech error " + error;
    }
  }

  private void loop() {
    if (!running) return;
    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { lastStatus = "needs microphone permission"; stopSelf(); return; }
    if (paused()) {
      release();
      BeepMuter.unmuteNow();
      if (manuallyPaused) status("Paused by you - mic is off. The green mic dot means VJ is listening for \"Hey Jarvis\" only.");
      else if (PhoneCallGuard.isCarrierCallActive() || LiveVoiceService.running || otherMic || VoiceCommandActivity.active) {
        status(PhoneCallGuard.isCarrierCallActive() ? "Paused during phone call" : LiveVoiceService.running ? "Paused during the voice call" : otherMic ? "Paused: another app is using the microphone" : "Talking with you");
      }
      handler.removeCallbacks(loopTask);
      handler.postDelayed(loopTask, 5000); // battery: was 400-1000ms polling
      return;
    }
    if (listening) return;
    if (engineMode || WakeEngine.modelsReady(this) || !JarvisPrefs.get(this).getBoolean("wake.legacy", false)) {
      if (engine == null) {
        engineMode = true; listening = true;
        lastActivityAt = SystemClock.elapsedRealtime();
        status("Listening on-device · say \"Hey Jarvis\"");
        engine = new WakeEngine(this, new WakeEngine.Listener(){
          public void onWake(float score){ handler.post(() -> { listening=false; if(engine!=null){engine.stop();engine=null;} wake(""); }); }
          public void onError(String msg){ handler.post(() -> { listening=false; engine=null;
            if(++engineRetries<=5){ status("Wake model retry "+engineRetries+"/5: "+msg); handler.postDelayed(loopTask,3000L*engineRetries); }
            else { engineRetries=0; status("Wake engine problem: "+msg+" - retrying. Open Wake Test in Jarvis Pro settings."); handler.postDelayed(loopTask,15000); } }); }
        });
        engine.start();
      }
      return;
    }
    try {
      if (recognizer == null) {
        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(listener);
      }
      Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language())
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language())
        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        // Balanced window so outdoor background noise cannot lock a session indefinitely.
        .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 10000L)
        .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
        .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1400L)
        .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName());
      listening = true;
      listenStartedAt = SystemClock.elapsedRealtime();
      lastActivityAt = listenStartedAt;
      BeepMuter.mute(this); // silence the start "ding"
      recognizer.startListening(intent);
      status("Listening · say \"Hey VJ\" or \"Hey Jarvis\"");
    } catch (RuntimeException e) {
      listening = false;
      release();
      handler.removeCallbacks(loopTask);
      handler.postDelayed(loopTask, 3000);
    }
  }

  private final RecognitionListener listener = new RecognitionListener() {
    public void onReadyForSpeech(Bundle params) {
      errorsInRow = 0;
      lastActivityAt = SystemClock.elapsedRealtime();
      BeepMuter.unmuteLater(700);
    }
    public void onBeginningOfSpeech() { lastActivityAt = SystemClock.elapsedRealtime(); }
    public void onRmsChanged(float rms) { }
    public void onBufferReceived(byte[] buffer) { }
    public void onEndOfSpeech() { lastActivityAt = SystemClock.elapsedRealtime(); BeepMuter.mute(WakeWordService.this); }
    public void onError(int error) {
      listening = false;
      ownMicStoppedAt = SystemClock.elapsedRealtime();
      lastActivityAt = ownMicStoppedAt;
      BeepMuter.unmuteLater(600);
      // If we already heard "Hey Jarvis" in partial results before an outdoor timeout/no-match, wake immediately!
      if (pendingPartialCommand != null) {
        String cmd = pendingPartialCommand;
        pendingPartialCommand = null;
        handler.removeCallbacks(partialWakeTask);
        wake(cmd);
        return;
      }
      if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) { lastStatus = "needs microphone permission"; stopSelf(); return; }
      errorsInRow++;
      if ((error == 12 || error == 13) && !"en-IN".equals(language)) { language = "en-IN"; release(); }
      if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT && errorsInRow >= 2) status("Problem: " + errorName(error));
      long delay = error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ? 1800
        : error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ? 200
        : Math.min(12000, 900L * errorsInRow);
      // Recreate recognizer cleanly on client/busy/server errors or after repeated timeouts so it never goes stale.
      if (error == SpeechRecognizer.ERROR_CLIENT || error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY
          || error == SpeechRecognizer.ERROR_SERVER || error == 11 || errorsInRow >= 6) {
        release();
        if (errorsInRow >= 6) errorsInRow = 0;
      }
      handler.removeCallbacks(loopTask);
      handler.postDelayed(loopTask, delay);
    }
    public void onResults(Bundle results) {
      listening = false;
      ownMicStoppedAt = SystemClock.elapsedRealtime();
      lastActivityAt = ownMicStoppedAt;
      pendingPartialCommand = null;
      handler.removeCallbacks(partialWakeTask);
      BeepMuter.unmuteLater(600);
      if (!check(results)) {
        handler.removeCallbacks(loopTask);
        handler.postDelayed(loopTask, 150);
      }
    }
    /** Check partial transcripts too so outdoor background noise never prevents "Hey Jarvis" from waking. */
    public void onPartialResults(Bundle partial) {
      lastActivityAt = SystemClock.elapsedRealtime();
      ArrayList<String> heard = partial == null ? null : partial.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
      if (heard == null) return;
      for (String phrase : heard) {
        if (phrase == null) continue;
        Matcher m = WAKE.matcher(phrase.toLowerCase(Locale.ROOT));
        if (m.find()) {
          String cmd = VoiceCommandActivity.stripWakeWord(phrase.substring(Math.min(phrase.length(), m.start())));
          pendingPartialCommand = cmd;
          handler.removeCallbacks(partialWakeTask);
          handler.postDelayed(partialWakeTask, PARTIAL_WAKE_GRACE_MS);
          return;
        }
      }
    }
    public void onEvent(int type, Bundle params) { }
  };

  private boolean check(Bundle bundle) {
    ArrayList<String> heard = bundle == null ? null : bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
    if (heard == null) return false;
    if (!heard.isEmpty() && heard.get(0) != null && !heard.get(0).trim().isEmpty()) {
      String first = heard.get(0).trim();
      lastHeard = first.length() > 40 ? first.substring(0, 40) + "…" : first;
    }
    for (String phrase : heard) {
      if (phrase == null) continue;
      String lower = phrase.toLowerCase(Locale.ROOT);
      Matcher m = WAKE.matcher(lower);
      if (m.find()) { wake(VoiceCommandActivity.stripWakeWord(phrase.substring(Math.min(phrase.length(), m.start())))); return true; }
    }
    return false;
  }

  private void wake(String command) {
    pendingPartialCommand = null;
    handler.removeCallbacks(partialWakeTask);
    cooldownUntil = SystemClock.elapsedRealtime() + 5000;
    release();
    try {
      Vibrator vibrator = getSystemService(Vibrator.class);
      if (vibrator != null) vibrator.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE));
    } catch (RuntimeException ignored) { }
    // Hands-free popup: answers on top of whatever is on screen (or the lock screen) without opening the app.
    Intent open = new Intent(this, VoiceCommandActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP)
      .putExtra(VoiceCommandActivity.EXTRA_COMMAND, command == null ? "" : command).putExtra(JarvisPrefs.EXTRA_FROM_WAKE, true);
    wakeScreen();
    boolean started = false;
    if (AiTaskEvents.visible || Build.VERSION.SDK_INT < 29 || Settings.canDrawOverlays(this)) {
      try { startActivity(open); started = true; } catch (RuntimeException ignored) { }
    }
    if (!started) {
      // Without "display over other apps" Android only lets us offer a tap-to-talk alert.
      NotificationManager manager = getSystemService(NotificationManager.class);
      manager.createNotificationChannel(new NotificationChannel("wake_alert", "Jarvis heard you", NotificationManager.IMPORTANCE_HIGH));
      PendingIntent tap = PendingIntent.getActivity(this, 13, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
      manager.notify(513, new Notification.Builder(this, "wake_alert").setSmallIcon(android.R.drawable.ic_btn_speak_now)
        .setContentTitle("Yes? Tap to talk to Jarvis").setContentText("Allow \"Display over other apps\" in Jarvis Pro settings to open instantly.")
        .setCategory(Notification.CATEGORY_CALL).setContentIntent(tap).setFullScreenIntent(tap, true).setAutoCancel(true).setTimeoutAfter(15000).build());
    }
    status("Heard you");
    handler.removeCallbacks(loopTask);
    handler.postDelayed(loopTask, 5500);
  }

  /** Light the screen briefly so the user sees Jarvis answering on the lock screen. */
  @SuppressWarnings("deprecation")
  private void wakeScreen() {
    try {
      PowerManager power = getSystemService(PowerManager.class);
      if (power != null && !power.isInteractive()) {
        PowerManager.WakeLock screen = power.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP | PowerManager.ON_AFTER_RELEASE, "VishalJarvis:screen");
        screen.acquire(5000);
      }
    } catch (RuntimeException ignored) { }
  }

  private String language() {
    if (language == null) language = JarvisPrefs.get(this).getString("language", "bn-IN");
    return language;
  }

  private void release() {
    pendingPartialCommand = null;
    handler.removeCallbacks(partialWakeTask);
    if (listening) ownMicStoppedAt = SystemClock.elapsedRealtime();
    listening = false;
    if (engine != null) { engine.stop(); engine = null; }
    if (recognizer != null) { try { recognizer.cancel(); recognizer.destroy(); } catch (RuntimeException ignored) { } recognizer = null; }
  }

  @Override public void onDestroy() {
    if (activeInstance == this) activeInstance = null;
    running = false;
    BeepMuter.unmuteNow();
    if (screenReceiverRegistered) {
      try { unregisterReceiver(screenReceiver); } catch (RuntimeException ignored) { }
      screenReceiverRegistered = false;
    }
    try { if (audio != null && recordingCallback != null) audio.unregisterAudioRecordingCallback(recordingCallback); } catch (RuntimeException ignored) { }
    recordingCallback = null;
    try { if (wakeLock != null && wakeLock.isHeld()) wakeLock.release(); } catch (RuntimeException ignored) { }
    handler.removeCallbacksAndMessages(null);
    if (engine != null) { engine.stop(); engine = null; }
    release();
    if (!"off".equals(lastStatus)) lastStatus = "stopped";
    super.onDestroy();
  }
}
