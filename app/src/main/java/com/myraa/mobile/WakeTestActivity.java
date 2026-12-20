package com.myraa.mobile;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

/** Wake Test: see the on-device "Hey Jarvis" engine working live -
 *  score meter, mic level, model state - instead of guessing. */
public final class WakeTestActivity extends Activity {
  private static final int BG = 0xFF14100C, CARD = 0xFF221A12, TEXT = 0xFFF5EDE3,
    MUTED = 0xFFB8A88F, AMBER = 0xFFF5A623, GREEN = 0xFF3DDC84;
  private final Handler handler = new Handler(Looper.getMainLooper());
  private TextView status, scoreText, micText, result;
  private ProgressBar scoreBar, micBar;
  private long testEndsAt;
  private final Runnable tick = new Runnable() {
    @Override public void run() {
      refresh();
      handler.postDelayed(this, 120);
    }
  };

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    ScrollView scroll = new ScrollView(this);
    scroll.setBackgroundColor(BG);
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setPadding(48, 64, 48, 64);
    scroll.addView(root);

    TextView title = text("Wake Test", 26, TEXT); title.setTypeface(Typeface.DEFAULT_BOLD);
    root.addView(title);
    root.addView(text("Say \"Hey Jarvis\" and watch the score. It must cross "
      + String.format("%.2f", WakeEngine.THRESHOLD) + " to wake VJ. "
      + "The green mic dot on your phone means VJ is listening for its name only - "
      + "nothing is recorded or sent anywhere. Pause it anytime from the notification "
      + "or the Quick Settings tile.", 14, MUTED));

    status = text("", 15, TEXT); root.addView(card(status));
    root.addView(text("Wake score", 13, MUTED));
    scoreBar = bar(1000); root.addView(scoreBar);
    scoreText = text("0.00", 20, AMBER); root.addView(scoreText);
    root.addView(text("Microphone level", 13, MUTED));
    micBar = bar(1000); root.addView(micBar);
    micText = text("0", 15, TEXT); root.addView(micText);
    result = text("", 17, GREEN); root.addView(card(result));

    root.addView(button("▶  Test now - say \"Hey Jarvis\"", v -> {
      WakeEngine.resetMaxScore();
      testEndsAt = System.currentTimeMillis() + 10000;
      result.setTextColor(AMBER);
      result.setText("Listening… say \"Hey Jarvis\" now (10 seconds)");
      if (!JarvisPrefs.wakeWord(this)) {
        JarvisPrefs.get(this).edit().putBoolean(JarvisPrefs.WAKE_WORD, true).apply();
      }
      WakeWordService.manuallyPaused = false;
      WakeWordService.start(this);
    }));
    root.addView(button("Pause wake mic", v -> {
      try { startService(new Intent(this, WakeWordService.class).setAction(WakeWordService.PAUSE)); }
      catch (RuntimeException ignored) { }
      result.setTextColor(MUTED); result.setText("Paused - microphone released.");
    }));
    root.addView(button("Resume wake mic", v -> {
      WakeWordService.manuallyPaused = false;
      WakeWordService.start(this);
      result.setTextColor(MUTED); result.setText("Resumed - listening for \"Hey Jarvis\".");
    }));
    root.addView(button("Re-download wake model (repair)", v -> {
      WakeEngine.deleteModels(this);
      WakeWordService.manuallyPaused = false;
      WakeWordService.start(this);
      result.setTextColor(AMBER); result.setText("Re-downloading model (about 3.5 MB)… watch Model status above.");
    }));
    PowerManager pm = getSystemService(PowerManager.class);
    boolean unrestricted = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
    root.addView(button((unrestricted ? "On: " : "Off: ") + "Run without battery limits (important on Xiaomi/HyperOS)",
      v -> {
        try { startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
          Uri.parse("package:" + getPackageName()))); } catch (RuntimeException ignored) { }
      }));
    root.addView(button("Open Jarvis Pro settings", v ->
      startActivity(new Intent(this, ProSettingsActivity.class))));
    setContentView(scroll);
  }

  private void refresh() {
    long now = System.currentTimeMillis();
    StringBuilder sb = new StringBuilder();
    sb.append("Wake word: ").append(JarvisPrefs.wakeWord(this) ? "ON" : "OFF");
    if (WakeWordService.manuallyPaused) sb.append(" (paused by you)");
    sb.append("\nStatus: ").append(WakeWordService.lastStatus);
    sb.append("\nModel: ").append(WakeEngine.diagModel);
    if (WakeEngine.diagDownloadPct >= 0) sb.append(" ").append(WakeEngine.diagDownloadPct).append("%");
    sb.append("\nMic source: ").append(WakeEngine.diagSource);
    sb.append("\nAudio frames: ").append(WakeEngine.diagAudioAt == 0 ? "none yet"
      : ((now - WakeEngine.diagAudioAt) / 1000) + "s ago");
    if (WakeEngine.diagWakeAt > 0)
      sb.append("\nLast wake: ").append((now - WakeEngine.diagWakeAt) / 1000).append("s ago");
    status.setText(sb.toString());

    float score = Math.max(0f, WakeEngine.diagScore);
    scoreBar.setProgress((int) (score * 1000));
    scoreText.setText(String.format("Now %.2f   ·   Best %.2f   ·   Wake at %.2f",
      score, WakeEngine.diagMaxScore, WakeEngine.THRESHOLD));
    double rms = WakeEngine.diagRms;
    micBar.setProgress((int) Math.min(1000, rms / 4));
    micText.setText(rms < 1 ? "Silent (0) - if you are speaking, Android is silencing the mic"
      : "Level " + Math.round(rms) + (rms < 80 ? " (very quiet - come closer)" : ""));

    if (testEndsAt > 0) {
      if (WakeEngine.diagMaxScore > WakeEngine.THRESHOLD) {
        result.setTextColor(GREEN);
        result.setText("✓ Heard you! Score " + String.format("%.2f", WakeEngine.diagMaxScore)
          + " - wake word works. Now try with the screen off.");
        testEndsAt = 0;
      } else if (now > testEndsAt) {
        result.setTextColor(0xFFFF7A59);
        result.setText("✗ Not heard. Best score " + String.format("%.2f", WakeEngine.diagMaxScore)
          + ". Check: mic level above moves when you speak? Model says ready? "
          + "Battery limits off? Then test again, a little louder and closer.");
        testEndsAt = 0;
      }
    }
  }

  @Override protected void onResume() { super.onResume(); handler.post(tick); }
  @Override protected void onPause() { handler.removeCallbacks(tick); super.onPause(); }

  private TextView text(String s, int sp, int color) {
    TextView t = new TextView(this);
    t.setText(s); t.setTextSize(sp); t.setTextColor(color);
    t.setPadding(0, 14, 0, 14); t.setLineSpacing(4, 1.1f);
    return t;
  }
  private LinearLayout card(View child) {
    LinearLayout c = new LinearLayout(this);
    c.setOrientation(LinearLayout.VERTICAL);
    c.setBackgroundColor(CARD);
    c.setPadding(36, 20, 36, 20);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
    lp.setMargins(0, 20, 0, 20); c.setLayoutParams(lp);
    c.addView(child);
    return c;
  }
  private ProgressBar bar(int max) {
    ProgressBar p = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
    p.setMax(max); p.setProgress(0);
    p.setLayoutParams(new LinearLayout.LayoutParams(-1, 36));
    return p;
  }
  private Button button(String label, View.OnClickListener click) {
    Button b = new Button(this);
    b.setText(label); b.setAllCaps(false); b.setTextSize(16);
    b.setTextColor(Color.BLACK); b.setBackgroundColor(AMBER);
    b.setGravity(Gravity.CENTER);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
    lp.setMargins(0, 14, 0, 14); b.setLayoutParams(lp);
    b.setOnClickListener(click);
    return b;
  }
}
