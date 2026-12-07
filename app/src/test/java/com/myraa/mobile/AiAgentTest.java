package com.myraa.mobile;

import org.junit.Test;
import java.io.IOException;
import static org.junit.Assert.*;

public class AiAgentTest {
  @Test public void detectsResearchInEnglishBengaliAndHindi() {
    assertTrue(AiAgent.needsResearch("Research the latest train news today"));
    assertTrue(AiAgent.needsResearch("আজকের আবহাওয়া কেমন?"));
    assertTrue(AiAgent.needsResearch("आज का मौसम बताओ"));
    assertFalse(AiAgent.needsResearch("Explain the Pythagorean theorem"));
    assertFalse(AiAgent.needsResearch(null));
  }
  @Test public void retriesOnlyTransientNetworkAndProviderFailures() {
    assertTrue(AiAgent.retryable(new IOException("offline")));
    assertTrue(AiAgent.retryable(new GeminiAccess.Failure("QUOTA", 429, "quota")));
    assertTrue(AiAgent.retryable(new GeminiAccess.Failure("UNAVAILABLE", 503, "unavailable")));
    assertFalse(AiAgent.retryable(new GeminiAccess.Failure("KEY", 403, "invalid key")));
    assertFalse(AiAgent.retryable(new IllegalArgumentException("bad configuration")));
  }
  @Test public void safeErrorsDoNotExposeProviderPayloadOrCredentials() {
    assertFalse(AiAgent.safeMessage(new IOException("secret key in URL")).contains("secret"));
    assertFalse(AiAgent.safeMessage(new IllegalArgumentException("password")).contains("password"));
  }
  @Test public void autoDetectsProviderAndModelFromGrokGroqAndGeminiKeys() {
    assertEquals(GeminiAccess.PROVIDER_GROK, GeminiAccess.detectProvider("xai-test1234567890", "gemini-3.5-flash"));
    assertEquals(GeminiAccess.PROVIDER_GROQ, GeminiAccess.detectProvider("gsk_test1234567890", "gemini-3.5-flash"));
    assertEquals(GeminiAccess.PROVIDER_GEMINI, GeminiAccess.detectProvider("AIzaSyTest1234567890", "grok-3-mini"));

    assertFalse(GeminiAccess.isProviderModelMatch(GeminiAccess.PROVIDER_GROK, "gemini-3.5-flash"));
    assertTrue(GeminiAccess.isProviderModelMatch(GeminiAccess.PROVIDER_GROK, "grok-3-mini"));
    assertFalse(GeminiAccess.isProviderModelMatch(GeminiAccess.PROVIDER_GROQ, "gemini-3.5-flash"));
    assertTrue(GeminiAccess.isProviderModelMatch(GeminiAccess.PROVIDER_GROQ, "llama-3.3-70b-versatile"));

    java.util.List<String> grokModels = java.util.Arrays.asList("grok-2-1212", "grok-3-mini", "grok-3");
    assertEquals("grok-3-mini", GeminiAccess.pickBestOpenAiModel(GeminiAccess.PROVIDER_GROK, "gemini-3.5-flash", grokModels));

    java.util.List<String> groqModels = java.util.Arrays.asList("llama-3.1-8b-instant", "llama-3.3-70b-versatile");
    assertEquals("llama-3.3-70b-versatile", GeminiAccess.pickBestOpenAiModel(GeminiAccess.PROVIDER_GROQ, "gemini-3.5-flash", groqModels));
  }
  @Test public void convertsMobileToolsToOpenAiFunctionSchemaWithLowercaseTypes() throws Exception {
    org.json.JSONArray tools = MobileTools.openAiTools();
    assertEquals(2, tools.length());
    org.json.JSONObject first = tools.getJSONObject(0);
    assertEquals("function", first.getString("type"));
    org.json.JSONObject fn = first.getJSONObject("function");
    assertEquals(MobileTools.ACTION, fn.getString("name"));
    org.json.JSONObject params = fn.getJSONObject("parameters");
    assertEquals("object", params.getString("type"));
    org.json.JSONObject actionProp = params.getJSONObject("properties").getJSONObject("action");
    assertEquals("string", actionProp.getString("type"));
    assertEquals(38, actionProp.getJSONArray("enum").length());
  }
}
