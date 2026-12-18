package com.myraa.mobile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class HyperIslandTest {
  @Test public void focusParamMatchesChatGptLayout() throws Exception {
    String json = HyperIsland.buildFocusParam(false, 1_700_000_000_000L);
    assertNotNull(json);
    JSONObject paramV2 = new JSONObject(json).getJSONObject("param_v2");
    assertEquals("jarvis_voice_call", paramV2.getString("business"));
    assertTrue(paramV2.getBoolean("updatable"));

    // Header: chatInfo with ring avatar + title + count-up timer.
    JSONObject chatInfo = paramV2.getJSONObject("chatInfo");
    assertEquals("Jarvis Voice • Jarvis", chatInfo.getString("title"));
    assertEquals("miui.focus.pic_orb", chatInfo.getString("picProfile"));
    assertEquals(1, chatInfo.getJSONObject("timerInfo").getInt("timerType"));
    assertEquals(1_700_000_000_000L,
      chatInfo.getJSONObject("timerInfo").getLong("timerWhen"));

    // No baseInfo / template actions: those render as right-side icon chips.
    assertFalse(paramV2.has("baseInfo"));
    assertFalse(paramV2.has("actions"));
    assertFalse(chatInfo.has("actions"));

    // Below header: param_v2.textButton pill row, Hang up + Mute labeled.
    JSONArray buttons = paramV2.getJSONArray("textButton");
    assertEquals(2, buttons.length());
    JSONObject hangUp = buttons.getJSONObject(0);
    assertEquals(1, hangUp.getInt("type"));
    assertEquals("Hang up", hangUp.getString("actionTitle"));
    assertEquals("#F26D6D", hangUp.getString("actionBgColor"));
    assertEquals("#F26D6D", hangUp.getString("actionBgColorDark"));
    assertEquals("miui.focus.pic_hangup", hangUp.getString("actionIcon"));
    assertEquals("miui.focus.action_hangup", hangUp.getString("actionIntent"));
    assertEquals(3, hangUp.getInt("actionIntentType"));
    JSONObject mute = buttons.getJSONObject(1);
    assertEquals("Mute", mute.getString("actionTitle"));
    assertEquals("#F3E9E4", mute.getString("actionBgColor"));
    assertEquals("miui.focus.pic_mute", mute.getString("actionIcon"));
    assertEquals("miui.focus.action_mute", mute.getString("actionIntent"));

    // Pill: ring + timer.
    JSONObject island = paramV2.getJSONObject("param_island");
    assertEquals("miui.focus.pic_orb",
      island.getJSONObject("smallIslandArea").getJSONObject("picInfo").getString("pic"));
    JSONObject timer = island.getJSONObject("bigIslandArea")
      .getJSONObject("sameWidthDigitInfo").getJSONObject("timerInfo");
    assertEquals(1, timer.getInt("timerType"));
    assertEquals(1_700_000_000_000L, timer.getLong("timerWhen"));
  }

  @Test public void mutedStateReflected() throws Exception {
    JSONObject paramV2 = new JSONObject(HyperIsland.buildFocusParam(true, 1L))
      .getJSONObject("param_v2");
    assertEquals("Unmute",
      paramV2.getJSONArray("textButton").getJSONObject(1).getString("actionTitle"));
  }
}
