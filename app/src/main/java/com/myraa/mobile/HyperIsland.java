package com.myraa.mobile;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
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
   * Builds the miui.focus.param JSON: pill = orb icon + "Jarvis Voice" +
   * count-up timer; expanded card = baseInfo title/subtitle with Hang up and
   * Mute/Unmute action buttons (same PendingIntents as the notification).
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
          .put("picInfo", new JSONObject().put("type", 1).put("pic", "miui.focus.pic_orb"))
          .put("textInfo", new JSONObject().put("title", "Jarvis Voice")))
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

      JSONArray actions = new JSONArray()
        .put(new JSONObject()
          .put("type", 0)
          .put("action", "miui.focus.action_hangup")
          .put("actionTitle", "Hang up")
          .put("actionIntentType", 3) // service
          .put("actionBgColor", "#F26464"))
        .put(new JSONObject()
          .put("type", 0)
          .put("action", "miui.focus.action_mute")
          .put("actionTitle", muted ? "Unmute" : "Mute")
          .put("actionIntentType", 3));

      JSONObject paramV2 = new JSONObject()
        .put("protocol", 3)
        .put("business", "jarvis_voice_call")
        .put("updatable", true)
        .put("ticker", "Jarvis Voice")
        .put("enableFloat", true)
        .put("isShowNotification", true)
        .put("baseInfo", new JSONObject()
          .put("type", 1)
          .put("title", "Jarvis Voice")
          .put("content", muted ? "Jarvis · Muted" : "Jarvis")
          .put("picFunction", "miui.focus.pic_orb"))
        .put("param_island", paramIsland)
        .put("actions", actions);

      return new JSONObject()
        .put("param_v2", paramV2)
        .put("title", "Jarvis Voice")
        .put("content", muted ? "Jarvis · Muted" : "Jarvis")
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
        Icon.createWithResource(context, R.drawable.ic_jarvis_call_small));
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
}
