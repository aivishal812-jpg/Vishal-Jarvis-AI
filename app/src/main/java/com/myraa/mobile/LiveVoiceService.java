package com.myraa.mobile;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

/** Keeps only an explicitly started Live call available while opening other apps. */
public final class LiveVoiceService extends Service {
  public static final String STOP = "com.myraa.mobile.STOP_LIVE";
  public static final String PAUSE = "com.myraa.mobile.PAUSE_LIVE";
  public static volatile boolean running, overlayVisible, paused;
  private WindowManager windows;
  private LinearLayout chip;
  private TextView pauseBtn;
  private View logoView;

  @Override public IBinder onBind(Intent intent) { return null; }

  @Override public int onStartCommand(Intent intent, int flags, int id) {
    if (intent != null && STOP.equals(intent.getAction())) { end(); return START_NOT_STICKY; }
    if (intent != null && PAUSE.equals(intent.getAction())) {
      togglePause();
      return START_NOT_STICKY;
    }
    paused = false;
    updateNotification();
    running = true;
    BeepMuter.unmuteNow();
    if (Settings.canDrawOverlays(this) && chip == null) {
      try {
        windows = getSystemService(WindowManager.class);
        chip = buildOverlayChip();
        WindowManager.LayoutParams layout = new WindowManager.LayoutParams(
          WindowManager.LayoutParams.WRAP_CONTENT,
          WindowManager.LayoutParams.WRAP_CONTENT,
          WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
          WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
          PixelFormat.TRANSLUCENT
        );
        layout.gravity = Gravity.TOP | Gravity.END;
        layout.x = dp(12);
        layout.y = dp(48);
        windows.addView(chip, layout);
        overlayVisible = true;
      } catch (RuntimeException ignored) {
        chip = null;
        overlayVisible = false;
      }
    } else if (chip != null) {
      refreshChipUi();
    }
    return START_NOT_STICKY;
  }

  private void updateNotification() {
    NotificationManager manager = getSystemService(NotificationManager.class);
    manager.createNotificationChannel(new NotificationChannel("live_voice", "Vishal Jarvis Live voice", NotificationManager.IMPORTANCE_LOW));
    PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    PendingIntent pauseIntent = PendingIntent.getService(this, 2, new Intent(this, LiveVoiceService.class).setAction(PAUSE), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, LiveVoiceService.class).setAction(STOP), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    Notification notification = new Notification.Builder(this, "live_voice")
      .setSmallIcon(android.R.drawable.ic_btn_speak_now)
      .setContentTitle(paused ? "Vishal Jarvis · Paused" : "Vishal Jarvis · Active")
      .setContentText(paused ? "Tap Resume to continue talking." : "Speak while using other apps.")
      .setContentIntent(open)
      .setOngoing(true)
      .setCategory(Notification.CATEGORY_CALL)
      .addAction(new Notification.Action.Builder(null, paused ? "Resume" : "Pause", pauseIntent).build())
      .addAction(new Notification.Action.Builder(null, "Stop", stop).build())
      .build();
    if (Build.VERSION.SDK_INT >= 30) {
      startForeground(42, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE | ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
    } else {
      startForeground(42, notification);
    }
  }

  private LinearLayout buildOverlayChip() {
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.HORIZONTAL);
    root.setGravity(Gravity.CENTER_VERTICAL);
    root.setPadding(dp(8), dp(6), dp(8), dp(6));
    GradientDrawable bg = new GradientDrawable();
    bg.setColor(Color.argb(238, 7, 13, 25));
    bg.setCornerRadius(dp(999));
    bg.setStroke(dp(1), Color.argb(110, 0, 240, 255));
    root.setBackground(bg);
    root.setElevation(dp(8));

    // Arc Reactor custom logo (tapping opens Vishal Jarvis main UI)
    logoView = new View(this) {
      private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
      @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float r = Math.min(cx, cy) - dp(1);
        int accent = paused ? Color.rgb(245, 158, 11) : Color.rgb(0, 240, 255);
        int glow = paused ? Color.argb(55, 245, 158, 11) : Color.argb(65, 0, 240, 255);

        // Outer soft halo
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(glow);
        canvas.drawCircle(cx, cy, r, paint);

        // Outer reactor ring
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(2));
        paint.setColor(accent);
        canvas.drawCircle(cx, cy, r * 0.82f, paint);

        // Inner reactor ring
        paint.setStrokeWidth(dp(1));
        paint.setColor(Color.argb(190, 224, 242, 254));
        canvas.drawCircle(cx, cy, r * 0.50f, paint);

        // Glowing core
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(accent);
        canvas.drawCircle(cx, cy, r * 0.28f, paint);
      }
    };
    LinearLayout.LayoutParams logoParams = new LinearLayout.LayoutParams(dp(28), dp(28));
    logoParams.setMargins(dp(2), 0, dp(8), 0);
    logoView.setLayoutParams(logoParams);
    logoView.setContentDescription("Vishal Jarvis");
    logoView.setOnClickListener(v -> startActivity(
      new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP)
    ));

    // Pause / Resume button
    pauseBtn = new TextView(this);
    pauseBtn.setTextSize(12);
    pauseBtn.setTypeface(Typeface.DEFAULT_BOLD);
    pauseBtn.setGravity(Gravity.CENTER);
    pauseBtn.setPadding(dp(12), dp(6), dp(12), dp(6));
    LinearLayout.LayoutParams pauseParams = new LinearLayout.LayoutParams(
      ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    pauseParams.setMargins(0, 0, dp(6), 0);
    pauseBtn.setLayoutParams(pauseParams);
    pauseBtn.setOnClickListener(v -> togglePause());

    // Stop button
    TextView stopBtn = new TextView(this);
    stopBtn.setText("Stop");
    stopBtn.setTextSize(12);
    stopBtn.setTypeface(Typeface.DEFAULT_BOLD);
    stopBtn.setTextColor(Color.rgb(255, 228, 232));
    stopBtn.setGravity(Gravity.CENTER);
    stopBtn.setPadding(dp(12), dp(6), dp(12), dp(6));
    GradientDrawable stopBg = new GradientDrawable();
    stopBg.setColor(Color.argb(55, 255, 59, 92));
    stopBg.setCornerRadius(dp(999));
    stopBg.setStroke(dp(1), Color.argb(140, 255, 77, 106));
    stopBtn.setBackground(stopBg);
    stopBtn.setOnClickListener(v -> end());

    root.addView(logoView);
    root.addView(pauseBtn);
    root.addView(stopBtn);
    refreshChipUi();
    return root;
  }

  private void refreshChipUi() {
    if (pauseBtn != null) {
      pauseBtn.setText(paused ? "Resume" : "Pause");
      pauseBtn.setTextColor(paused ? Color.rgb(254, 243, 199) : Color.rgb(224, 248, 255));
      GradientDrawable pauseBg = new GradientDrawable();
      pauseBg.setCornerRadius(dp(999));
      if (paused) {
        pauseBg.setColor(Color.argb(60, 245, 158, 11));
        pauseBg.setStroke(dp(1), Color.argb(150, 245, 158, 11));
      } else {
        pauseBg.setColor(Color.argb(45, 0, 240, 255));
        pauseBg.setStroke(dp(1), Color.argb(120, 0, 240, 255));
      }
      pauseBtn.setBackground(pauseBg);
    }
    if (logoView != null) logoView.invalidate();
  }

  private void togglePause() {
    paused = !paused;
    refreshChipUi();
    updateNotification();
    sendBroadcast(new Intent(PAUSE).setPackage(getPackageName()).putExtra("paused", paused));
  }

  private int dp(int v) {
    return Math.round(v * getResources().getDisplayMetrics().density);
  }

  private void end() {
    running = false;
    paused = false;
    sendBroadcast(new Intent(STOP).setPackage(getPackageName()));
    stopForeground(true);
    stopSelf();
  }

  @Override public void onTaskRemoved(Intent root) { end(); }

  @Override public void onDestroy() {
    if (chip != null && windows != null) {
      try { windows.removeView(chip); } catch (RuntimeException ignored) { }
    }
    chip = null;
    pauseBtn = null;
    logoView = null;
    overlayVisible = false;
    running = false;
    paused = false;
    super.onDestroy();
  }
}
