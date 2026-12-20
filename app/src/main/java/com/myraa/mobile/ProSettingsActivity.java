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
 * Jarvis Pro: Mission Control, Autopilot Vision, Macro learning,
 * Multi-Agent. Orange-black premium UI.
 * matching the VJ orb. Old Pro contents were removed by user request;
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
    root.addView(text("Version " + BuildInfo.VERSION + "  •  Mission Control live", 13, ACCENT2));

    // 1. Mission Control
    LinearLayout mission = card("🛰 Mission Control", "Everything VJ is doing, live — tools, agents and macros.");
    missionList = new LinearLayout(this); missionList.setOrientation(LinearLayout.VERTICAL);
    mission.addView(missionList);
    mission.addView(button("Clear missions", () -> { MissionControl.clear(this); renderMissions(); }));
    renderMissions();

    // 2. Autopilot Vision
    LinearLayout vision = card("👁 Autopilot Vision", "When VJ controls your phone, see where it taps and what it types — live, with an orange ring.");
    vision.addView(toggle("Show tap ring + caption", AutopilotVision.enabled(this),
      on -> JarvisPrefs.get(this).edit().putBoolean(AutopilotVision.PREF, on).apply()));
    vision.addView(button("Test ring (shows for 2 seconds)", () -> {
      android.graphics.Rect r = new android.graphics.Rect(dp(60), dp(300),
        getResources().getDisplayMetrics().widthPixels - dp(60), dp(380));
      AutopilotVision.show(this, r, "Tap: Test button");
    }));

    // 3. Macro learning
    LinearLayout macro = card("🎬 Macro Learning", "Show it once and VJ learns it. Tap Record, do the task in another app, come back, stop and name it. Then replay it anytime.");
    if (MacroStore.recording) {
      macro.addView(button("⏹ Stop recording + save", () -> {
        EditText name = new EditText(this); name.setHint("Macro name (e.g. YouTube music)");
        new AlertDialog.Builder(this).setTitle("Save macro").setView(name)
          .setPositiveButton("Save", (d, w) -> {
            String n = name.getText().toString().trim();
            int steps = MacroStore.stopRecording(this, n.isEmpty() ? "My macro" : n);
            toast(steps > 0 ? steps + " steps learned!" : "Nothing recorded — is Accessibility on?");
            render();
          })
          .setNegativeButton("Cancel", (d, w) -> { MacroStore.stopRecording(this, ""); render(); })
          .show();
      }));
    } else {
      macro.addView(button("⏺ Record macro", () -> {
        if (!MessageAutomationService.available()) {
          toast("Turn on VJ in Accessibility first, or it cannot learn.");
          try { startActivity(new Intent("android.settings.ACTION_ACCESSIBILITY_SETTINGS")); } catch (RuntimeException ignored) {}
          return;
        }
        MacroStore.startRecording();
        toast("Recording… do the task in another app, then come back and tap Stop.");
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
        toast("Macro running — watch Mission Control.");
      }));
      macro.addView(button("🗑 Delete: " + m.optString("name"), () -> { MacroStore.delete(this, index); render(); }));
    }

    // 4. Multi-Agent
    LinearLayout agents = card("🤖 Multi-Agent", "Several small agents work together — news, study, messages. Results appear in Mission Control.");
    agents.addView(agentRow("📰 News agent", "Tell me today's important news briefly", "news"));
    agents.addView(agentRow("📖 Study agent", "Make a short study plan for today", "study"));
    agents.addView(agentRow("✉ Message agent", "Write a nice message I can send to a friend", "message"));
    EditText custom = new EditText(this);
    custom.setHint("Write your own task for an agent…"); custom.setTextColor(TEXT); custom.setHintTextColor(MUTED);
    agents.addView(custom);
    agents.addView(button("▶ Run custom agent", () -> {
      String task = custom.getText().toString().trim();
      if (task.isEmpty()) { toast("Write a task first."); return; }
      MultiAgent.run(this, "custom", task);
      toast("Agent started — watch Mission Control.");
      custom.setText("");
    }));
    agents.addView(button("▶▶ Run all 3 agents together", () -> {
      MultiAgent.run(this, "news", "Tell me today's important news briefly");
      MultiAgent.run(this, "study", "Make a short study plan for today");
      MultiAgent.run(this, "message", "Write a nice message I can send to a friend");
      toast("All 3 agents are running together!");
    }));

    root.addView(button("← Back to VJ", this::finish));
  }

  private void renderMissions() {
    if (missionList == null) return;
    missionList.removeAllViews();
    JSONArray missions = MissionControl.all(this);
    if (missions.length() == 0) {
      missionList.addView(text("No missions yet. Ask VJ to do something and it will appear here live.", 13, MUTED));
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
      toast(label + " running — watch Mission Control.");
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
