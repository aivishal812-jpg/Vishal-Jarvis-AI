package com.myraa.mobile;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Jarvis Pro v3: Mission Control, Autopilot Vision, Voice Guardian,
 * Macro learning, Multi-Agent, Offline Mode. Orange-black premium UI,
 * matching the VJ orb. Old Pro contents were removed by user request;
 * Wake Test stays accessible from here.
 */
public final class ProSettingsActivity extends Activity {
  private static final int BG = Color.rgb(12, 9, 7), CARD = Color.rgb(26, 19, 14),
    ACCENT = Color.rgb(255, 140, 0), ACCENT2 = Color.rgb(255, 180, 84),
    TEXT = Color.rgb(250, 240, 230), MUTED = Color.rgb(190, 165, 145);
  private LinearLayout root;
  private LinearLayout missionList;
  private final Runnable missionRefresh = () -> runOnUiThread(this::renderMissions);

  @Override protected void onCreate(Bundle state) {
    super.onCreate(state);
    getWindow().setStatusBarColor(BG);
    getWindow().setNavigationBarColor(BG);
  }
  @Override protected void onResume() { super.onResume(); render(); MissionControl.listen(missionRefresh); }
  @Override protected void onPause() { super.onPause(); MissionControl.unlisten(missionRefresh); }

  private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

  private void render() {
    ScrollView scroll = new ScrollView(this);
    scroll.setBackgroundColor(BG);
    root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setPadding(dp(18), dp(26), dp(18), dp(40));
    scroll.addView(root);
    setContentView(scroll);

    TextView title = text("◉ Jarvis Pro", 26, ACCENT2); title.setTypeface(Typeface.DEFAULT_BOLD); root.addView(title);
    boolean online = OfflineMode.online(this);
    root.addView(text("Version " + BuildInfo.VERSION + "  •  " + (online ? "● Online" : "○ Offline mode ready")
      + "  •  Mission Control live", 13, online ? ACCENT2 : MUTED));

    // 1. Mission Control
    LinearLayout mission = card("🛰 Mission Control", "VJ যা যা করছে, live এখানে দেখা যাবে — tool, agent, macro সব।");
    missionList = new LinearLayout(this); missionList.setOrientation(LinearLayout.VERTICAL);
    mission.addView(missionList);
    mission.addView(button("Clear missions", () -> { MissionControl.clear(this); renderMissions(); }));
    renderMissions();

    // 2. Autopilot Vision
    LinearLayout vision = card("👁 Autopilot Vision", "VJ যখন নিজে phone চালাবে, কোথায় tap করছে আর কী type করছে — orange ring দিয়ে live দেখা যাবে।");
    vision.addView(toggle("Show tap ring + caption", AutopilotVision.enabled(this),
      on -> JarvisPrefs.get(this).edit().putBoolean(AutopilotVision.PREF, on).apply()));
    vision.addView(button("Test ring (shows for 2 seconds)", () -> {
      android.graphics.Rect r = new android.graphics.Rect(dp(60), dp(300),
        getResources().getDisplayMetrics().widthPixels - dp(60), dp(380));
      AutopilotVision.show(this, r, "Tap: Test button");
    }));

    // 3. Voice Guardian
    LinearLayout guardian = card("🛡 Voice Guardian",
      VoiceGuardian.enrolled(this)
        ? "তোমার গলা enrolled। On থাকলে শুধু তোমার গলাতেই \"Hey Jarvis\" সাড়া দেবে, অন্য কেউ ডাকলে চুপ।"
        : "শুধু তোমার গলা চিনে সাড়া দেবে। প্রথমে ৩ সেকেন্ড কথা বলে enroll করো (\"Hey Jarvis, আমি Vishal\" বললেই হবে)।");
    guardian.addView(button(VoiceGuardian.enrolled(this) ? "Re-enroll my voice (3 sec)" : "🎙 Enroll my voice (3 sec)", () -> {
      if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 301); return;
      }
      toast("এখন ৩ সেকেন্ড কথা বলো…");
      new Thread(() -> {
        String result = VoiceGuardian.enroll(this);
        runOnUiThread(() -> { toast(result); render(); });
      }).start();
    }));
    guardian.addView(toggle("Only my voice wakes VJ", VoiceGuardian.enabled(this), on -> {
      if (on && !VoiceGuardian.enrolled(this)) { toast("আগে voice enroll করো।"); render(); return; }
      JarvisPrefs.get(this).edit().putBoolean(VoiceGuardian.PREF_ON, on).apply();
    }));
    if (VoiceGuardian.enrolled(this)) guardian.addView(button("Delete voiceprint", () -> { VoiceGuardian.clear(this); render(); }));

    // 4. Macro learning
    LinearLayout macro = card("🎬 Macro শেখা", "একবার দেখিয়ে দাও, VJ শিখে রাখবে। Record চাপো, অন্য app-এ গিয়ে কাজটা করো, ফিরে এসে Stop + নাম দাও। পরে ▶ চালালেই নিজে করবে।");
    if (MacroStore.recording) {
      macro.addView(button("⏹ Stop recording + save", () -> {
        EditText name = new EditText(this); name.setHint("Macro-র নাম (যেমন: YouTube গান)");
        new AlertDialog.Builder(this).setTitle("Macro save করো").setView(name)
          .setPositiveButton("Save", (d, w) -> {
            String n = name.getText().toString().trim();
            int steps = MacroStore.stopRecording(this, n.isEmpty() ? "আমার macro" : n);
            toast(steps > 0 ? steps + " steps শিখেছি!" : "কিছু record হয়নি — Accessibility on আছে তো?");
            render();
          })
          .setNegativeButton("Cancel", (d, w) -> { MacroStore.stopRecording(this, ""); render(); })
          .show();
      }));
    } else {
      macro.addView(button("⏺ Record macro", () -> {
        if (!MessageAutomationService.available()) {
          toast("আগে Accessibility-তে VJ on করো, নাহলে শিখতে পারবে না।");
          try { startActivity(new Intent("android.settings.ACTION_ACCESSIBILITY_SETTINGS")); } catch (RuntimeException ignored) {}
          return;
        }
        MacroStore.startRecording();
        toast("Recording… এখন অন্য app-এ গিয়ে কাজটা করে দেখাও, তারপর এখানে ফিরে Stop চাপো।");
        render();
      }));
    }
    JSONArray macros = MacroStore.all(this);
    for (int i = 0; i < macros.length(); i++) {
      JSONObject m = macros.optJSONObject(i); if (m == null) continue;
      final int index = i;
      int steps = m.optJSONArray("steps") == null ? 0 : m.optJSONArray("steps").length();
      macro.addView(button("▶ " + m.optString("name") + "  (" + steps + " steps)", () -> {
        MacroStore.replay(this, index);
        toast("Macro চলছে — Mission Control-এ দেখো।");
      }));
      macro.addView(button("🗑 Delete: " + m.optString("name"), () -> { MacroStore.delete(this, index); render(); }));
    }

    // 5. Multi-Agent
    LinearLayout agents = card("🤖 Multi-Agent", "একসঙ্গে কয়েকটা ছোট agent কাজ করবে — খবর, পড়া, message লেখা। ফল Mission Control-এ আসবে।");
    agents.addView(agentRow("📰 News agent", "আজকের গুরুত্বপূর্ণ খবরগুলো ছোট করে বলো", "news"));
    agents.addView(agentRow("📖 Study agent", "আজকের পড়ার একটা ছোট্ট plan বানাও", "study"));
    agents.addView(agentRow("✉ Message agent", "বন্ধুকে পাঠানোর মতো একটা সুন্দর message লিখে দাও", "message"));
    EditText custom = new EditText(this);
    custom.setHint("নিজের task লিখে agent চালাও…"); custom.setTextColor(TEXT); custom.setHintTextColor(MUTED);
    agents.addView(custom);
    agents.addView(button("▶ Run custom agent", () -> {
      String task = custom.getText().toString().trim();
      if (task.isEmpty()) { toast("আগে task লিখো।"); return; }
      MultiAgent.run(this, "custom", task);
      toast("Agent কাজ শুরু করেছে — Mission Control দেখো।");
      custom.setText("");
    }));
    agents.addView(button("▶▶ Run all 3 agents together", () -> {
      MultiAgent.run(this, "news", "আজকের গুরুত্বপূর্ণ খবরগুলো ছোট করে বলো");
      MultiAgent.run(this, "study", "আজকের পড়ার একটা ছোট্ট plan বানাও");
      MultiAgent.run(this, "message", "বন্ধুকে পাঠানোর মতো একটা সুন্দর message লিখে দাও");
      toast("৩টা agent একসঙ্গে চলছে!");
    }));

    // 6. Offline Mode
    LinearLayout offline = card("📴 Offline Mode",
      (online ? "এখন online আছো। " : "এখন offline। ")
      + "Net না থাকলেও VJ শুনবে আর বলবে — সময়, তারিখ, app খোলা এই কাজগুলো চলবে।");
    offline.addView(toggle("Offline voice fallback", OfflineMode.enabled(this),
      on -> JarvisPrefs.get(this).edit().putBoolean(OfflineMode.PREF, on).apply()));
    offline.addView(button("🎙 Offline-এ বলো (test)", () -> {
      if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 302); return;
      }
      toast("বলো: \"কটা বাজে\" বা \"YouTube খোলো\"");
      OfflineMode.listen(this, reply -> runOnUiThread(() -> toast(reply)));
    }));

    // Wake Test stays accessible
    LinearLayout wake = card("🎧 Wake word", "Status: " + WakeWordService.lastStatus
      + " | Model: " + WakeEngine.diagModel
      + " | Last score: " + (WakeEngine.diagScore < 0 ? "-" : String.format(Locale.ROOT, "%.2f", WakeEngine.diagScore)));
    wake.addView(button("▶ Wake Test - score live দেখো", () -> {
      try { startActivity(new Intent(this, WakeTestActivity.class)); } catch (RuntimeException e) { toast("Wake Test খুলল না।"); }
    }));

    root.addView(button("← Back to VJ", this::finish));
  }

  private void renderMissions() {
    if (missionList == null) return;
    missionList.removeAllViews();
    JSONArray missions = MissionControl.all(this);
    if (missions.length() == 0) {
      missionList.addView(text("এখনো কোনো mission নেই। VJ-কে কিছু করতে বললেই এখানে live দেখাবে।", 13, MUTED));
      return;
    }
    SimpleDateFormat fmt = new SimpleDateFormat("h:mm:ss a", Locale.ENGLISH);
    for (int i = missions.length() - 1; i >= 0 && i >= missions.length() - 15; i--) {
      JSONObject m = missions.optJSONObject(i); if (m == null) continue;
      String status = m.optString("status");
      String icon = "running".equals(status) ? "⏳" : "done".equals(status) ? "✅" : "⚠";
      TextView row = text(icon + " " + m.optString("title") + "  •  " + fmt.format(new Date(m.optLong("at"))), 14, TEXT);
      missionList.addView(row);
      String detail = m.optString("detail");
      if (!detail.isEmpty()) missionList.addView(text(detail, 12, MUTED));
    }
  }

  private View agentRow(String label, String task, String role) {
    return button(label + " — " + task, () -> {
      MultiAgent.run(this, role, task);
      toast(label + " চলছে — Mission Control দেখো।");
    });
  }

  private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }

  private TextView text(String value, int sp, int color) {
    TextView view = new TextView(this); view.setText(value); view.setTextSize(sp); view.setTextColor(color);
    view.setPadding(0, dp(4), 0, dp(4)); return view;
  }
  private LinearLayout card(String title, String body) {
    LinearLayout card = new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL);
    card.setPadding(dp(16), dp(14), dp(16), dp(14));
    GradientDrawable bg = new GradientDrawable(); bg.setColor(CARD); bg.setCornerRadius(dp(18));
    bg.setStroke(dp(1), Color.argb(90, 255, 140, 0));
    card.setBackground(bg);
    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    params.topMargin = dp(14); card.setLayoutParams(params);
    TextView head = text(title, 17, ACCENT2); head.setTypeface(Typeface.DEFAULT_BOLD); card.addView(head);
    card.addView(text(body, 13, MUTED));
    root.addView(card); return card;
  }
  interface Flag { void set(boolean on); }
  private View toggle(String label, boolean value, Flag flag) {
    Switch view = new Switch(this); view.setText(label); view.setTextColor(TEXT); view.setTextSize(15); view.setChecked(value);
    view.setPadding(0, dp(8), 0, dp(8)); view.setOnCheckedChangeListener((b, on) -> flag.set(on)); return view;
  }
  private View button(String label, Runnable action) {
    Button view = new Button(this); view.setText(label); view.setAllCaps(false); view.setTextColor(TEXT); view.setTextSize(14);
    view.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
    GradientDrawable bg = new GradientDrawable(); bg.setColor(Color.argb(46, 255, 140, 0)); bg.setCornerRadius(dp(12)); view.setBackground(bg);
    view.setPadding(dp(14), dp(10), dp(14), dp(10));
    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    params.topMargin = dp(8); view.setLayoutParams(params);
    view.setOnClickListener(v -> action.run()); return view;
  }
}
