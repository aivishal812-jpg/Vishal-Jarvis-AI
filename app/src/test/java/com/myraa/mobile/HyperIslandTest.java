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
    assertEquals("Jarvis", paramV2.getJSONObject("baseInfo").getString("title"));
    // Island areas carry ring + timer only, never the "Jarvis Voice" text.
    assertTrue(!islandText(paramV2).contains("Jarvis Voice"));
    // Expanded-card buttons must be referenced from baseInfo.actions with
    // text labels and colors, or HyperOS renders icon-only chips.
    JSONArray cardActions = paramV2.getJSONObject("baseInfo").getJSONArray("actions");
    assertEquals(2, cardActions.length());
    assertEquals("Hang up", cardActions.getJSONObject(0).getString("actionTitle"));
    assertEquals("#E53935", cardActions.getJSONObject(0).getString("actionBgColor"));
    assertEquals("Mute", cardActions.getJSONObject(1).getString("actionTitle"));
    assertEquals("#3A3A3C", cardActions.getJSONObject(1).getString("actionBgColor"));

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
    assertEquals("Unmute", paramV2.getJSONObject("baseInfo").getJSONArray("actions")
      .getJSONObject(1).getString("actionTitle"));
  }
  private static String islandText(JSONObject paramV2) throws Exception {
    return paramV2.getJSONObject("param_island").toString();
  }
}
