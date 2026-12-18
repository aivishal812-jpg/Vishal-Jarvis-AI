package com.myraa.mobile;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.graphics.drawable.Icon;
import android.os.*;

/**
 * Runs an explicitly started Live voice session as a native Android ongoing voice call
 * ({@link Notification.CallStyle#forOngoingCall}) inside a microphone + mediaPlayback foreground
 * service. When the user presses Back, Home, or switches apps, Android 12+ and OEM dynamic capsules
 * such as Xiaomi HyperOS HyperIsland natively render the ongoing call capsule ("V Jarvis Voice")
 * and expanded call card ("V Jarvis Voice · Jarvis") with working Hang up and Mute/Unmute controls.
 */
public final class LiveVoiceService extends Service {
  public static final String STOP = "com.myraa.mobile.STOP_LIVE";
  public static final String PAUSE = "com.myraa.mobile.PAUSE_LIVE";
  public static final String ACTION_FOREGROUND = "com.myraa.mobile.LIVE_FOREGROUND";
  public static final String ACTION_SET_MUTED = "com.myraa.mobile.LIVE_SET_MUTED";
  public static final String EXTRA_FOREGROUND = "foreground";
  public static final String EXTRA_MUTED = "muted";

  static final String CHANNEL_ID = "live_voice_call_v2";
  static final String LEGACY_CHANNEL_ID = "live_voice";
  static final String PILL_TITLE = "VJ Voice";
  static final String BRAND_SUBTITLE = "Jarvis";
  static final int NOTIFICATION_ID = 42;

  public static volatile boolean running, overlayVisible, paused, liveSessionClaimed;
  public static volatile boolean appInForeground = true;
  private static final java.util.concurrent.atomic.AtomicInteger SESSION_SEQ = new java.util.concurrent.atomic.AtomicInteger();

  private int instanceSessionSeq;
  private boolean endChimePlayed;
  private long callStartTimeMs;
  private Bitmap activeOrbBitmap;
  private Bitmap mutedOrbBitmap;

  /** Marks that an explicit live voice call is starting so WakeWordService yields cleanly. */
  public static void claimSession() {
    SESSION_SEQ.incrementAndGet();
    liveSessionClaimed = true;
  }

  /** Releases the live session claim after an explicit hangup or end of call. */
  public static void releaseClaim() {
    SESSION_SEQ.incrementAndGet();
    liveSessionClaimed = false;
  }

  /** Notifies the running LiveVoiceService whether Vishal Jarvis is currently on screen. */
  public static void setAppForeground(Context context, boolean inForeground) {
    appInForeground = inForeground;
    if (!running || context == null) return;
    try {
      Intent intent = new Intent(context, LiveVoiceService.class)
        .setAction(ACTION_FOREGROUND)
        .putExtra(EXTRA_FOREGROUND, inForeground);
      context.startService(intent);
    } catch (RuntimeException ignored) { }
  }

  /** Sets Live microphone mute state directly (e.g. from voice command "mute" / "মিউট করো"). */
  public static void setMuted(Context context, boolean muted) {
    paused = muted;
    if (!running || context == null) return;
    try {
      Intent intent = new Intent(context, LiveVoiceService.class)
        .setAction(ACTION_SET_MUTED)
        .putExtra(EXTRA_MUTED, muted);
      context.startService(intent);
    } catch (RuntimeException ignored) { }
  }

  @Override public IBinder onBind(Intent intent) { return null; }

  @Override public int onStartCommand(Intent intent, int flags, int id) {
    String action = intent == null ? null : intent.getAction();
    if (STOP.equals(action)) {
      end(true); // explicit hangup (island/notification/Telecom): chime once
      return START_NOT_STICKY;
    }
    if (PAUSE.equals(action)) {
      toggleMute();
      return START_NOT_STICKY;
    }
    if (ACTION_SET_MUTED.equals(action)) {
      boolean nextMuted = intent.getBooleanExtra(EXTRA_MUTED, true);
      applyMuted(nextMuted, false); // in-app originated: do not broadcast back (loop)
      return START_NOT_STICKY;
    }
    if (ACTION_FOREGROUND.equals(action)) {
      appInForeground = intent.getBooleanExtra(EXTRA_FOREGROUND, false);
      return START_NOT_STICKY;
    }

    if (intent != null && intent.hasExtra(EXTRA_FOREGROUND)) {
      appInForeground = intent.getBooleanExtra(EXTRA_FOREGROUND, true);
    }
    instanceSessionSeq = SESSION_SEQ.get();
    liveSessionClaimed = true;
    if (!running || callStartTimeMs <= 0L) {
      callStartTimeMs = System.currentTimeMillis();
    }
    if (intent != null && intent.hasExtra(EXTRA_MUTED)) {
      paused = intent.getBooleanExtra(EXTRA_MUTED, false);
    } else if (!running) {
      paused = false;
    }

    overlayVisible = false;
    boolean freshSession = !running;
    acquireLocks();
    // Start chime exactly once per session, BEFORE the Telecom call is
    // placed: placing the call switches audio routing/mode, which ducked
    // and cut the chime tail when it raced the chime. The notification
    // (foreground-service requirement) posts immediately; only the Telecom
    // connection waits for the chime to finish (~1.35 s, Connecting UI is
    // showing meanwhile). Renew/reconnect places immediately as before.
    if (freshSession) {
      endChimePlayed = false;
      LiveChime.playStart(this);
    }
    postOngoingCallNotification();
    running = true;
    long chimeWaitMs = freshSession ? LiveChime.millisRemaining() : 0L;
    if (chimeWaitMs > 80L) {
      final int seq = instanceSessionSeq;
      new Handler(Looper.getMainLooper()).postDelayed(() -> {
        if (running && instanceSessionSeq == seq) {
          JarvisCallConnectionService.placeCall(LiveVoiceService.this);
        }
      }, chimeWaitMs + 60L);
    } else {
      JarvisCallConnectionService.placeCall(this);
    }
    BeepMuter.unmuteNow();
    return START_NOT_STICKY;
  }

  private void ensureCallChannel(NotificationManager manager) {
    if (manager == null) return;
    try {
      // Remove legacy low-importance channel so users see one clean call channel in system settings.
      manager.deleteNotificationChannel(LEGACY_CHANNEL_ID);
    } catch (RuntimeException ignored) { }

    NotificationChannel existing = manager.getNotificationChannel(CHANNEL_ID);
    if (existing != null) return;

    // IMPORTANCE_HIGH with null sound & disabled vibration keeps the call silent while ensuring
    // Android 12+ ongoing-call status chips and Xiaomi HyperOS HyperIsland promote it natively.
    NotificationChannel channel = new NotificationChannel(
      CHANNEL_ID,
      PILL_TITLE,
      NotificationManager.IMPORTANCE_HIGH
    );
    channel.setDescription("Ongoing VJ Voice live call controls");
    channel.setSound(null, null);
    channel.enableVibration(false);
    channel.setShowBadge(false);
    channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
    manager.createNotificationChannel(channel);
  }

  private void postOngoingCallNotification() {
    NotificationManager manager = getSystemService(NotificationManager.class);
    ensureCallChannel(manager);

    PendingIntent openIntent = PendingIntent.getActivity(
      this, 0,
      new Intent(this, MainActivity.class)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
      PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
    );
    PendingIntent hangUpIntent = PendingIntent.getService(
      this, 1,
      new Intent(this, LiveVoiceService.class).setAction(STOP),
      PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
    );
    PendingIntent muteIntent = PendingIntent.getService(
      this, 2,
      new Intent(this, LiveVoiceService.class).setAction(PAUSE),
      PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
    );

    Bitmap orbBitmap = getOrbBitmap(paused);
    Notification notification = buildOngoingCallNotification(openIntent, hangUpIntent, muteIntent, orbBitmap, true);
    try {
      startAsForeground(notification);
    } catch (IllegalArgumentException callStyleError) {
      // Safe fallback if a device ROM rejects CallStyle with the active foreground service type.
      Notification fallback = buildOngoingCallNotification(openIntent, hangUpIntent, muteIntent, orbBitmap, false);
      startAsForeground(fallback);
    }
  }

  private void startAsForeground(Notification notification) {
    if (Build.VERSION.SDK_INT >= 30) {
      int type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        | ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK;
      if (Build.VERSION.SDK_INT >= 34) {
        type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL;
      }
      try {
        startForeground(NOTIFICATION_ID, notification, type);
      } catch (RuntimeException phoneCallTypeRejected) {
        startForeground(NOTIFICATION_ID, notification,
          ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            | ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
      }
    } else {
      startForeground(NOTIFICATION_ID, notification);
    }
  }

  private PowerManager.WakeLock wakeLock;
  private android.net.wifi.WifiManager.WifiLock wifiLock;

  /** Keeps CPU + Wi-Fi awake so the Live socket/audio survive backgrounding. */
  private void acquireLocks() {
    try {
      if (wakeLock == null) {
        PowerManager pm = getSystemService(PowerManager.class);
        if (pm != null) {
          wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Jarvis:LiveVoiceCall");
          wakeLock.setReferenceCounted(false);
        }
      }
      if (wakeLock != null && !wakeLock.isHeld()) wakeLock.acquire(2*60*60*1000L); // failsafe timeout
    } catch (RuntimeException ignored) { }
    try {
      if (wifiLock == null) {
        android.net.wifi.WifiManager wm =
          (android.net.wifi.WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
        if (wm != null) {
          wifiLock = wm.createWifiLock(android.net.wifi.WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "Jarvis:LiveVoiceCall");
          wifiLock.setReferenceCounted(false);
        }
      }
      if (wifiLock != null && !wifiLock.isHeld()) wifiLock.acquire();
    } catch (RuntimeException ignored) { }
  }

  private void releaseLocks() {
    try { if (wakeLock != null && wakeLock.isHeld()) wakeLock.release(); } catch (RuntimeException ignored) { }
    try { if (wifiLock != null && wifiLock.isHeld()) wifiLock.release(); } catch (RuntimeException ignored) { }
  }

  private Notification buildOngoingCallNotification(
      PendingIntent openIntent,
      PendingIntent hangUpIntent,
      PendingIntent muteIntent,
      Bitmap orbBitmap,
      boolean useCallStyle) {
    String subtitle = paused ? (BRAND_SUBTITLE + " · Muted") : BRAND_SUBTITLE;
    Icon muteIcon = Icon.createWithResource(
      this,
      paused ? R.drawable.ic_call_mic_on : R.drawable.ic_call_mic_off
    );
    Notification.Action muteAction = new Notification.Action.Builder(
      muteIcon,
      paused ? "Unmute" : "Mute",
      muteIntent
    ).build();

    Notification.Builder builder = new Notification.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_jarvis_call_small)
      .setContentTitle(PILL_TITLE)
      .setContentText(subtitle)
      .setSubText(BRAND_SUBTITLE)
      .setContentIntent(openIntent)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setCategory(Notification.CATEGORY_CALL)
      .setVisibility(Notification.VISIBILITY_PUBLIC)
      .setUsesChronometer(true)
      .setShowWhen(true)
      .setWhen(callStartTimeMs > 0L ? callStartTimeMs : System.currentTimeMillis())
      .setColor(Color.rgb(32, 112, 245));

    if (orbBitmap != null) {
      builder.setLargeIcon(orbBitmap);
    }

    if (useCallStyle && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      Person.Builder personBuilder = new Person.Builder()
        .setName(PILL_TITLE)
        .setImportant(true);
      if (orbBitmap != null) {
        personBuilder.setIcon(Icon.createWithBitmap(orbBitmap));
      }
      Person caller = personBuilder.build();
      Notification.CallStyle callStyle = Notification.CallStyle.forOngoingCall(caller, hangUpIntent)
        .setIsVideo(false)
        .setDeclineButtonColorHint(Color.rgb(242, 100, 100));
      builder
        .setStyle(callStyle)
        .addPerson(caller)
        .addAction(muteAction);
    } else {
      builder
        .setColorized(true)
        .addAction(new Notification.Action.Builder(null, "Hang up", hangUpIntent).build())
        .addAction(muteAction);
    }

    Notification notification = builder.build();
    // Xiaomi HyperIsland pill/expanded card on the same notification;
    // ignored everywhere else (standard CallStyle dock/shade fallback).
    HyperIsland.attach(this, notification, paused,
      callStartTimeMs > 0L ? callStartTimeMs : System.currentTimeMillis(),
      hangUpIntent, muteIntent);
    return notification;
  }

  private Bitmap getOrbBitmap(boolean isMuted) {
    if (isMuted) {
      if (mutedOrbBitmap == null || mutedOrbBitmap.isRecycled()) {
        mutedOrbBitmap = createOrbAvatarBitmap(true);
      }
      return mutedOrbBitmap;
    }
    if (activeOrbBitmap == null || activeOrbBitmap.isRecycled()) {
      activeOrbBitmap = createOrbAvatarBitmap(false);
    }
    return activeOrbBitmap;
  }

  /** Jarvis logo avatar for the native CallStyle card (matches app icon). */
  private static Bitmap createOrbAvatarBitmap(boolean muted) {
    return HyperIsland.createLogoBitmap(muted);
  }

  private void toggleMute() {
    applyMuted(!paused, true);
  }

  private void applyMuted(boolean nextMuted, boolean notifyActivity) {
    paused = nextMuted;
    postOngoingCallNotification();
    if (notifyActivity) {
      sendBroadcast(new Intent(PAUSE).setPackage(getPackageName()).putExtra("paused", paused));
    }
  }

  /**
   * Full session teardown. The hangup chime plays ONLY for an explicit
   * hangup action while the session is active (playChime=true, deduped);
   * task removal / process teardown must be completely silent.
   * Always disconnects the Telecom connection so no call lingers in the
   * system after hangup (a lingering self-managed call made Telecom play
   * its call-end tone when the task was later swiped from Recents).
   */
  private void end(boolean playChime) {
    if (playChime && running && !endChimePlayed) {
      endChimePlayed = true;
      LiveChime.playEnd(this);
    }
    JarvisCallConnectionService.endCall();
    releaseLocks();
    running = false;
    releaseClaim();
    overlayVisible = false;
    paused = false;
    callStartTimeMs = 0L;
    sendBroadcast(new Intent(STOP).setPackage(getPackageName()));
    stopForeground(true);
    cancelCallNotification();
    stopSelf();
  }

  private void cancelCallNotification() {
    try {
      NotificationManager manager = getSystemService(NotificationManager.class);
      if (manager != null) manager.cancel(NOTIFICATION_ID);
    } catch (RuntimeException ignored) { }
  }

  @Override public void onTaskRemoved(Intent root) {
    // Swiped from Recents: silent cleanup only — no chime, no call tone.
    end(false);
    super.onTaskRemoved(root);
  }

  @Override public void onDestroy() {
    // Reached via stopService() on in-app hangup too: tear the Telecom
    // call down here as well, silently, so nothing lingers in the system.
    JarvisCallConnectionService.endCall();
    stopForeground(true);
    cancelCallNotification();
    releaseLocks();
    running = false;
    if (instanceSessionSeq == SESSION_SEQ.get()) {
      liveSessionClaimed = false;
    }
    overlayVisible = false;
    paused = false;
    callStartTimeMs = 0L;
    if (activeOrbBitmap != null) {
      activeOrbBitmap.recycle();
      activeOrbBitmap = null;
    }
    if (mutedOrbBitmap != null) {
      mutedOrbBitmap.recycle();
      mutedOrbBitmap = null;
    }
    super.onDestroy();
  }
}
