package com.myraa.mobile;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.lang.reflect.Method;

/**
 * Xiaomi HyperOS HyperIsland ("focus notification") extras, hand-rolled from
 * the documented schema (param_v2 JSON in {@code miui.focus.param} plus
 * {@code miui.focus.pics} / {@code miui.focus.actions} resource bundles).
 *
 * Attached to the SAME ongoing CallStyle notification, so on HyperIsland
 * phones (e.g. POCO F6) the system renders the pill at the top and the
 * expanded card with Hang up / Mute; everywhere else the extras are ignored
 * and the standard Android call notification/dock is used. No overlay, no
 * fake floating view.
 */
final class HyperIsland {
  private HyperIsland() { }

  static boolean isSupported(Context context) {
    String manufacturer = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER;
    if (!manufacturer.equalsIgnoreCase("Xiaomi")
        && !manufacturer.equalsIgnoreCase("POCO")
        && !manufacturer.equalsIgnoreCase("Redmi")) {
      return false;
    }
    return isIslandPropertyEnabled() && canShowFocus(context);
  }

  private static boolean isIslandPropertyEnabled() {
    try {
      Method getBoolean = Class.forName("android.os.SystemProperties")
        .getDeclaredMethod("getBoolean", String.class, boolean.class);
      Object value = getBoolean.invoke(null, "persist.sys.feature.island", false);
      return Boolean.TRUE.equals(value);
    } catch (Exception ignored) {
      return false;
    }
  }

  private static boolean canShowFocus(Context context) {
    try {
      Bundle extras = new Bundle();
      extras.putString("package", context.getPackageName());
      Bundle result = context.getContentResolver().call(
        Uri.parse("content://miui.statusbar.notification.public"),
        "canShowFocus", null, extras);
      return result != null && result.getBoolean("canShowFocus", false);
    } catch (RuntimeException ignored) {
      return false;
    }
  }

  /**
   * Builds the miui.focus.param JSON matching the ChatGPT expanded-island
   * layout: chatInfo header (ring avatar left, "Jarvis Voice • Jarvis"
   * title, count-up timer) and, BELOW it, a full-width row of two equal
   * pill text buttons (param_v2.textButton, Component 18): pink/red
   * "Hang up" and pale "Mute"/"Unmute", icon + text.
   *
   * Schema verified against D4vidDf/HyperIsland-ToolKit source:
   * ParamV2.textButton: List<TextButtonInfo> (singular key), TextButtonInfo
   * fields type/actionTitle/actionIcon/actionBgColor/actionTitleColor/
   * actionIntentType/actionIntent/action; ChatInfo fields title/content/
   * picProfile/picProfileDark/timerInfo. Standard template actions
   * (baseInfo.actions) render as icon chips on the right, so they are NOT
   * used here. Pill/small island: ring + timer only.
   */
  static String buildFocusParam(boolean muted, long callStartTimeMs) {
    try {
      JSONObject timer = new JSONObject()
        .put("timerType", 1) // count up
        .put("timerWhen", callStartTimeMs)
        .put("timerTotal", callStartTimeMs)
        .put("timerSystemCurrent", System.currentTimeMillis());

      JSONObject bigIslandArea = new JSONObject()
        .put("imageTextInfoLeft", new JSONObject()
          .put("type", 1)
          .put("picInfo", new JSONObject().put("type", 1).put("pic", "miui.focus.pic_orb")))
        .put("sameWidthDigitInfo", new JSONObject()
          .put("timerInfo", timer)
          .put("showHighlightColor", true));

      JSONObject paramIsland = new JSONObject()
        .put("islandProperty", 1)
        .put("islandPriority", 2)
        .put("dismissIsland", false)
        .put("needCloseAnimation", true)
        .put("bigIslandArea", bigIslandArea)
        .put("smallIslandArea", new JSONObject()
          .put("picInfo", new JSONObject().put("type", 1).put("pic", "miui.focus.pic_orb")));

      // Component 18 text buttons: pill row below the header, equal width.
      JSONArray textButton = new JSONArray()
        .put(new JSONObject()
          .put("type", 1)
          .put("actionTitle", "Hang up")
          .put("actionIcon", "miui.focus.pic_hangup")
          .put("actionIconDark", "miui.focus.pic_hangup")
          .put("actionBgColor", "#F26D6D")
          .put("actionBgColorDark", "#F26D6D")
          .put("actionTitleColor", "#2B0A0A")
          .put("actionTitleColorDark", "#2B0A0A")
          .put("actionIntentType", 3) // service
          .put("actionIntent", "miui.focus.action_hangup")
          .put("action", "miui.focus.action_hangup"))
        .put(new JSONObject()
          .put("type", 1)
          .put("actionTitle", muted ? "Unmute" : "Mute")
          .put("actionIcon", "miui.focus.pic_mute")
          .put("actionIconDark", "miui.focus.pic_mute")
          .put("actionBgColor", "#F3E9E4")
          .put("actionBgColorDark", "#F3E9E4")
          .put("actionTitleColor", "#1C1C1E")
          .put("actionTitleColorDark", "#1C1C1E")
          .put("actionIntentType", 3)
          .put("actionIntent", "miui.focus.action_mute")
          .put("action", "miui.focus.action_mute"));

      JSONObject paramV2 = new JSONObject()
        .put("protocol", 3)
        .put("business", "jarvis_voice_call")
        .put("updatable", true)
        .put("ticker", "Jarvis Voice")
        .put("enableFloat", true)
        .put("isShowNotification", true)
        // Header: logo avatar left + title + timer (chatInfo, ideal for
        // calls per ToolKit docs). No template actions -> no icon chips.
        .put("chatInfo", new JSONObject()
          .put("type", 1)
          .put("title", "Jarvis Voice • Jarvis")
          .put("picProfile", "miui.focus.pic_logo")
          .put("picProfileDark", "miui.focus.pic_logo")
          .put("timerInfo", timer))
        .put("param_island", paramIsland)
        .put("textButton", textButton);

      return new JSONObject()
        .put("param_v2", paramV2)
        .put("title", "Jarvis Voice")
        .put("content", "Jarvis")
        .put("isShowNotification", true)
        .toString();
    } catch (JSONException e) {
      return null;
    }
  }

  /** Attaches focus extras to a built notification. No-op when unsupported. */
  static void attach(Context context, Notification notification, boolean muted, long callStartTimeMs,
                     PendingIntent hangUpIntent, PendingIntent muteIntent) {
    if (!isSupported(context)) return;
    String param = buildFocusParam(muted, callStartTimeMs);
    if (param == null) return;
    try {
      Bundle pics = new Bundle();
      pics.putParcelable("miui.focus.pic_orb",
        Icon.createWithBitmap(createRingBitmap(muted)));
      pics.putParcelable("miui.focus.pic_logo",
        Icon.createWithBitmap(createLogoBitmap(muted)));
      pics.putParcelable("miui.focus.pic_hangup",
        Icon.createWithResource(context, R.drawable.ic_call_hangup));
      pics.putParcelable("miui.focus.pic_mute",
        Icon.createWithResource(context,
          muted ? R.drawable.ic_call_mic_on : R.drawable.ic_call_mic_off));
      Bundle actions = new Bundle();
      actions.putParcelable("miui.focus.action_hangup", new Notification.Action.Builder(
        Icon.createWithResource(context, R.drawable.ic_call_hangup), "Hang up", hangUpIntent).build());
      actions.putParcelable("miui.focus.action_mute", new Notification.Action.Builder(
        Icon.createWithResource(context, muted ? R.drawable.ic_call_mic_on : R.drawable.ic_call_mic_off),
        muted ? "Unmute" : "Mute", muteIntent).build());
      notification.extras.putBundle("miui.focus.pics", pics);
      notification.extras.putBundle("miui.focus.actions", actions);
      notification.extras.putString("miui.focus.param", param);
    } catch (RuntimeException ignored) { }
  }

  /**
   * Jarvis dotted particle ring (like the in-app orb/ring UI) on transparent:
   * amber dots around a circle with a faint inner sphere of dots; grey when
   * muted. Used for the island pill/card instead of a plain black circle.
   */
  static Bitmap createRingBitmap(boolean muted) {
    int size = 192;
    Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
    Canvas canvas = new Canvas(bmp);
    Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    paint.setStyle(Paint.Style.FILL);
    float cx = size / 2f, cy = size / 2f;
    int dot = muted ? Color.rgb(150, 150, 155) : Color.rgb(240, 178, 84);
    // Outer dotted ring
    int ringDots = 44;
    float ringR = size * 0.40f;
    for (int i = 0; i < ringDots; i++) {
      double a = 2 * Math.PI * i / ringDots;
      paint.setColor(dot);
      canvas.drawCircle(cx + (float) Math.cos(a) * ringR,
        cy + (float) Math.sin(a) * ringR, size * 0.022f, paint);
    }
    // Faint inner particle sphere (fibonacci dots, limb-dense look)
    int inner = 130;
    double golden = Math.PI * (3 - Math.sqrt(5));
    for (int i = 0; i < inner; i++) {
      double y = 1 - 2.0 * i / (inner - 1);
      double r = Math.sqrt(Math.max(0, 1 - y * y));
      double theta = golden * i;
      float px = cx + (float) (Math.cos(theta) * r) * ringR * 0.92f;
      float py = cy + (float) y * ringR * 0.92f;
      int alpha = (int) (70 + 120 * r);
      paint.setColor(Color.argb(alpha, Color.red(dot), Color.green(dot), Color.blue(dot)));
      canvas.drawCircle(px, py, size * 0.013f, paint);
    }
    return bmp;
  }

  /**
   * Vishal Jarvis app logo (variant 8): dark teal rounded square, amber
   * frame, white voice-waveform bars; bars grey when muted. Used for the
   * expanded island header avatar and the CallStyle notification avatar.
   * The small island pill keeps the dotted ring (createRingBitmap).
   */
  static Bitmap createLogoBitmap(boolean muted) {
    int size = 192;
    Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
    Canvas canvas = new Canvas(bmp);
    Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    float inset = size * 0.10f;
    float radius = size * 0.20f;
    RectF square = new RectF(inset, inset, size - inset, size - inset);
    paint.setStyle(Paint.Style.FILL);
    paint.setColor(Color.rgb(16, 42, 40));
    canvas.drawRoundRect(square, radius, radius, paint);
    paint.setStyle(Paint.Style.STROKE);
    paint.setStrokeWidth(size * 0.028f);
    paint.setColor(muted ? Color.rgb(150, 150, 155) : Color.rgb(255, 190, 110));
    canvas.drawRoundRect(square, radius, radius, paint);
    paint.setStyle(Paint.Style.FILL);
    paint.setColor(muted ? Color.rgb(170, 170, 175) : Color.rgb(245, 242, 235));
    float cx = size / 2f, cy = size / 2f;
    for (int i = 0; i < 7; i++) {
      double h = (50 + 140 * Math.exp(-Math.pow(i - 3, 2) / 4.0)) / 340.0 * size * 0.56;
      float x = cx + (i - 3) * size * 0.085f;
      float w = size * 0.048f;
      canvas.drawRoundRect(new RectF(x - w / 2, cy - (float) h / 2, x + w / 2, cy + (float) h / 2),
        w / 2, w / 2, paint);
    }
    return bmp;
  }
}
