package com.myraa.mobile;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.telecom.Connection;
import android.telecom.ConnectionRequest;
import android.telecom.ConnectionService;
import android.telecom.DisconnectCause;
import android.telecom.PhoneAccount;
import android.telecom.PhoneAccountHandle;
import android.telecom.TelecomManager;

/**
 * Self-managed VoIP call integration (the same structure ChatGPT Voice uses):
 * Jarvis registers its own {@link PhoneAccount} with Telecom and reports each
 * Live voice session as an outgoing self-managed call. Telecom then owns the
 * system call state — status-bar chip, OEM dynamic island/capsule promotion,
 * audio routing and interruption by real phone calls — while Jarvis keeps its
 * own in-app UI and the CallStyle ongoing-call notification.
 *
 * Everything is best-effort: if Telecom is unavailable or rejects the call,
 * the Live session and its foreground-service notification still work.
 */
public final class JarvisCallConnectionService extends ConnectionService {
  private static final String ACCOUNT_ID = "jarvis_voice";
  private static volatile JarvisConnection activeConnection;
  private static volatile boolean placing;

  public static PhoneAccountHandle handle(Context context) {
    return new PhoneAccountHandle(
      new ComponentName(context.getPackageName(), JarvisCallConnectionService.class.getName()),
      ACCOUNT_ID);
  }

  /** Registers (idempotently) the self-managed Jarvis Voice phone account. */
  public static void registerAccount(Context context) {
    try {
      TelecomManager telecom = context.getSystemService(TelecomManager.class);
      if (telecom == null) return;
      PhoneAccount account = PhoneAccount.builder(handle(context), "Jarvis Voice")
        .setCapabilities(PhoneAccount.CAPABILITY_SELF_MANAGED)
        .setShortDescription("Jarvis live voice call")
        .build();
      telecom.registerPhoneAccount(account);
    } catch (RuntimeException ignored) { }
  }

  /** Reports a new outgoing self-managed call to Telecom. Safe to call repeatedly. */
  public static void placeCall(Context context) {
    if (activeConnection != null || placing) return;
    try {
      registerAccount(context);
      TelecomManager telecom = context.getSystemService(TelecomManager.class);
      if (telecom == null) return;
      placing = true;
      Bundle extras = new Bundle();
      extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle(context));
      extras.putBoolean(TelecomManager.EXTRA_START_CALL_WITH_SPEAKERPHONE, true);
      telecom.placeCall(Uri.fromParts(PhoneAccount.SCHEME_TEL, "jarvis", null), extras);
    } catch (RuntimeException ignored) {
      placing = false;
    }
  }

  /** Ends the Telecom call (local hangup). Safe when no call is active. */
  public static void endCall() {
    JarvisConnection connection = activeConnection;
    activeConnection = null;
    placing = false;
    if (connection == null) return;
    try {
      connection.setDisconnected(new DisconnectCause(DisconnectCause.LOCAL));
      connection.destroy();
    } catch (RuntimeException ignored) { }
  }

  public static boolean isCallActive() { return activeConnection != null; }

  @Override public Connection onCreateOutgoingConnection(PhoneAccountHandle account, ConnectionRequest request) {
    JarvisConnection connection = new JarvisConnection(getApplicationContext());
    connection.setConnectionProperties(Connection.PROPERTY_SELF_MANAGED);
    connection.setCallerDisplayName("Jarvis Voice", TelecomManager.PRESENTATION_ALLOWED);
    connection.setAddress(Uri.fromParts(PhoneAccount.SCHEME_TEL, "jarvis", null),
      TelecomManager.PRESENTATION_ALLOWED);
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      connection.setConnectionCapabilities(Connection.CAPABILITY_MUTE);
    }
    activeConnection = connection;
    placing = false;
    // Session is already connecting in-app; report dialing, then active once
    // Telecom has added the connection (state changes before that are dropped).
    connection.setDialing();
    android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    handler.postDelayed(() -> {
      if (activeConnection == connection) {
        try { connection.setActive(); } catch (RuntimeException ignored) { }
      }
    }, 400);
    return connection;
  }

  @Override public void onCreateOutgoingConnectionFailed(PhoneAccountHandle account, ConnectionRequest request) {
    placing = false;
  }

  @Override public Connection onCreateIncomingConnection(PhoneAccountHandle account, ConnectionRequest request) {
    return Connection.createFailedConnection(new DisconnectCause(DisconnectCause.ERROR));
  }

  static final class JarvisConnection extends Connection {
    private final Context appContext;

    JarvisConnection(Context context) { this.appContext = context; }

    @Override public void onDisconnect() {
      // System/island hangup during an active session: end Live exactly
      // like the in-app X (chime once, via STOP). If no session is running
      // (e.g. system tearing down after task removal), stay silent and do
      // not resurrect the service just to play a sound.
      if (activeConnection == this) activeConnection = null;
      if (LiveVoiceService.running) {
        try {
          appContext.startService(new Intent(appContext, LiveVoiceService.class)
            .setAction(LiveVoiceService.STOP));
        } catch (RuntimeException ignored) { }
      }
      try {
        setDisconnected(new DisconnectCause(DisconnectCause.LOCAL));
        destroy();
      } catch (RuntimeException ignored) { }
    }

    @Override public void onAbort() { onDisconnect(); }

    @Override public void onShowIncomingCallUi() {
      try {
        appContext.startActivity(new Intent(appContext, MainActivity.class)
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP));
      } catch (RuntimeException ignored) { }
    }
  }
}
