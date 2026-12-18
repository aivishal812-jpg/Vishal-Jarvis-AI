package com.myraa.mobile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class HyperIslandTest {
  @Test public void focusParamHasPillTimerAndActions() throws Exception {
    String json = HyperIsland.buildFocusParam(false, 1_700_000_000_000L);
    assertNotNull(json);
    JSONObject root = new JSONObject(json);
    JSONObject paramV2 = root.getJSONObject("param_v2");
    assertEquals("jarvis_voice_call", paramV2.getString("business"));
    assertTrue(paramV2.getBoolean("updatable"));
    assertEquals("Jarvis Voice", paramV2.getJSONObject("baseInfo").getString("title"));

    JSONObject island = paramV2.getJSONObject("param_island");
    assertEquals("miui.focus.pic_orb",
      island.getJSONObject("smallIslandArea").getJSONObject("picInfo").getString("pic"));
    JSONObject timer = island.getJSONObject("bigIslandArea")
      .getJSONObject("sameWidthDigitInfo").getJSONObject("timerInfo");
    assertEquals(1, timer.getInt("timerType")); // count up
    assertEquals(1_700_000_000_000L, timer.getLong("timerWhen"));

    JSONArray actions = paramV2.getJSONArray("actions");
    assertEquals(2, actions.length());
    assertEquals("Hang up", actions.getJSONObject(0).getString("actionTitle"));
    assertEquals("Mute", actions.getJSONObject(1).getString("actionTitle"));
  }

  @Test public void mutedStateReflected() throws Exception {
    JSONObject paramV2 = new JSONObject(HyperIsland.buildFocusParam(true, 1L))
      .getJSONObject("param_v2");
    assertEquals("Unmute", paramV2.getJSONArray("actions").getJSONObject(1).getString("actionTitle"));
    assertTrue(paramV2.getJSONObject("baseInfo").getString("content").contains("Muted"));
  }
}
