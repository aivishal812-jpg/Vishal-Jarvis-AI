package com.myraa.mobile;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.telephony.PhoneStateListener;
import android.telephony.TelephonyCallback;
import android.telephony.TelephonyManager;
import android.util.Log;

/**
 * Clean audio handover between VJ and a real carrier phone call.
 *
 * <p>Bug this fixes: asking VJ to call someone fired ACTION_CALL while the
 * Live session kept running — AudioCaptureEngine still held the microphone
 * in MODE_IN_COMMUNICATION with transient audio focus, the self-managed
 * Telecom "VJ Voice" connection stayed active next to the carrier call,
 * BeepMuter could leave streams muted, and cancelLive() re-armed the wake
 * recognizer into the call. Result: neither side could hear the other.
 *
 * <p>Now, before an outgoing call is placed (and when an incoming call
 * rings / goes off-hook), VJ fully lets go: Live ends silently (no chime),
 * capture stops (mic + focus + audio mode restored by AudioCaptureEngine),
 * the self-managed Telecom connection disconnects, streams unmute, and the
 * wake recognizer stays paused for the whole carrier call. When telephony
 * returns to idle, the wake word resumes. The island/Live system itself is
 * unchanged — it just never overlaps a real call any more.
 */
final class PhoneCallGuard {
  private static final String TAG = "VJPhoneCallGuard";
  private static final Handler main = new Handler(Looper.getMainLooper());

  private static volatile boolean carrierCallActive;
  private static volatile boolean outgoingExpected;
  private static volatile long handoverAtMs;
  private static volatile Runnable liveHandoverHook;
  private static Context app;
  private static boolean monitoring;
  private static Object telephonyCallback; // TelephonyCallback (API 31+) or PhoneStateListener

  private PhoneCallGuard() { }

  /** API 31+ call-state listener (separate class: TelephonyCallback is abstract). */
  private static final class CallStateCallback extends TelephonyCallback
      implements TelephonyCallback.CallStateListener {
    @Override public void onCallStateChanged(int state) { onCallState(state); }
  }

  static boolean isCarrierCallActive() { return carrierCallActive; }

  /** MainActivity registers how to end its Live session (capture, JS, TTS). */
  static void setLiveHandoverHook(Runnable hook) { liveHandoverHook = hook; }

  /** Start watching telephony state (idempotent; needs READ_PHONE_STATE). */
  static synchronized void ensureMonitoring(Context context) {
    if (context == null) return;
    app = context.getApplicationContext();
    if (monitoring) return;
    if (app.checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
        != PackageManager.PERMISSION_GRANTED) {
      // Outgoing handover still works without it; incoming-call detection
      // needs the grant, and the failsafe timer resumes the wake word.
      return;
    }
    try {
      TelephonyManager tm = app.getSystemService(TelephonyManager.class);
      if (tm == null) return;
      if (Build.VERSION.SDK_INT >= 31) {
        TelephonyCallback callback = new CallStateCallback();
        tm.registerTelephonyCallback(Runnable::run, callback);
        telephonyCallback = callback;
      } else {
        PhoneStateListener listener = new PhoneStateListener() {
          @Override public void onCallStateChanged(int state, String number) {
            onCallState(state);
          }
        };
        tm.listen(listener, PhoneStateListener.LISTEN_CALL_STATE);
        telephonyCallback = listener;
      }
      monitoring = true;
    } catch (RuntimeException e) {
      Log.w(TAG, "telephony monitoring unavailable: " + e.getClass().getSimpleName());
    }
  }

  /**
   * Called by MobileActions immediately BEFORE ACTION_CALL. Ends Live and
   * releases every audio resource so the carrier call starts clean.
   */
  static void prepareOutgoingCall(Context context) {
    ensureMonitoring(context);
    carrierCallActive = true;
    outgoingExpected = true;
    handoverAtMs = System.currentTimeMillis();
    handover(true);
    scheduleFailsafe();
  }

  /** ACTION_CALL could not be started at all: give audio back to VJ. */
  static void outgoingCallFailed(Context context) {
    if (!outgoingExpected) return;
    outgoingExpected = false;
    carrierCallActive = false;
    resumeAfterCall(context);
  }

  private static void onCallState(int state) {
    Context context = app;
    if (context == null) return;
    if (state == TelephonyManager.CALL_STATE_RINGING
        || state == TelephonyManager.CALL_STATE_OFFHOOK) {
      boolean wasActive = carrierCallActive;
      carrierCallActive = true;
      if (!wasActive) {
        // Incoming call (or outgoing we did not place): same handover, but
        // never touch the audio mode — the system owns it during a call.
        handoverAtMs = System.currentTimeMillis();
        handover(false);
        scheduleFailsafe();
      }
      outgoingExpected = false;
    } else if (state == TelephonyManager.CALL_STATE_IDLE) {
      if (carrierCallActive || outgoingExpected) {
        carrierCallActive = false;
        outgoingExpected = false;
        resumeAfterCall(context);
      }
    }
  }

  /**
   * Release everything VJ holds that can fight a carrier call for audio.
   * Silent: no chime, the user is about to talk to a person.
   */
  private static void handover(boolean restoreAudioMode) {
    Context context = app;
    // 1. Wake recognizer off first so it cannot re-grab the mic mid-handover.
    WakeWordService.pauseForPhoneCall();
    // 2. End the Live session in the activity (capture stop restores mic,
    //    audio focus, speaker routing and the previous audio mode; JS and
    //    TTS stop too). No wake-word restart — cancelLive(false) in the hook.
    Runnable hook = liveHandoverHook;
    if (hook != null) {
      try { hook.run(); } catch (RuntimeException ignored) { }
    }
    // 3. Disconnect VJ's own self-managed Telecom call and stop its
    //    foreground service/notification so only the carrier call exists.
    JarvisCallConnectionService.endCall();
    if (context != null) {
      try { context.stopService(new Intent(context, LiveVoiceService.class)); }
      catch (RuntimeException ignored) { }
      try {
        android.app.NotificationManager nm =
            context.getSystemService(android.app.NotificationManager.class);
        if (nm != null) nm.cancel(LiveVoiceService.NOTIFICATION_ID);
      } catch (RuntimeException ignored) { }
    }
    LiveVoiceService.releaseClaim();
    // 4. Streams back on (BeepMuter must never leave a call muted).
    BeepMuter.unmuteNow();
    // 5. Before dialling only: if capture left MODE_IN_COMMUNICATION behind
    //    (previousMode captured mid-Live), hand the phone a clean NORMAL
    //    mode; the dialer/carrier sets MODE_IN_CALL itself. Never do this
    //    once a call is ringing/off-hook.
    if (restoreAudioMode && context != null) {
      try {
        AudioManager am = context.getSystemService(AudioManager.class);
        if (am != null && am.getMode() == AudioManager.MODE_IN_COMMUNICATION) {
          am.setMode(AudioManager.MODE_NORMAL);
        }
        if (am != null && am.isMicrophoneMute()) am.setMicrophoneMute(false);
      } catch (RuntimeException ignored) { }
    }
  }

  private static void resumeAfterCall(Context context) {
    BeepMuter.unmuteNow();
    // Hey VJ / Hey Jarvis works again after the call.
    WakeWordService.poke(context);
  }

  /**
   * Safety net for when telephony callbacks cannot run (READ_PHONE_STATE
   * denied) or a call never materialises: if, well after handover, the
   * phone is clearly not in a call, resume the wake word instead of
   * leaving it paused forever.
   */
  private static void scheduleFailsafe() {
    // Poll every second from 3s after handover. The old failsafe waited
    // 60s+ before resuming when telephony callbacks could not run
    // (READ_PHONE_STATE denied), so after a real call ended VJ stayed
    // silent for over a minute thinking the call was still going.
    main.postDelayed(new Runnable() {
      private int idleChecks;
      @Override public void run() {
        if (!carrierCallActive) return;
        Context context = app;
        if (context == null) return;
        long elapsed = System.currentTimeMillis() - handoverAtMs;
        boolean inCall = false;
        try {
          AudioManager am = context.getSystemService(AudioManager.class);
          if (am != null && (am.getMode() == AudioManager.MODE_IN_CALL
              || am.getMode() == AudioManager.MODE_IN_COMMUNICATION)) inCall = true;
        } catch (RuntimeException ignored) { }
        try {
          if (context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
              == PackageManager.PERMISSION_GRANTED) {
            TelephonyManager tm = context.getSystemService(TelephonyManager.class);
            if (tm != null && tm.getCallState() != TelephonyManager.CALL_STATE_IDLE) {
              inCall = true;
            }
          }
        } catch (RuntimeException ignored) { }
        if (inCall) { idleChecks = 0; }
        else if (elapsed > 8000L && ++idleChecks >= 2) {
          // Two consecutive idle seconds and the call had time to start:
          // it has ended (or never materialised). Resume within ~1s.
          carrierCallActive = false;
          outgoingExpected = false;
          resumeAfterCall(context);
          return;
        }
        main.postDelayed(this, 1000L);
      }
    }, 3000L);
  }
}
