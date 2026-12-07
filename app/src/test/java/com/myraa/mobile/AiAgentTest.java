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
    assertEquals(42, actionProp.getJSONArray("enum").length());
  }
  @Test public void resolvesPlayStorePackagesAndMusicPlayersAcrossBengaliAndEnglish() {
    assertEquals("com.instagram.android", MobileActions.resolvePlayPackage("Instagram"));
    assertEquals("com.instagram.android", MobileActions.resolvePlayPackage("ইনস্টাগ্রাম"));
    assertEquals("com.spotify.music", MobileActions.resolvePlayPackage("স্পটিফাই"));
    assertEquals("com.google.android.apps.youtube.music", MobileActions.resolvePlayPackage("YouTube Music"));
    assertEquals("com.google.android.apps.youtube.music", MobileActions.resolvePlayPackage("ইউটিউব মিউজিক"));
    assertEquals("org.telegram.messenger", MobileActions.resolvePlayPackage("টেলিগ্রাম"));

    assertEquals("spotify", MobileActions.resolvePlayerKey("Spotify"));
    assertEquals("spotify", MobileActions.resolvePlayerKey("স্পটিফাই"));
    assertEquals("youtube_music", MobileActions.resolvePlayerKey("YouTube Music"));
    assertEquals("youtube_music", MobileActions.resolvePlayerKey("ইউটিউব মিউজিক"));
    assertEquals("youtube_music", MobileActions.resolvePlayerKey("yt music"));
  }
  @Test public void evaluatesBrainMathPercentagesGstAndUnitConversionsWithBengaliDigits() {
    String gst = KnowledgeClient.evaluateMathOrConversion("১৫০০ টাকার ১৮% GST কত?");
    assertTrue(gst.contains("270"));
    assertTrue(gst.contains("1770"));

    String arith = KnowledgeClient.evaluateMathOrConversion("(25 * 4) + 50");
    assertEquals("(25 * 4) + 50 = 150", arith);

    String unit = KnowledgeClient.evaluateMathOrConversion("10 km to miles");
    assertTrue(unit.contains("6.21"));

    String clean = KnowledgeClient.cleanSearchQuery("রবীন্দ্রনাথ ঠাকুরের ব্যাপারে বলো?");
    assertFalse(clean.isEmpty());
  }
  @Test public void autoExtractsDurablePersonalFactsAndRefusesQuestionsOrSecrets() {
    assertEquals("রাহুল আমার কলেজের বন্ধু", MemoryStore.extractPersonalFact("রাহুল আমার কলেজের বন্ধু"));
    assertEquals("আমার বাড়ি কলকাতায়", MemoryStore.extractPersonalFact("আমার বাড়ি কলকাতায়"));
    assertEquals("Rahul is my college friend", MemoryStore.extractPersonalFact("Rahul is my college friend"));
    assertNull(MemoryStore.extractPersonalFact("রবীন্দ্রনাথ ঠাকুর কে ছিলেন?"));
    assertNull(MemoryStore.extractPersonalFact("My API key is AIzaSy123456"));
  }
  @Test public void answersLocalTimeQueriesAccuratelyInBengaliAndEnglish() {
    java.util.TimeZone ist = java.util.TimeZone.getTimeZone("Asia/Kolkata");
    java.util.Calendar cal = java.util.Calendar.getInstance(ist);
    cal.set(2026, java.util.Calendar.DECEMBER, 6, 21, 54, 0);
    long nightMs = cal.getTimeInMillis();

    assertEquals("এখন রাত ৯টা ৫৪ মিনিট বাজে।", MobileTools.localTimeReply("এখন বাজছে কটা", "bn-IN", nightMs, ist));
    assertEquals("এখন রাত ৯টা ৫৪ মিনিট বাজে।", MobileTools.localTimeReply("টাইম কটা বাজে?", "bn-IN", nightMs, ist));
    assertEquals("এখন রাত ৯টা ৫৪ মিনিট বাজে।", MobileTools.localTimeReply("এখন কটা বাজে", "bn-IN", nightMs, ist));
    assertEquals("এখন রাত ৯টা ৫৪ মিনিট বাজে।", MobileTools.localTimeReply("ekhon kota baje", "bn-IN", nightMs, ist));
    assertEquals("It is 9:54 PM right now.", MobileTools.localTimeReply("what time is it?", "bn-IN", nightMs, ist));
    assertFalse(AiAgent.needsResearch("what is the current time"));
    assertNull(MobileTools.localTimeReply("what time is it in London?", "bn-IN", nightMs, ist));
    assertNull(MobileTools.localTimeReply("লন্ডনে এখন কটা বাজে", "bn-IN", nightMs, ist));

    cal.set(2026, java.util.Calendar.DECEMBER, 6, 12, 0, 0);
    assertEquals("দুপুর ১২টা", MobileTools.formatTimeBn(cal.getTimeInMillis(), ist));
    cal.set(2026, java.util.Calendar.DECEMBER, 6, 8, 15, 0);
    assertEquals("সকাল ৮টা ১৫ মিনিট", MobileTools.formatTimeBn(cal.getTimeInMillis(), ist));
  }
  @Test public void filtersInactiveAndNonToolGroqModelsAndBuildsCompactSchema() throws Exception {
    org.json.JSONObject payload = new org.json.JSONObject(
      "{\"data\":["
      + "{\"id\":\"whisper-large-v3\",\"active\":true},"
      + "{\"id\":\"compound-beta\",\"active\":true},"
      + "{\"id\":\"allam-2-7b\",\"active\":true},"
      + "{\"id\":\"gemma2-9b-it\",\"active\":false},"
      + "{\"id\":\"meta-llama/llama-4-scout-17b-16e-instruct\",\"active\":true},"
      + "{\"id\":\"llama-3.3-70b-versatile\",\"active\":true}"
      + "]}");
    java.util.List<String> models = GeminiAccess.parseOpenAiModels(payload);
    assertEquals(2, models.size());
    assertEquals("llama-3.3-70b-versatile", GeminiAccess.pickBestOpenAiModel(GeminiAccess.PROVIDER_GROQ, "compound-beta", models));
    assertTrue(GeminiAccess.groqFallbackCandidates("llama-3.3-70b-versatile").contains("meta-llama/llama-4-scout-17b-16e-instruct"));

    org.json.JSONArray compact = MobileTools.compactOpenAiTools();
    assertEquals(2, compact.length());
    assertTrue(compact.toString().length() < MobileTools.openAiTools().toString().length());
    String compactPrompt = MobileTools.compactSystemPrompt("Jarvis", new org.json.JSONArray());
    assertTrue(compactPrompt.length() < MobileTools.systemPrompt("Jarvis", new org.json.JSONArray()).length());
  }
  @Test public void salvagesGroqToolUseFailedAndStripsReasoningTags() throws Exception {
    String errJson = "{\"error\":{\"message\":\"Failed to call a function.\",\"code\":\"tool_use_failed\","
      + "\"failed_generation\":\"<function=mobile_action>{\\\"action\\\":\\\"send_message\\\",\\\"recipient\\\":\\\"Rahul\\\",\\\"text\\\":\\\"Hello\\\"}</function>\"}}";
    GeminiAccess.Failure failure = GeminiAccess.failure(GeminiAccess.PROVIDER_GROQ, 400, errJson);
    assertEquals("TOOL_USE_FAILED", failure.code);
    assertFalse(failure.failedGeneration.isEmpty());

    org.json.JSONArray calls = AiAgent.parseFailedGenerationToolCalls(failure.failedGeneration);
    assertEquals(1, calls.length());
    assertEquals("mobile_action", calls.getJSONObject(0).getString("name"));
    assertEquals("send_message", calls.getJSONObject(0).getJSONObject("args").getString("action"));
    assertEquals("Rahul", calls.getJSONObject(0).getJSONObject("args").getString("recipient"));

    assertEquals("হোয়াটসঅ্যাপে পাঠিয়ে দিয়েছি।", AiAgent.stripReasoningTags("<think>internal steps</think>\nহোয়াটসঅ্যাপে পাঠিয়ে দিয়েছি।"));
    assertEquals("ঠিক আছে", AiAgent.stripReasoningTags("ঠিক আছে<think>cut off"));
  }
  @Test public void detectsWritingAndCodingRequestsAndAuditsBrokenCode() {
    assertTrue(AiAgent.isWritingOrCodingRequest("ডঃ বি আর আম্বেদকর নিয়ে বিস্তারিত লিখে রাহুলকে হোয়াটসঅ্যাপে পাঠাও"));
    assertTrue(AiAgent.isWritingOrCodingRequest("একটা ফরমাল জিমেইল লিখে দাও"));
    assertTrue(AiAgent.isCodingRequest("Python-এ একটা ক্যালকুলেটর কোড লিখে দাও"));
    assertTrue(AiAgent.isWritingOrCodingRequest("Write a Java binary search program and send it on WhatsApp"));
    assertFalse(AiAgent.isWritingOrCodingRequest("টর্চ জ্বালাও"));

    assertFalse(AiAgent.hasCodeSyntaxAnomaly("```python\ndef add(a, b):\n    return a + b\n```"));
    assertFalse(AiAgent.hasCodeSyntaxAnomaly("```java\nclass A { void f() { String s = \"{\"; } }\n```"));
    assertTrue(AiAgent.hasCodeSyntaxAnomaly("```java\nclass A { void f() { System.out.println(1); }\n```"));
    assertTrue(AiAgent.hasCodeSyntaxAnomaly("```python\ndef f():\n    return 1"));
  }
  @Test public void resolvesShortLabelBengaliAcronymAndPackageApps() {
    assertEquals("physics wallah", MobileActions.appQuery("ফিজিক্সওয়ালা অ্যাপটি"));
    assertEquals("physics wallah", MobileActions.appQuery("ফিজিক্স ওয়ালা অ্যাপ"));
    assertEquals("xyz.penpencil.physicswala", MobileActions.resolvePlayPackage("ফিজিক্সওয়ালা"));
    assertEquals("xyz.penpencil.physicswala", MobileActions.resolvePlayPackage("PW"));

    assertTrue(MobileActions.scoreAppCandidate("ফিজিক্সওয়ালা অ্যাপটি", "PW", "PW", "xyz.penpencil.physicswala") >= 0.90);
    assertTrue(MobileActions.scoreAppCandidate("PW", "PW", "PW", "xyz.penpencil.physicswala") >= 0.99);
    assertTrue(MobileActions.scoreAppCandidate("Physics Wallah", "PW", "PW", "com.example.study") >= 0.90);
    assertTrue(MobileActions.scoreAppCandidate("X", "X", "X", "com.twitter.android") >= 0.99);
    assertTrue(MobileActions.scoreAppCandidate("ইনশট", "InShot", "InShot", "com.camerasideas.instashot") >= 0.85);
    assertTrue(MobileActions.scoreAppCandidate("ফোন পে অ্যাপটি", "PhonePe", "PhonePe", "com.phonepe.app") >= 0.95);
    assertTrue(MobileActions.scoreAppCandidate("ফিজিক্সওয়ালা", "WhatsApp", "WhatsApp", "com.whatsapp") < 0.50);
  }
}
