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
    assertEquals(52, actionProp.getJSONArray("enum").length());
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
  @Test public void fullActionSchemaParityAndAuditGuards() throws Exception {
    org.json.JSONArray fullDecls = MobileTools.declarations();
    org.json.JSONArray compactTools = MobileTools.compactOpenAiTools();
    org.json.JSONArray fullEnum = fullDecls.getJSONObject(0).getJSONObject("parameters")
      .getJSONObject("properties").getJSONObject("action").getJSONArray("enum");
    org.json.JSONArray compactEnum = compactTools.getJSONObject(0).getJSONObject("function")
      .getJSONObject("parameters").getJSONObject("properties").getJSONObject("action").getJSONArray("enum");
    assertEquals(52, fullEnum.length());
    assertEquals(fullEnum.length(), compactEnum.length());
    java.util.Set<String> fullSet = new java.util.HashSet<>();
    java.util.Set<String> compactSet = new java.util.HashSet<>();
    for (int i = 0; i < fullEnum.length(); i++) {
      fullSet.add(fullEnum.getString(i));
      compactSet.add(compactEnum.getString(i));
    }
    assertEquals(fullSet, compactSet);
    assertTrue(fullSet.contains("install_app"));
    assertTrue(fullSet.contains("play_media"));
    assertTrue(fullSet.contains("read_screen"));
    assertTrue(fullSet.contains("research_knowledge"));
    assertTrue(fullSet.contains("lock_screen"));
    assertTrue(fullSet.contains("set_busy_mode"));
    assertTrue(fullSet.contains("reply_notification"));
    assertTrue(fullSet.contains("screen_action"));
    assertTrue(fullSet.contains("open_canvas"));
    assertTrue(fullSet.contains("vault_save"));
    assertTrue(fullSet.contains("vault_query"));
    assertTrue(fullSet.contains("vault_update"));
    assertTrue(fullSet.contains("proactive_control"));
    assertTrue(fullSet.contains("mute_voice"));
    assertTrue(fullSet.contains("wifi_vault"));
    assertTrue(fullSet.contains("open_map"));
    assertTrue(fullSet.contains("mcp_tool"));
    assertEquals("live_voice_call_v2", LiveVoiceService.CHANNEL_ID);
    assertEquals("V Jarvis Voice", LiveVoiceService.PILL_TITLE);
    assertEquals("Jarvis", LiveVoiceService.BRAND_SUBTITLE);
    assertEquals("xyz.penpencil.physicswala", MobileActions.resolvePlayPackage("ফিজিক্সওয়ালা অ্যাপটি"));
    assertEquals("com.spotify.music", MobileActions.resolvePlayPackage("স্পটিফাইটা"));
    assertTrue(NoteStore.MAX_CHARS >= 12000);
  }
  @Test public void autopilotBlocksPaymentsPurchasesAndDeletions() {
    assertTrue(AutopilotController.isSensitiveActionLabel("Pay ₹499"));
    assertTrue(AutopilotController.isSensitiveActionLabel("Buy Now"));
    assertTrue(AutopilotController.isSensitiveActionLabel("Place Order"));
    assertTrue(AutopilotController.isSensitiveActionLabel("Confirm UPI Transfer"));
    assertTrue(AutopilotController.isSensitiveActionLabel("পেমেন্ট করুন"));
    assertTrue(AutopilotController.isSensitiveActionLabel("Delete Account"));
    assertFalse(AutopilotController.isSensitiveActionLabel("Search"));
    assertFalse(AutopilotController.isSensitiveActionLabel("Play"));
    assertFalse(AutopilotController.isSensitiveActionLabel("Next"));
  }
  @Test public void knowledgeVaultTalliesFinancePhoneticsAndBlocksSecrets() throws Exception {
    org.json.JSONArray records = new org.json.JSONArray()
      .put(new org.json.JSONObject()
        .put("id", "v-1").put("category", "finance").put("title", "রাহুলকে ধার দেওয়া")
        .put("detail", "৫০০ টাকা ধার দিয়েছি").put("person", "রাহুল")
        .put("amount", 500).put("direction", "lent").put("status", "open").put("at", 1700000000000L))
      .put(new org.json.JSONObject()
        .put("id", "v-2").put("category", "finance").put("title", "Rahul bus fare")
        .put("detail", "Lent 200 rupees").put("person", "Rahul")
        .put("amount", 200).put("direction", "lent").put("status", "open").put("at", 1700000005000L))
      .put(new org.json.JSONObject()
        .put("id", "v-3").put("category", "study").put("title", "Physics Electrochemistry")
        .put("detail", "Revision pending").put("status", "open").put("at", 1700000010000L));

    org.json.JSONObject rahulQuery = KnowledgeVaultStore.queryList(records, "", "finance", "Rahul", "open");
    assertEquals(2, rahulQuery.getInt("count"));
    assertEquals(700.0, rahulQuery.getDouble("totalAmount"), 0.01);
    assertEquals(700.0, rahulQuery.getDouble("lentTotal"), 0.01);

    org.json.JSONObject studyQuery = KnowledgeVaultStore.queryList(records, "Electrochemistry", "study", "", "");
    assertEquals(1, studyQuery.getInt("count"));

    assertTrue(KnowledgeVaultStore.looksSecret("My API key is AIzaSyABCDEF1234567890XYZ"));
    assertTrue(KnowledgeVaultStore.looksSecret("Card 4532 1111 2222 3333"));
    assertTrue(KnowledgeVaultStore.looksSecret("OTP is 482910"));
    assertFalse(KnowledgeVaultStore.looksSecret("রাহুলকে ৫০০ টাকা ধার দিয়েছি"));
    assertEquals("finance", KnowledgeVaultStore.inferCategory("৫০০ টাকা খরচ হয়েছে", true));
    assertEquals("study", KnowledgeVaultStore.inferCategory("Physics chapter 4 revision", false));
  }
  @Test public void proactiveUrgentNotificationTriageFiltersPromosAndFlagsUrgent() {
    assertTrue(JarvisNotificationListener.isUrgentNotification("com.whatsapp", "Maa", "তাড়াতাড়ি কল করো", false, true));
    assertTrue(JarvisNotificationListener.isUrgentNotification("com.whatsapp", "Rahul", "Hey are you free?", false, true));
    assertTrue(JarvisNotificationListener.isUrgentNotification("com.google.android.dialer", "Incoming call", "Dad", true, false));
    assertFalse(JarvisNotificationListener.isUrgentNotification("com.flipkart.android", "Big Sale", "Flat 50% off offer today!", false, false));
    assertFalse(JarvisNotificationListener.isUrgentNotification("com.whatsapp", "College Group (5 messages)", "Someone: ok", false, true));
  }
  @Test public void canvasNormalizesAlternateLlmSchemasAndRejectsBlankPayloads() throws Exception {
    // Gemini Live / Groq alternate keys: "question", "choices", text answer "কলকাতা", fenced wrapper {"questions": [...]}
    String fencedWrapper = "```json\n{\"questions\":["
      + "{\"question\":\"পশ্চিমবঙ্গের রাজধানী কী?\",\"choices\":[\"দিল্লি\",\"কলকাতা\",\"মুম্বাই\",\"চেন্নাই\"],\"correctAnswer\":\"কলকাতা\",\"explanation\":\"কলকাতা পশ্চিমবঙ্গের রাজধানী।\"},"
      + "{\"question\":\"রবীন্দ্রনাথ নোবেল পান কোন সালে?\",\"options\":{\"A\":\"১৯১১\",\"B\":\"১৯১৩\",\"C\":\"১৯১৫\",\"D\":\"১৯২০\"},\"correct\":\"B\"}"
      + "]}\n```";
    org.json.JSONObject quizRes = ProActions.normalizeCanvasPayload(new org.json.JSONObject()
      .put("kind", "quiz").put("title", "বাংলা কুইজ").put("items", fencedWrapper));
    assertTrue(quizRes.getBoolean("ok"));
    org.json.JSONArray qItems = quizRes.getJSONObject("payload").getJSONArray("items");
    assertEquals(2, qItems.length());
    assertEquals("পশ্চিমবঙ্গের রাজধানী কী?", qItems.getJSONObject(0).getString("q"));
    assertEquals(1, qItems.getJSONObject(0).getInt("answer"));
    assertEquals(1, qItems.getJSONObject(1).getInt("answer"));

    // Plain-text quiz fallback in `text` field
    org.json.JSONObject txtQuiz = ProActions.normalizeCanvasPayload(new org.json.JSONObject()
      .put("kind", "quiz").put("text", "1. ভারতের জাতীয় ফুল কী?\nA) গোলাপ\nB) পদ্ম\nC) জবা\nউত্তর: B"));
    assertTrue(txtQuiz.getBoolean("ok"));
    assertEquals(1, txtQuiz.getJSONObject("payload").getJSONArray("items").getJSONObject(0).getInt("answer"));

    // Flashcards with term/definition aliases
    org.json.JSONObject cardRes = ProActions.normalizeCanvasPayload(new org.json.JSONObject()
      .put("kind", "flashcards").put("items", "[{\"term\":\"Ohm's Law\",\"definition\":\"V = IR\"}]"));
    assertTrue(cardRes.getBoolean("ok"));
    assertEquals("Ohm's Law", cardRes.getJSONObject("payload").getJSONArray("items").getJSONObject(0).getString("front"));

    // Chart with Bengali currency values
    org.json.JSONObject chartRes = ProActions.normalizeCanvasPayload(new org.json.JSONObject()
      .put("kind", "chart").put("items", "[{\"name\":\"খাবার\",\"amount\":\"₹৫০০\"}]"));
    assertTrue(chartRes.getBoolean("ok"));
    assertEquals(500.0, chartRes.getJSONObject("payload").getJSONArray("items").getJSONObject(0).getDouble("value"), 0.01);

    // HTML code fence stripping
    org.json.JSONObject htmlRes = ProActions.normalizeCanvasPayload(new org.json.JSONObject()
      .put("kind", "html").put("text", "```html\n<h1>Hello</h1>\n```"));
    assertTrue(htmlRes.getBoolean("ok"));
    assertEquals("<h1>Hello</h1>", htmlRes.getJSONObject("payload").getString("content"));

    // Genuinely empty quiz must be rejected BEFORE opening a blank HUD
    org.json.JSONObject emptyQuiz = ProActions.normalizeCanvasPayload(new org.json.JSONObject()
      .put("kind", "quiz").put("title", "বাংলা কুইজ").put("items", "[{\"bad\":1}]"));
    assertFalse(emptyQuiz.getBoolean("ok"));

    // Sandboxed HTML preview document wraps fragments and injects localStorage safety shim
    String wrapped = MainActivity.buildSandboxedPreviewDoc("<canvas id=\"c\"></canvas><script>localStorage.getItem('hi')</script>");
    assertTrue(wrapped.startsWith("<!doctype html>"));
    assertTrue(wrapped.contains("localStorage"));
    assertTrue(wrapped.contains("touch-action:manipulation"));
    String fullDoc = MainActivity.buildSandboxedPreviewDoc("<!DOCTYPE html><html><head><title>Snake</title></head><body><canvas></canvas></body></html>");
    assertTrue(fullDoc.contains("<title>Snake</title>"));
    assertTrue(fullDoc.contains("sessionStorage"));
    assertTrue(fullDoc.contains("jarvis-canvas-error"));

    // 3D Three.js CDN rewrite & auto-injection
    String cdnThree = MainActivity.buildSandboxedPreviewDoc("<html><head><script src=\"https://cdn.jsdelivr.net/npm/three@0.160.0/build/three.min.js\"></script></head><body><script>new THREE.Scene()</script></body></html>");
    assertTrue(cdnThree.contains("https://appassets.androidplatform.net/assets/canvas-three.js"));
    assertFalse(cdnThree.contains("cdn.jsdelivr.net"));
    String autoThree = MainActivity.buildSandboxedPreviewDoc("<html><head></head><body><script>const s = new THREE.Scene();</script></body></html>");
    assertTrue(autoThree.contains("https://appassets.androidplatform.net/assets/canvas-three.js"));
  }

  @Test public void mathEngineSolvesScientificAlgebraPrimesFinanceAndStats() {
    assertTrue(MathEngine.solve("sin(30°) + sqrt(144) + 5!").contains("132.5"));
    assertTrue(MathEngine.solve("10C3").contains("120"));
    assertTrue(MathEngine.solve("5P2").contains("20"));
    assertTrue(MathEngine.solve("x^2 - 5x + 6 = 0").contains("3"));
    assertTrue(MathEngine.solve("x^2 - 5x + 6 = 0").contains("2"));
    assertTrue(MathEngine.solve("x^2 + 4 = 0").contains("2i"));
    assertTrue(MathEngine.solve("3x + 7 = 22").contains("x = 5"));
    assertTrue(MathEngine.solve("2x + 3y = 13, x - y = -1").contains("x = 2, y = 3"));
    assertTrue(MathEngine.solve("is 997 prime").contains("PRIME"));
    assertTrue(MathEngine.solve("prime factors of 360").contains("2^3 × 3^2 × 5"));
    assertTrue(MathEngine.solve("48 এবং 180 এর গসাগু কত?").contains("12"));
    assertTrue(MathEngine.solve("lcm(12, 18, 24)").contains("72"));
    assertTrue(MathEngine.solve("loan 500000 at 9% for 5 years emi").contains("10379.18"));
    assertTrue(MathEngine.solve("mean and median of 10, 20, 30, 40, 50").contains("Mean = 30"));
    assertTrue(AiAgent.isCodingRequest("একটা সুন্দর 3D কার রেসিং গেম বানিয়ে দাও"));
    assertTrue(AiAgent.isCodingRequest("একটা ওয়েবসাইট বানিয়ে দাও"));
    assertTrue(AiAgent.isMathRequest("x^2 - 5x + 6 = 0 সমাধান করো"));
  }

  @Test public void codeValidatorCatchesTruncatedHtmlStubsAndJsErrors() {
    assertEquals("", CodeValidator.audit("html", "html",
      "<!doctype html><html><head><style>body{color:#fff}</style></head><body><canvas id='c'></canvas><script>function loop(){const t=`hi ${1+2}`;return t;}loop();</script></body></html>"));
    assertFalse(CodeValidator.audit("html", "html",
      "<html><body><script>function broken(){ if(true){ </script></body></html>").isEmpty());
    assertFalse(CodeValidator.audit("html", "html",
      "<html><body><script>const x = 1;").isEmpty());
    assertFalse(CodeValidator.audit("html", "html",
      "<html><body><script>// TODO: implement game loop\n</script></body></html>").isEmpty());
  }

  @Test public void studioUpgradesSupportCalculusMatricesGraphZipAndPhysicsTelemetry() throws Exception {
    // Calculus: numerical derivative & definite integral
    assertTrue(MathEngine.solve("derivative of x^3 + 2x at x = 4").contains("50"));
    assertTrue(MathEngine.solve("integrate x^2 from 0 to 3").contains("9"));
    assertTrue(MathEngine.solve("d/dx (sin(x)) at x = 0").contains("1"));

    // Linear algebra: 2x2 & 3x3 determinants
    assertTrue(MathEngine.solve("det([[4, 2], [3, 5]])").contains("14"));
    assertTrue(MathEngine.solve("determinant of [[1, 2, 3], [0, 4, 5], [1, 0, 6]]").contains("22"));

    // Interactive Math Grapher payload normalization
    org.json.JSONObject graphRes = ProActions.normalizeCanvasPayload(new org.json.JSONObject()
      .put("kind", "graph").put("title", "Parabola").put("items", "[\"x^2 - 4x + 3\", \"sin(x)\"]"));
    assertTrue(graphRes.getBoolean("ok"));
    assertEquals("graph", graphRes.getJSONObject("payload").getString("kind"));
    assertEquals(2, graphRes.getJSONObject("payload").getJSONArray("items").length());

    // Multi-file Project ZIP exporter splits HTML/CSS/JS and rewrites offline Three.js URL to CDN
    String sampleHtml = "<!doctype html><html><head><style>body{background:#000}</style>"
      + "<script src=\"https://appassets.androidplatform.net/assets/canvas-three.js\"></script></head>"
      + "<body><div id=\"app\"></div><script>console.log('ready');</script></body></html>";
    java.util.Map<String, String> files = ProjectZipExporter.splitProject("Neon Racer", sampleHtml);
    assertTrue(files.containsKey("index.html"));
    assertTrue(files.containsKey("style.css"));
    assertTrue(files.containsKey("script.js"));
    assertTrue(files.containsKey("README.md"));
    assertTrue(files.get("index.html").contains("href=\"./style.css\""));
    assertTrue(files.get("index.html").contains("src=\"./script.js\""));
    assertTrue(files.get("index.html").contains("cdn.jsdelivr.net/npm/three"));
    assertTrue(files.get("style.css").contains("background:#000"));
    assertTrue(files.get("script.js").contains("console.log('ready')"));
    java.io.ByteArrayOutputStream zipBytes = new java.io.ByteArrayOutputStream();
    ProjectZipExporter.writeZip(zipBytes, "Neon Racer", sampleHtml);
    assertTrue(zipBytes.size() > 100);

    // Sandboxed preview injects offline 2D physics engine + DevTools Console + FPS telemetry
    String physicsDoc = MainActivity.buildSandboxedPreviewDoc("<html><head></head><body><script>const w = new JarvisPhysics.PhysicsWorld(); console.log(w);</script></body></html>");
    assertTrue(physicsDoc.contains("https://appassets.androidplatform.net/assets/canvas-physics.js"));
    assertTrue(physicsDoc.contains("jarvis-canvas-console"));
    assertTrue(physicsDoc.contains("jarvis-canvas-fps"));
  }

  @Test public void wifiVaultValidatesCredentialsStripsSecretsAndParsesQr() throws Exception {
    WifiVaultStore.WifiEntry wpa2 = WifiVaultStore.validateAndBuild(null, "Airtel_Home_5G", "MySecret#2026", "WPA2", "Home");
    assertEquals("Airtel_Home_5G", wpa2.ssid);
    assertEquals("WPA2", wpa2.security);
    assertEquals("Home", wpa2.label);
    assertTrue(wpa2.id.startsWith("wifi-"));

    // Safe metadata MUST NEVER expose password or qrString
    org.json.JSONObject safe = wpa2.toSafeMetadata();
    assertFalse(safe.has("password"));
    assertFalse(safe.has("qrString"));
    assertTrue(safe.getBoolean("hasPassword"));
    assertEquals("Airtel_Home_5G", safe.getString("ssid"));

    // Revealed JSON includes password and valid QR string
    org.json.JSONObject revealed = wpa2.toRevealedJson();
    assertEquals("MySecret#2026", revealed.getString("password"));
    assertTrue(revealed.getString("qrString").startsWith("WIFI:T:WPA;S:Airtel_Home_5G;"));

    // Open Wi-Fi allows empty password
    WifiVaultStore.WifiEntry open = WifiVaultStore.validateAndBuild(null, "CafeGuest", "", "OPEN", "Cafe");
    assertEquals("OPEN", open.security);
    assertEquals("", open.password);

    // Rejects blank SSID and short WPA2 password
    try {
      WifiVaultStore.validateAndBuild(null, "   ", "12345678", "WPA2", "");
      fail("Expected blank SSID to throw");
    } catch (IllegalArgumentException expected) {}
    try {
      WifiVaultStore.validateAndBuild(null, "MyWifi", "1234", "WPA2", "");
      fail("Expected short WPA2 password to throw");
    } catch (IllegalArgumentException expected) {}

    // QR round-trip with escaped special characters (; and :)
    String qr = WifiVaultStore.buildWifiQrString("Home;5G:Net", "Pass;12:34", "WPA3");
    org.json.JSONObject parsed = WifiVaultStore.parseWifiQr(qr);
    assertNotNull(parsed);
    assertEquals("Home;5G:Net", parsed.getString("ssid"));
    assertEquals("Pass;12:34", parsed.getString("password"));
    assertEquals("WPA3", parsed.getString("security"));
  }

  @Test public void mcpClientSecurityGuardsMapLibreClampingAndSevenProStudioEngines() throws Exception {
    // 1. MCP Kotlin SDK URL & SSRF validation
    assertEquals("https://mcp.example.com/v1/mcp", McpClientManager.validateServerUrl("https://mcp.example.com/v1/mcp"));
    String[] blockedUrls = new String[] {
      "",
      "http://mcp.example.com/mcp",
      "https://localhost/mcp",
      "https://127.0.0.1/mcp",
      "https://10.0.0.1/mcp",
      "https://192.168.1.5/mcp",
      "https://172.16.0.9/mcp",
      "https://169.254.169.254/latest/meta-data",
      "https://[::1]/mcp",
      "https://user:pass@mcp.example.com/mcp",
      "https://internal.local/mcp"
    };
    for (String bad : blockedUrls) {
      try {
        McpClientManager.validateServerUrl(bad);
        fail("Expected blocked MCP URL to throw: " + bad);
      } catch (IllegalArgumentException expected) {}
    }

    // Safe metadata MUST strip Bearer tokens
    McpClientManager.McpServer srv = McpClientManager.validateAndBuild(null, "GitHub MCP", "https://mcp.github.com/api", "ghp_super_secret_token");
    org.json.JSONObject safeMeta = srv.toSafeMetadata();
    assertFalse(safeMeta.has("token"));
    assertTrue(safeMeta.getBoolean("hasToken"));
    assertEquals("GitHub MCP", safeMeta.getString("name"));

    // 2. MapLibre Native coordinate & camera bounds clamping
    assertEquals(85.05, MapLibreActivity.clampLat(999.0), 0.001);
    assertEquals(-85.05, MapLibreActivity.clampLat(-120.0), 0.001);
    assertEquals(MapLibreActivity.DEFAULT_LAT, MapLibreActivity.clampLat(Double.NaN), 0.001);
    assertEquals(180.0, MapLibreActivity.clampLng(400.0), 0.001);
    assertEquals(20.0, MapLibreActivity.clampZoom(99.0), 0.001);
    assertEquals(1.0, MapLibreActivity.clampZoom(-5.0), 0.001);
    assertEquals(60.0, MapLibreActivity.clampTilt(85.0), 0.001);
    assertEquals(0.0, MapLibreActivity.clampTilt(-10.0), 0.001);

    // 3. Mermaid.js, KaTeX, and Pyodide Canvas payload normalization
    org.json.JSONObject diagramRes = ProActions.normalizeCanvasPayload(new org.json.JSONObject()
      .put("kind", "diagram").put("title", "Auth Flow").put("text", "```mermaid\ngraph TD\n  A[Start] --> B[End]\n```"));
    assertTrue(diagramRes.getBoolean("ok"));
    assertEquals("diagram", diagramRes.getJSONObject("payload").getString("kind"));
    assertTrue(diagramRes.getJSONObject("payload").getString("content").startsWith("graph TD"));

    org.json.JSONObject mathRes = ProActions.normalizeCanvasPayload(new org.json.JSONObject()
      .put("kind", "math").put("title", "Quadratic Formula").put("text", "```latex\nx = \\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}\n```"));
    assertTrue(mathRes.getBoolean("ok"));
    assertEquals("math", mathRes.getJSONObject("payload").getString("kind"));
    assertTrue(mathRes.getJSONObject("payload").getString("content").contains("\\frac"));

    org.json.JSONObject pyRes = ProActions.normalizeCanvasPayload(new org.json.JSONObject()
      .put("kind", "python").put("title", "Primes").put("text", "```python\nprint([x for x in range(2, 20)])\n```"));
    assertTrue(pyRes.getBoolean("ok"));
    assertEquals("python", pyRes.getJSONObject("payload").getString("kind"));
    assertTrue(pyRes.getJSONObject("payload").getString("content").contains("print("));

    // Reject blank diagram / math / python payloads
    assertFalse(ProActions.normalizeCanvasPayload(new org.json.JSONObject().put("kind", "diagram").put("text", "   ")).getBoolean("ok"));
    assertFalse(ProActions.normalizeCanvasPayload(new org.json.JSONObject().put("kind", "math").put("text", "")).getBoolean("ok"));
    assertFalse(ProActions.normalizeCanvasPayload(new org.json.JSONObject().put("kind", "python").put("text", "")).getBoolean("ok"));

    // 4. Rapier.js & Tone.js offline asset rewriting + auto-injection in sandboxed preview
    String rapierToneDoc = MainActivity.buildSandboxedPreviewDoc(
      "<html><head></head><body><script>async function run(){ await RAPIER.init(); const s = new Tone.Synth().toDestination(); }</script></body></html>");
    assertTrue(rapierToneDoc.contains("https://appassets.androidplatform.net/assets/canvas-rapier.js"));
    assertTrue(rapierToneDoc.contains("https://appassets.androidplatform.net/assets/canvas-tone.js"));

    String cdnRewrite = MainActivity.buildSandboxedPreviewDoc(
      "<html><head><script src=\"https://cdn.jsdelivr.net/npm/tone@15.0.4/build/Tone.js\"></script>"
      + "<script src=\"https://cdn.jsdelivr.net/npm/@dimforge/rapier3d-compat/rapier.es.js\"></script></head><body></body></html>");
    assertTrue(cdnRewrite.contains("https://appassets.androidplatform.net/assets/canvas-tone.js"));
    assertTrue(cdnRewrite.contains("https://appassets.androidplatform.net/assets/canvas-rapier.js"));
    assertFalse(cdnRewrite.contains("cdn.jsdelivr.net"));

    // 5. Pyodide sandboxed runner document safely encodes user Python via Base64 (no raw script breakout)
    String pyDoc = MainActivity.buildSandboxedPythonDoc("print('</script><img src=x onerror=alert(1)>')");
    assertTrue(pyDoc.contains("https://cdn.jsdelivr.net/pyodide/v0.27.5/full/pyodide.js"));
    assertFalse(pyDoc.contains("onerror=alert(1)"));

    // 6. Pro 360° 3D Model Inspection Studio detector in AiAgent
    assertTrue(AiAgent.is3dModelStudioRequest("Build a photorealistic 3D model of a hypercar with exploded view"));
    assertTrue(AiAgent.is3dModelStudioRequest("একটা থ্রিডি মডেল বানাও স্পোর্টস কারের"));
    assertTrue(AiAgent.is3dModelStudioRequest("360° inspection studio for a 3D watch"));
    assertFalse(AiAgent.is3dModelStudioRequest("আজকের আবহাওয়া কেমন?"));

    // 7. Principal Architect 7-Branch Engineering Mind Map checks in CodeValidator & AiAgent
    assertTrue(AiAgent.isCodingRequest("Build a full-stack study dashboard following the engineering blueprint"));
    assertTrue(AiAgent.isCodingRequest("একটা প্রফেশনাল ড্যাশবোর্ড ও ট্র্যাকার বানিয়ে দাও"));
    assertFalse(CodeValidator.audit("html", "html",
      "<html><body><div id='app'></div><script>// add logic here\n</script></body></html>").isEmpty());
    assertFalse(CodeValidator.audit("html", "html",
      "<html><body><div id='app'></div><script>const k='AIzaSyABCDEFGHIJKLMNOPQRSTUVWXYZ1234567';</script></body></html>").isEmpty());
    assertFalse(CodeValidator.audit("html", "html",
      "<html><body><div id='real-btn'></div><script>document.getElementById('missing-btn').textContent='x';</script></body></html>").isEmpty());
    assertFalse(CodeValidator.audit("html", "html",
      "<html><body><div id='app'></div><script>document.write('<p>bad</p>');</script></body></html>").isEmpty());
    String productionGradeHtml = "<!doctype html><html><head><style>:root{--bg:#070b14;--fg:#fff}@media(max-width:600px){body{padding:8px}}</style></head>"
      + "<body><button id='go-btn' aria-label='Run'>Go</button><span id='out'>0</span>"
      + "<script>const CONFIG={MAX:10};const STATE={phase:'READY',n:0};"
      + "function save(){try{localStorage.setItem('k',JSON.stringify(STATE.n));}catch(e){}}"
      + "document.getElementById('go-btn').addEventListener('click',()=>{STATE.n++;save();document.getElementById('out').textContent=String(STATE.n);});"
      + "addEventListener('resize',()=>{});</script></body></html>";
    assertEquals("", CodeValidator.audit("html", "html", productionGradeHtml));
    assertEquals(100, CodeValidator.auditEngineeringScore(productionGradeHtml));
  }

  @Test public void codeArchitectEngineAndGameQualityGateRejectWheellessCarsAndWeakGames() {
    // 1. Intent router separates interactive HTML games/3D/apps from non-HTML coding & regular chat
    assertTrue(CodeArchitectEngine.isInteractiveHtmlBuildRequest("একটা 3D কার রেসিং গেম বানিয়ে দাও"));
    assertTrue(CodeArchitectEngine.isInteractiveHtmlBuildRequest("Build a realistic 3D car racing game"));
    assertTrue(CodeArchitectEngine.isInteractiveHtmlBuildRequest("Build an interactive study dashboard"));
    assertTrue(CodeArchitectEngine.isInteractiveHtmlBuildRequest("একটা ফাইটার জেট গেম বানাও"));
    assertFalse(CodeArchitectEngine.isInteractiveHtmlBuildRequest("Python-এ প্রাইম নাম্বার কোড লেখো"));
    assertFalse(CodeArchitectEngine.isInteractiveHtmlBuildRequest("Write a Java binary search and send it on WhatsApp"));
    assertFalse(CodeArchitectEngine.isInteractiveHtmlBuildRequest("আজকের আবহাওয়া কেমন?"));

    // 2. Title derivation & raw HTML extraction
    assertEquals("Turbo 3D Car Racing", CodeArchitectEngine.deriveTitle("একটা 3D কার রেসিং গেম বানিয়ে দাও", ""));
    assertEquals("Custom Racer", CodeArchitectEngine.deriveTitle("car game", "Custom Racer"));
    String extracted = CodeArchitectEngine.extractHtmlDocument(
      "Here is your game:\n```html\n<!doctype html><html><body><h1>Hi</h1></body></html>\n```\nEnjoy!");
    assertTrue(extracted.startsWith("<!doctype html>"));
    assertTrue(extracted.endsWith("</html>"));

    // 3. Car racing blueprint mandates 4-wheel multi-part builder and highway road
    String carBlueprint = CodeArchitectEngine.buildSystemBlueprint("3D car racing game");
    assertTrue(carBlueprint.contains("CylinderGeometry"));
    assertTrue(carBlueprint.contains("createCar"));
    assertTrue(carBlueprint.contains("PLAY AGAIN"));

    // 4. Semantic game & 3D car audit rejects broken/wheelless/stub games
    StringBuilder pad = new StringBuilder();
    for (int i = 0; i < 45; i++) pad.append("/* geometry detail comment block ").append(i).append(" */ ");

    String tinyStub = "<!doctype html><html><body><canvas id='c'></canvas><script>const x=1;</script></body></html>";
    assertFalse(CodeValidator.auditForRequest("Build a car racing game", tinyStub).isEmpty());

    String wheelless3dCar = "<!doctype html><html><head><style>body{margin:0}</style></head><body>"
      + "<canvas id='c'></canvas><button id='start'>PLAY</button><button id='restart'>PLAY AGAIN</button>"
      + "<script>" + pad
      + "const scene = new THREE.Scene(); const road = new THREE.PlaneGeometry(12, 200);"
      + "const chassis = new THREE.BoxGeometry(2, 0.5, 4); let score = 0; let gameover = false;"
      + "window.addEventListener('keydown', () => {}); window.addEventListener('pointerdown', () => {});"
      + "function restart() { score = 0; gameover = false; }"
      + "function loop() { requestAnimationFrame(loop); } loop();"
      + "</script></body></html>";
    String wheelAudit = CodeValidator.auditForRequest("3D car racing game", wheelless3dCar);
    assertFalse("Wheelless 3D car must be rejected", wheelAudit.isEmpty());
    assertTrue(wheelAudit.toLowerCase(java.util.Locale.ROOT).contains("wheel"));

    String roadless3dCarGame = "<!doctype html><html><head><style>body{margin:0}</style></head><body>"
      + "<canvas id='c'></canvas><button id='start'>PLAY</button><button id='restart'>PLAY AGAIN</button>"
      + "<script>" + pad
      + "const scene = new THREE.Scene(); const chassis = new THREE.BoxGeometry(2, 0.5, 4);"
      + "const wheel = new THREE.CylinderGeometry(0.36, 0.36, 0.28, 20); let score = 0; let gameover = false;"
      + "window.addEventListener('keydown', () => {}); window.addEventListener('pointerdown', () => {});"
      + "function restart() { score = 0; gameover = false; }"
      + "function loop() { requestAnimationFrame(loop); } loop();"
      + "</script></body></html>";
    String roadAudit = CodeValidator.auditForRequest("3D car racing game", roadless3dCarGame);
    assertFalse("3D car game without road must be rejected", roadAudit.isEmpty());
    assertTrue(roadAudit.toLowerCase(java.util.Locale.ROOT).contains("road"));

    String valid3dCarGame = "<!doctype html><html><head><style>body{margin:0}</style></head><body>"
      + "<canvas id='c'></canvas><button id='start'>PLAY</button><button id='restart'>PLAY AGAIN</button>"
      + "<script>" + pad
      + "const scene = new THREE.Scene(); const road = new THREE.PlaneGeometry(12, 200);"
      + "const chassis = new THREE.BoxGeometry(2, 0.5, 4);"
      + "const wheel = new THREE.CylinderGeometry(0.36, 0.36, 0.28, 20); let score = 0; let gameover = false;"
      + "window.addEventListener('keydown', () => {}); window.addEventListener('pointerdown', () => {});"
      + "function restart() { score = 0; gameover = false; }"
      + "function loop() { requestAnimationFrame(loop); } loop();"
      + "</script></body></html>";
    assertEquals("", CodeValidator.auditForRequest("3D car racing game", valid3dCarGame));
  }

  @Test public void dualBrainRouterGithubModelsSemanticMemoryCrawl4AiAndReal3DStudio() {
    // 1. GitHub Models provider auto-detection & endpoint routing
    assertEquals(GeminiAccess.PROVIDER_GITHUB, GeminiAccess.detectProvider("ghp_1234567890abcdef", "gemini-2.5-flash"));
    assertEquals(GeminiAccess.PROVIDER_GITHUB, GeminiAccess.detectProvider("github_pat_11ABCDEF12345", "grok-3"));
    assertEquals("https://models.github.ai/inference", GeminiAccess.endpointForProvider(GeminiAccess.PROVIDER_GITHUB));
    assertTrue(GeminiAccess.isProviderModelMatch(GeminiAccess.PROVIDER_GITHUB, "openai/gpt-4o"));
    assertTrue(GeminiAccess.isProviderModelMatch(GeminiAccess.PROVIDER_GITHUB, "deepseek/DeepSeek-R1"));
    assertFalse(GeminiAccess.isProviderModelMatch(GeminiAccess.PROVIDER_GITHUB, "gemini-2.5-flash"));

    // 2. Dual-Brain RouteLLM classifier & offline local intelligence fallback
    assertEquals(DualBrainRouter.Route.OFFLINE_LOCAL,
      DualBrainRouter.classifyRoute("hello", false, false, true));
    assertEquals(DualBrainRouter.Route.SECONDARY_GITHUB_ONLY,
      DualBrainRouter.classifyRoute("explain quantum", false, true, true));
    assertEquals(DualBrainRouter.Route.FAST_PRIMARY,
      DualBrainRouter.classifyRoute("hi", true, true, true));
    assertEquals(DualBrainRouter.Route.DUAL_BRAIN_MOA,
      DualBrainRouter.classifyRoute("Build a realistic 3D car racing game with physics architecture", true, true, true));
    String offlineGst = DualBrainRouter.offlineLocalFallback(null, "1500 টাকার 18% GST কত?");
    assertTrue(offlineGst.contains("270"));
    assertTrue(offlineGst.contains("1770"));

    // 3. On-Device Semantic Vector Memory (Cosine Similarity + Mem0 Auto-Evolving Profile + Secret Guard)
    float[] vCar = SemanticMemoryEngine.embed("3D sports car racing game physics engine");
    float[] vCarRelated = SemanticMemoryEngine.embed("car racing game 3D highway");
    float[] vUnrelated = SemanticMemoryEngine.embed("banana mango smoothie recipe kitchen");
    assertTrue(SemanticMemoryEngine.cosine(vCar, vCarRelated) > SemanticMemoryEngine.cosine(vCar, vUnrelated));

    java.util.List<String[]> corpus = new java.util.ArrayList<>();
    corpus.add(new String[] { "memory", "আমার প্রিয় শহর কলকাতা এবং আমি ইঞ্জিনিয়ারিং পড়ি" });
    corpus.add(new String[] { "vault", "রাহুলকে ৫০০ টাকা ধার দিয়েছি" });
    corpus.add(new String[] { "note", "3D fighter jet physics thruster controls" });
    java.util.List<SemanticMemoryEngine.MemoryHit> hits = SemanticMemoryEngine.rankDocuments("kolkata engineering", corpus, 2);
    assertFalse(hits.isEmpty());
    assertEquals("memory", hits.get(0).source);

    String[] citySlot = SemanticMemoryEngine.extractProfileSlot("আমার বাড়ি কলকাতায়");
    assertNotNull(citySlot);
    assertEquals("city", citySlot[0]);
    assertNull(SemanticMemoryEngine.extractProfileSlot("My GitHub token is ghp_ABCDEF1234567890"));
    assertNull(SemanticMemoryEngine.extractProfileSlot("My OTP is 482910"));

    // 4. Crawl4AI HTML-to-Markdown, GitHub Repo Fast-Path & strict SSRF URL blocking
    String md = KnowledgeClient.htmlToMarkdown(
      "<html><body><nav>Skip Nav</nav><script>alert(1)</script><h1>Vishal Jarvis</h1><ul><li>Dual Brain</li></ul><pre><code>const x = 1;</code></pre></body></html>");
    assertTrue(md.contains("# Vishal Jarvis"));
    assertTrue(md.contains("- Dual Brain"));
    assertTrue(md.contains("const x = 1;"));
    assertFalse(md.contains("alert(1)"));
    assertFalse(md.contains("Skip Nav"));

    assertEquals("KhronosGroup/glTF-Sample-Assets",
      KnowledgeClient.parseGitHubRepoSlug("https://github.com/KhronosGroup/glTF-Sample-Assets"));
    assertNull(KnowledgeClient.parseGitHubRepoSlug("https://example.com/blog"));

    assertEquals("https://example.com/docs", KnowledgeClient.validatePublicWebUrl("https://example.com/docs"));
    String[] ssrfUrls = new String[] {
      "http://127.0.0.1/secret",
      "https://localhost:8080/admin",
      "https://169.254.169.254/latest/meta-data",
      "https://192.168.1.1/router",
      "https://10.0.0.5/internal",
      "ftp://example.com/file"
    };
    for (String bad : ssrfUrls) {
      try {
        KnowledgeClient.validatePublicWebUrl(bad);
        fail("Expected SSRF URL to be rejected: " + bad);
      } catch (IllegalArgumentException expected) {}
    }

    // 5. GitHub Official MCP Preset URL validation
    assertEquals("https://api.githubcopilot.com/mcp/", McpClientManager.GITHUB_OFFICIAL_MCP_URL);
    assertEquals(McpClientManager.GITHUB_OFFICIAL_MCP_URL,
      McpClientManager.validateServerUrl(McpClientManager.GITHUB_OFFICIAL_MCP_URL));

    // 6. Real 3D PBR & .GLB Asset Studio catalog matcher & HTTPS SSRF guard
    Real3DGeneratorClient.PresetAsset carAsset = Real3DGeneratorClient.matchPreset("realistic sports car");
    assertEquals("toy_car", carAsset.id);
    assertTrue(carAsset.glbUrl.endsWith("ToyCar.glb"));
    Real3DGeneratorClient.PresetAsset helmetAsset = Real3DGeneratorClient.matchPreset("fighter pilot helmet");
    assertEquals("flight_helmet", helmetAsset.id);
    assertTrue(Real3DGeneratorClient.validateModelUrl(carAsset.glbUrl).startsWith("https://"));
    try {
      Real3DGeneratorClient.validateModelUrl("http://example.com/model.glb");
      fail("Expected insecure HTTP model URL to fail");
    } catch (IllegalArgumentException expected) {}
    try {
      Real3DGeneratorClient.validateModelUrl("https://192.168.0.10/model.glb");
      fail("Expected private LAN model URL to fail");
    } catch (IllegalArgumentException expected) {}
  }

  @Test public void parallelCodingLaneStreamingAndHistorySanitization() {
    // 1. History sanitizer strips giant HTML dumps while keeping short intro context
    StringBuilder giantHtml = new StringBuilder("Here is the game you requested:\n<!doctype html><html><body>");
    for (int i = 0; i < 400; i++) giantHtml.append("<div>node-").append(i).append("</div>");
    giantHtml.append("</body></html>");
    String sanitized = AiAgent.sanitizeHistoryTurn(giantHtml.toString(), 600);
    assertTrue("HTML dump must be stripped from chat history", sanitized.length() < 300);
    assertFalse("Sanitized turn must not retain raw HTML tags", sanitized.contains("<!doctype html>"));
    assertTrue("Sanitized turn should preserve brief summary marker", sanitized.contains("HTML") || sanitized.contains("game"));

    // Normal long chat turns are cleanly capped
    StringBuilder longChat = new StringBuilder();
    for (int i = 0; i < 200; i++) longChat.append("word ");
    String capped = AiAgent.sanitizeHistoryTurn(longChat.toString(), 120);
    assertTrue(capped.length() <= 125);

    // 2. Surgical Auto-Fix blueprint is ultra-compact for fast time-to-first-token
    String fixBp = CodeArchitectEngine.buildSurgicalFixBlueprint();
    assertTrue("Surgical fix blueprint must be compact (<1200 chars)", fixBp.length() < 1200);
    assertTrue(fixBp.toLowerCase(java.util.Locale.ROOT).contains("<!doctype html>"));

    // 3. CodingLauncher interface contract works non-blockingly for parallel voice/chat
    final String[] captured = new String[4];
    AiAgent.CodingLauncher prev = AiAgent.codingLauncher;
    try {
      AiAgent.codingLauncher = new AiAgent.CodingLauncher() {
        @Override public String start(String title, String spec, String draft, String mode) {
          captured[0] = title;
          captured[1] = spec;
          captured[2] = draft;
          captured[3] = mode;
          return "job-test-1";
        }
        @Override public String activeStatus() {
          return "Building Turbo Racer (42 lines)";
        }
      };
      String jobId = AiAgent.codingLauncher.start("Turbo Racer", "3D car game", "", "build");
      assertEquals("job-test-1", jobId);
      assertEquals("Turbo Racer", captured[0]);
      assertEquals("build", captured[3]);
      assertTrue(AiAgent.codingLauncher.activeStatus().contains("Turbo Racer"));
    } finally {
      AiAgent.codingLauncher = prev;
    }
  }

  @Test public void ultra3dShowroomPubChemSdfAndTrustedHostAllowlist() throws Exception {
    // 1. Procedural 3D Showcase matcher (English + Bengali prompts)
    assertEquals("urus", Real3DGeneratorClient.matchProceduralShowcase("Lamborghini Urus 4 door open"));
    assertEquals("urus", Real3DGeneratorClient.matchProceduralShowcase("একটা স্পোর্টস গাড়ির দরজা খোলার থ্রিডি মডেল"));
    assertEquals("eiffel", Real3DGeneratorClient.matchProceduralShowcase("Eiffel Tower with Paris sunset scenery"));
    assertEquals("eiffel", Real3DGeneratorClient.matchProceduralShowcase("আইফেল টাওয়ার বানাও"));
    assertEquals("taj", Real3DGeneratorClient.matchProceduralShowcase("Taj Mahal with reflection pool"));
    assertEquals("v8", Real3DGeneratorClient.matchProceduralShowcase("Animated V8 engine cutaway"));

    // 2. Pure-Java PubChem V2000 3D SDF parser (Water H2O: 3 atoms, 2 bonds)
    String waterSdf =
      "962\n"
      + "  -OEChem-01012600003D\n"
      + "\n"
      + "  3  2  0     0  0  0  0  0  0999 V2000\n"
      + "    0.0000    0.0000    0.0000 O   0  0  0  0  0  0  0  0  0  0  0  0\n"
      + "    0.7570    0.5860    0.0000 H   0  0  0  0  0  0  0  0  0  0  0  0\n"
      + "   -0.7570    0.5860    0.0000 H   0  0  0  0  0  0  0  0  0  0  0  0\n"
      + "  1  2  1  0  0  0  0\n"
      + "  1  3  1  0  0  0  0\n"
      + "M  END\n";
    org.json.JSONObject mol = Real3DGeneratorClient.parseSdf3d(waterSdf, "Water");
    assertTrue(mol.getBoolean("ok"));
    assertEquals("Water", mol.getString("name"));
    assertEquals(3, mol.getJSONArray("atoms").length());
    assertEquals(2, mol.getJSONArray("bonds").length());
    assertEquals("O", mol.getJSONArray("atoms").getJSONObject(0).getString("el"));
    assertEquals("H", mol.getJSONArray("atoms").getJSONObject(1).getString("el"));

    // 3. Trusted 3D Studio WebView host allowlist (allows PBR/Babylon/Sketchfab/PubChem/Meshy, blocks SSRF)
    assertTrue(MainActivity.isTrusted3dStudioHost("cdn.babylonjs.com"));
    assertTrue(MainActivity.isTrusted3dStudioHost("api.sketchfab.com"));
    assertTrue(MainActivity.isTrusted3dStudioHost("pubchem.ncbi.nlm.nih.gov"));
    assertTrue(MainActivity.isTrusted3dStudioHost("assets.meshy.ai"));
    assertTrue(MainActivity.isTrusted3dStudioHost("dl.polyhaven.org"));
    assertTrue(MainActivity.isTrusted3dStudioHost("raw.githubusercontent.com"));
    assertFalse(MainActivity.isTrusted3dStudioHost("localhost"));
    assertFalse(MainActivity.isTrusted3dStudioHost("127.0.0.1"));
    assertFalse(MainActivity.isTrusted3dStudioHost("192.168.1.1"));
    assertFalse(MainActivity.isTrusted3dStudioHost("evil.example.com"));
    assertFalse(MainActivity.isTrusted3dStudioHost(""));

    // 4. Upgraded 3D Studio blueprint enforces 60-120Hz articulation & scenery
    String bp3d = CodeArchitectEngine.buildSystemBlueprint("Build a 3D Lamborghini Urus model with doors opening and Eiffel Tower scenery");
    assertTrue(bp3d.toLowerCase(java.util.Locale.ROOT).contains("bonnet") || bp3d.toLowerCase(java.util.Locale.ROOT).contains("door"));
  }

  @Test public void liveCodeWriterStreamingNullGuardAndGeminiFallbackChain() throws Exception {
    // 1. Default Gemini model is live (never non-existent gemini-3.5-flash) and has full fallback chain
    assertEquals("gemini-2.5-flash", GeminiAccess.DEFAULT_GEMINI_MODEL);
    java.util.List<String> fb = GeminiAccess.geminiFallbackCandidates("gemini-3.5-flash");
    assertTrue(fb.contains("gemini-2.5-flash"));
    assertTrue(fb.contains("gemini-2.0-flash"));

    // 2. OpenAI/GitHub SSE delta with JSON null content must return "" (NEVER literal "null")
    org.json.JSONObject nullDelta = new org.json.JSONObject("{\"choices\":[{\"delta\":{\"role\":\"assistant\",\"content\":null}}]}");
    assertEquals("", CodeArchitectEngine.extractOpenAiChunkText(nullDelta));
    org.json.JSONObject realDelta = new org.json.JSONObject("{\"choices\":[{\"delta\":{\"content\":\"<!doctype html>\"}}]}");
    assertEquals("<!doctype html>", CodeArchitectEngine.extractOpenAiChunkText(realDelta));
    // Non-SSE fallback format (choices[0].message.content) also parses cleanly
    org.json.JSONObject fullMsg = new org.json.JSONObject("{\"choices\":[{\"message\":{\"content\":\"<html><body>OK</body></html>\"}}]}");
    assertEquals("<html><body>OK</body></html>", CodeArchitectEngine.extractOpenAiChunkText(fullMsg));

    // 3. Gemini chunk parser skips thought parts and extracts real code text cleanly
    org.json.JSONObject geminiChunk = new org.json.JSONObject(
      "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"thinking...\",\"thought\":true},{\"text\":\"<!doctype html>\"}]}}]}");
    assertEquals("<!doctype html>", CodeArchitectEngine.extractGeminiChunkText(geminiChunk));

    // 4. GitHub Models coding priority places non-reasoning coders ahead of DeepSeek-R1
    java.util.List<String> gh = java.util.Arrays.asList(GeminiAccess.PREFERRED_GITHUB_MODELS);
    assertTrue(gh.indexOf("openai/gpt-4o") < gh.indexOf("deepseek/DeepSeek-R1"));
    assertTrue(gh.indexOf("deepseek/DeepSeek-V3-0324") < gh.indexOf("deepseek/DeepSeek-R1"));

    // 5. Gemini dynamic model picker & GitHub free-tier prompt trimmer
    assertEquals("gemini-3-flash-preview",
      GeminiAccess.pickBestGeminiModel(java.util.Arrays.asList("gemini-1.5-pro", "gemini-3-flash-preview")));
    assertEquals("gemini-2.5-flash-preview-05-20",
      GeminiAccess.pickBestGeminiModel(java.util.Arrays.asList("gemini-2.5-pro-exp", "gemini-2.5-flash-preview-05-20")));
    String trimmed = DualBrainRouter.trimForGithubFreeTier("abcdefghij", 5);
    assertTrue(trimmed.startsWith("abcde"));
    assertTrue(trimmed.contains("trimmed"));
  }

  @Test public void githubModelsHeadersStreamingGzipAndFallbackContract() throws Exception {
    final java.util.List<java.util.Map<String, String>> capturedHeaders = new java.util.ArrayList<>();
    final java.util.List<String> capturedBodies = new java.util.ArrayList<>();
    final int[] callIndex = { 0 };

    // 1. verifyGitHubModels: first model returns 404 (unavailable), second model returns valid choices JSON -> auto-fallback succeeds!
    // (401/403/429 are token-level and now stop verification immediately; see providerFixes test.)
    GeminiAccess.VerificationResult ver = new GeminiAccess(url -> new StubHttpsConnection(url) {
      @Override public int getResponseCode() {
        capturedHeaders.add(new java.util.LinkedHashMap<>(reqHeaders));
        capturedBodies.add(writtenBody());
        return callIndex[0]++ == 0 ? 404 : 200;
      }
      @Override public java.io.InputStream getErrorStream() {
        return new java.io.ByteArrayInputStream("{\"error\":{\"message\":\"model not found\"}}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
      }
      @Override public java.io.InputStream getInputStream() {
        return new java.io.ByteArrayInputStream("{\"choices\":[{\"message\":{\"content\":\"OK\"}}]}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
      }
    }).verifyGitHubModels("github_pat_1234567890abcdef1234567890", "openai/gpt-4o", c -> {});
    assertEquals(GeminiAccess.PROVIDER_GITHUB, ver.provider);
    assertEquals("openai/gpt-4.1", ver.model);
    assertEquals("application/vnd.github+json", capturedHeaders.get(0).get("Accept"));
    assertEquals("2022-11-28", capturedHeaders.get(0).get("X-GitHub-Api-Version"));
    assertEquals("identity", capturedHeaders.get(0).get("Accept-Encoding"));

    // 2. verifyGitHubModels rejects non-JSON 200 OK proxy body (no false-positive verification!)
    try {
      new GeminiAccess(url -> new StubHttpsConnection(url) {
        @Override public int getResponseCode() { return 200; }
        @Override public java.io.InputStream getInputStream() {
          return new java.io.ByteArrayInputStream("OK\r\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
      }).verifyGitHubModels("github_pat_1234567890abcdef1234567890", "openai/gpt-4o", c -> {});
      fail("Expected verifyGitHubModels to reject non-JSON plain text body");
    } catch (GeminiAccess.Failure expected) {
      assertEquals("GITHUB_INVALID_JSON", expected.code);
    }

    // 3. CodeArchitectEngine.callOpenAiStreamOnce: handles gzipped SSE with empty prompt_filter_results chunk + null delta content + HTML chunks
    String ssePayload =
      "data: {\"choices\":[],\"prompt_filter_results\":[]}\n\n" +
      "data: {\"choices\":[{\"delta\":{\"role\":\"assistant\",\"content\":null}}]}\n\n" +
      "data: {\"choices\":[{\"delta\":{\"content\":\"<!doctype html><html>\"}}]}\n\n" +
      "data: {\"choices\":[{\"delta\":{\"content\":\"<body><h1>Turbo 3D</h1></body></html>\"}}]}\n\n" +
      "data: [DONE]\n\n";
    java.io.ByteArrayOutputStream gzOut = new java.io.ByteArrayOutputStream();
    try (java.util.zip.GZIPOutputStream gz = new java.util.zip.GZIPOutputStream(gzOut)) {
      gz.write(ssePayload.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
    final byte[] gzBytes = gzOut.toByteArray();
    final java.util.Map<String, String> streamReqHeaders = new java.util.LinkedHashMap<>();
    final String[] streamReqBody = { "" };
    final int[] liveChunks = { 0 };
    String streamed = CodeArchitectEngine.callOpenAiStreamOnce(
      GeminiAccess.PROVIDER_GITHUB, "github_pat_1234567890abcdef1234567890", "deepseek/DeepSeek-R1",
      "Return HTML", "Build car", 8000,
      url -> new StubHttpsConnection(url) {
        @Override public int getResponseCode() {
          streamReqHeaders.putAll(reqHeaders);
          streamReqBody[0] = writtenBody();
          return 200;
        }
        @Override public String getContentEncoding() { return "gzip"; }
        @Override public java.io.InputStream getInputStream() { return new java.io.ByteArrayInputStream(gzBytes); }
      },
      () -> false,
      c -> {},
      new CodeArchitectEngine.StreamObserver() {
        @Override public void onStatus(String stage, String message) {}
        @Override public void onChunk(String delta, String fullSoFar) { liveChunks[0]++; }
      }
    );
    assertEquals("<!doctype html><html><body><h1>Turbo 3D</h1></body></html>", streamed);
    assertTrue("Expected live observer chunks", liveChunks[0] > 0);
    assertEquals("application/vnd.github+json", streamReqHeaders.get("Accept"));
    assertEquals("2022-11-28", streamReqHeaders.get("X-GitHub-Api-Version"));
    assertFalse("DeepSeek-R1 request must not send temperature", streamReqBody[0].contains("\"temperature\""));
    assertTrue("GitHub max_tokens must be capped at 4096", streamReqBody[0].contains("\"max_tokens\":4096"));
  }

  @Test public void dualSlotAutoSwitchAndFileAttachmentStaging() {
    // 1. Curated GitHub slot includes ChatGPT (GPT-4o/4.1), xAI Grok 3 & DeepSeek V3/R1
    java.util.List<String> ghModels = java.util.Arrays.asList(GeminiAccess.PREFERRED_GITHUB_MODELS);
    assertEquals(7, ghModels.size());
    assertTrue(ghModels.contains("openai/gpt-4o"));
    assertTrue(ghModels.contains("openai/gpt-4.1"));
    assertTrue(ghModels.contains("xai/grok-3"));
    assertTrue(ghModels.contains("xai/grok-3-mini"));
    assertTrue(ghModels.contains("deepseek/DeepSeek-V3-0324"));
    assertTrue(ghModels.contains("deepseek/DeepSeek-R1"));
    assertTrue(ghModels.contains("openai/gpt-4o-mini"));

    // 2. Smart GitHub auto-switch picks GPT-4o for vision, DeepSeek-R1 for math/reasoning, DeepSeek-V3 for code, GPT-4o-mini for quick chat
    assertEquals("openai/gpt-4o", GeminiAccess.pickSmartGithubModel("describe this photo", false, false, true, false));
    assertEquals("deepseek/DeepSeek-R1", GeminiAccess.pickSmartGithubModel("prove the quadratic formula step by step", false, true, false, false));
    assertEquals("deepseek/DeepSeek-V3-0324", GeminiAccess.pickSmartGithubModel("write a Python script for quicksort", true, false, false, false));
    assertEquals("openai/gpt-4o-mini", GeminiAccess.pickSmartGithubModel("hello", false, false, false, false));

    // 3. Smart Gemini auto-switch picks from discovered API-key models by task
    java.util.List<String> discovered = java.util.Arrays.asList("gemini-2.5-pro", "gemini-2.5-flash", "gemini-2.5-flash-lite");
    assertEquals("gemini-2.5-pro", GeminiAccess.pickSmartGeminiModel("architect a complex compiler", discovered, true, false, false));
    assertEquals("gemini-2.5-flash", GeminiAccess.pickSmartGeminiModel("hi", discovered, false, false, false));
    assertEquals("gemini-2.5-pro", GeminiAccess.pickSmartGeminiModel("analyze this attached picture and explain", discovered, false, false, true));
    assertEquals("gemini-2.5-flash-lite", GeminiAccess.pickSmartGeminiModel("hi", java.util.Collections.singletonList("gemini-2.5-flash-lite"), false, false, false));

    // 4. Short model labels for top real-time header
    assertEquals("GPT-4o", GeminiAccess.shortModelLabel(GeminiAccess.PROVIDER_GITHUB, "openai/gpt-4o"));
    assertEquals("GPT-4o Mini", GeminiAccess.shortModelLabel(GeminiAccess.PROVIDER_GITHUB, "openai/gpt-4o-mini"));
    assertEquals("DeepSeek V3", GeminiAccess.shortModelLabel(GeminiAccess.PROVIDER_GITHUB, "deepseek/DeepSeek-V3-0324"));
    assertEquals("DeepSeek R1", GeminiAccess.shortModelLabel(GeminiAccess.PROVIDER_GITHUB, "deepseek/DeepSeek-R1"));
    assertEquals("Gemini 2.5 Flash", GeminiAccess.shortModelLabel(GeminiAccess.PROVIDER_GEMINI, "gemini-2.5-flash"));

    // 5. FileAttachment MIME/extension support, size formatting & PDF text extraction
    assertTrue(FileAttachment.isLikelyTextFile("text/plain", "notes.txt"));
    assertTrue(FileAttachment.isLikelyTextFile("application/octet-stream", "main.py"));
    assertTrue(FileAttachment.isLikelyTextFile("application/json", "data.json"));
    assertFalse(FileAttachment.isLikelyTextFile("application/zip", "archive.zip"));
    assertEquals("512 B", FileAttachment.formatSize(512));
    assertEquals("2.0 KB", FileAttachment.formatSize(2048));
    byte[] fakePdf = "%PDF-1.4 (Hello Vishal Jarvis Report 2026) Tj".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    String extracted = FileAttachment.extractReadableAsciiFromPdf(fakePdf, 500);
    assertTrue(extracted.contains("Hello Vishal Jarvis Report 2026"));
  }

  @Test public void githubModelsMagicGzipSseParserAndAzureEndpointFallback() throws Exception {
    // 1. parseOpenAiOrSseJson handles UTF-8 BOM, SSE data: stream on non-stream response, and reasoning_content promotion
    org.json.JSONObject bomParsed = GeminiAccess.parseOpenAiOrSseJson(
      "\uFEFF  {\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":null,\"reasoning_content\":\"OK from DeepSeek R1\"}}]}"
    );
    assertEquals("OK from DeepSeek R1",
      bomParsed.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content"));

    org.json.JSONObject sseParsed = GeminiAccess.parseOpenAiOrSseJson(
      "data: {\"choices\":[{\"delta\":{\"content\":\"Hello \"}}]}\n\n" +
      "data: {\"choices\":[{\"delta\":{\"content\":\"GitHub\"}}]}\n\n" +
      "data: [DONE]\n"
    );
    assertEquals("Hello GitHub",
      sseParsed.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content"));

    // 2. Magic-byte GZIP decompression in openBodyStream even when Content-Encoding header is null!
    java.io.ByteArrayOutputStream gzBuf = new java.io.ByteArrayOutputStream();
    try (java.util.zip.GZIPOutputStream gz = new java.util.zip.GZIPOutputStream(gzBuf)) {
      gz.write("{\"choices\":[{\"message\":{\"content\":\"OK\"}}]}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
    final byte[] unlabelledGzip = gzBuf.toByteArray();
    GeminiAccess.VerificationResult verMagicGz = new GeminiAccess(url -> new StubHttpsConnection(url) {
      @Override public int getResponseCode() { return 200; }
      @Override public String getContentEncoding() { return null; } // stripped/missing Content-Encoding header
      @Override public java.io.InputStream getInputStream() { return new java.io.ByteArrayInputStream(unlabelledGzip); }
    }).verifyGitHubModels("github_pat_1234567890abcdef1234567890", "openai/gpt-4o", c -> {});
    assertEquals("openai/gpt-4o", verMagicGz.model);

    // 3. Automatic fallback from models.github.ai/inference to models.inference.ai.azure.com with publisher prefix stripped
    final java.util.List<String> requestedUrls = new java.util.ArrayList<>();
    final java.util.List<String> requestedBodies = new java.util.ArrayList<>();
    GeminiAccess.VerificationResult verAzure = new GeminiAccess(url -> new StubHttpsConnection(url) {
      @Override public int getResponseCode() {
        requestedUrls.add(url.toString());
        requestedBodies.add(writtenBody());
        if (url.toString().contains("models.github.ai")) {
          return 200; // Primary returns non-JSON gateway HTML
        }
        return 200;
      }
      @Override public java.io.InputStream getInputStream() {
        if (url.toString().contains("models.github.ai")) {
          return new java.io.ByteArrayInputStream("<html>Gateway non-JSON</html>".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        return new java.io.ByteArrayInputStream("{\"choices\":[{\"message\":{\"content\":\"OK\"}}]}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
      }
    }).verifyGitHubModels("github_pat_1234567890abcdef1234567890", "openai/gpt-4o", c -> {});
    assertEquals("openai/gpt-4o", verAzure.model);
    int azureIdx = requestedUrls.indexOf("https://models.inference.ai.azure.com/chat/completions");
    assertTrue("Expected Azure fallback URL in requests: " + requestedUrls, azureIdx >= 0);
    assertTrue("Azure fallback must strip openai/ publisher prefix",
      requestedBodies.get(azureIdx).contains("\"model\":\"gpt-4o\""));

    // 4. DualBrainRouter.callGitHubModelOnce also falls back to Azure endpoint and strips reasoning tags
    String answer = DualBrainRouter.callGitHubModelOnce(
      "github_pat_1234567890abcdef1234567890", "deepseek/DeepSeek-R1", "System", "User", 1024,
      url -> new StubHttpsConnection(url) {
        @Override public int getResponseCode() {
          return url.toString().contains("models.github.ai") ? 502 : 200;
        }
        @Override public java.io.InputStream getErrorStream() {
          return new java.io.ByteArrayInputStream("Bad Gateway".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        @Override public java.io.InputStream getInputStream() {
          return new java.io.ByteArrayInputStream(
            "{\"choices\":[{\"message\":{\"content\":\"<think>step 1</think>Solved via Azure GitHub Models!\"}}]}".getBytes(java.nio.charset.StandardCharsets.UTF_8)
          );
        }
      },
      c -> {}
    );
    assertEquals("Solved via Azure GitHub Models!", answer);
  }

  @Test public void githubModelsCompactSystemPromptAndFreeTierTokenBudget() throws Exception {
    // 1. Huge 24,000-char Gemini systemPrompt + math context is compacted below 2,300 chars while keeping math result
    String hugeGeminiSystemPrompt = MobileTools.systemPrompt("You are Vishal Jarvis.", new org.json.JSONArray())
      + "\n## Verified Exact Math Engine Result\nExact deterministic answer: 1500 + 270 = 1770\n"
      + "\n## Internal Live Web Research Context\nKolkata weather is 28°C today.";
    assertTrue("Full Gemini system prompt is > 15,000 chars", hugeGeminiSystemPrompt.length() > 15000);

    String compacted = DualBrainRouter.buildCompactChatSystemPrompt(hugeGeminiSystemPrompt);
    assertTrue("Compacted GitHub Models system prompt must fit inside free-tier token budget (<= 2300 chars)",
      compacted.length() <= 2300);
    assertTrue("Compacted prompt must preserve Verified Exact Math Engine Result",
      compacted.contains("1500 + 270 = 1770"));
    assertTrue("Compacted prompt must preserve Internal Live Web Research Context",
      compacted.contains("Kolkata weather is 28°C today"));

    // 2. HTML blueprints containing <!doctype html> are preserved up to 3600 chars
    String htmlBlueprint = CodeArchitectEngine.buildSystemBlueprint("build 3D car");
    String compactBlueprint = DualBrainRouter.buildCompactChatSystemPrompt(htmlBlueprint);
    assertTrue(compactBlueprint.toLowerCase(java.util.Locale.ROOT).contains("<!doctype html>"));

    // 3. callGitHubModelOnce enforces strict 4K budget on DeepSeek-R1 (max_tokens <= 1536, compact system prompt)
    final java.util.List<String> capturedPayloads = new java.util.ArrayList<>();
    String r1Reply = DualBrainRouter.callGitHubModelOnce(
      "github_pat_1234567890abcdef1234567890",
      "deepseek/DeepSeek-R1",
      hugeGeminiSystemPrompt,
      "1500 টাকার 18% GST কত?",
      4096,
      url -> new StubHttpsConnection(url) {
        @Override public int getResponseCode() {
          capturedPayloads.add(writtenBody());
          return 200;
        }
        @Override public java.io.InputStream getInputStream() {
          return new java.io.ByteArrayInputStream(
            "{\"choices\":[{\"message\":{\"content\":\"মোট ১৭৭০ টাকা।\"}}]}".getBytes(java.nio.charset.StandardCharsets.UTF_8)
          );
        }
      },
      c -> {}
    );
    assertEquals("মোট ১৭৭০ টাকা।", r1Reply);
    org.json.JSONObject sentJson = new org.json.JSONObject(capturedPayloads.get(0));
    assertTrue("DeepSeek-R1 max_tokens must be capped at 1536 to stay inside 4000-token limit",
      sentJson.getInt("max_tokens") <= 1536);
    String sentSys = sentJson.getJSONArray("messages").getJSONObject(0).getString("content");
    assertTrue("DeepSeek-R1 system prompt must be compacted (<= 1700 chars)",
      sentSys.length() <= 1700);
  }

  @Test public void groqApiKeySanitizationAndSmartRouting() throws Exception {
    // 1. GeminiAccess.sanitizeKey strips GROQ_API_KEY=, quotes, Bearer, and invisible spaces
    String sampleGroq = "gsk_" + "AbCdEfGhIjKlMnOpQrStUvWxYz1234567890";
    assertEquals(sampleGroq, GeminiAccess.sanitizeKey("GROQ_API_KEY=" + sampleGroq));
    assertEquals(sampleGroq, GeminiAccess.sanitizeKey("GROQ_API_KEY = \"" + sampleGroq + "\""));
    assertEquals(sampleGroq, GeminiAccess.sanitizeKey("Bearer '" + sampleGroq + "'"));
    assertEquals(GeminiAccess.PROVIDER_GROQ, GeminiAccess.detectProvider("GROQ_API_KEY=" + sampleGroq, ""));

    // 2. pickSmartGroqModel & shortModelLabel return real Groq LPU models
    java.util.List<String> discovered = java.util.Arrays.asList(GeminiAccess.PREFERRED_GROQ_MODELS);
    assertEquals("llama-3.3-70b-versatile",
      GeminiAccess.pickSmartGroqModel("build a 3D racing game", discovered, true, false, false));
    assertEquals("meta-llama/llama-4-scout-17b-16e-instruct",
      GeminiAccess.pickSmartGroqModel("দেখো এই ছবিতে কী আছে", discovered, false, false, true));
    assertEquals("Llama 3.3 70B",
      GeminiAccess.shortModelLabel(GeminiAccess.PROVIDER_GROQ, "llama-3.3-70b-versatile"));
    assertEquals("Llama 4 Scout",
      GeminiAccess.shortModelLabel(GeminiAccess.PROVIDER_GROQ, "meta-llama/llama-4-scout-17b-16e-instruct"));

    // 3. If a Groq key (gsk_...) is used in DualBrainRouter.callGitHubModelOnce, it routes to api.groq.com with a Groq model
    final java.util.List<String> urls = new java.util.ArrayList<>();
    final java.util.List<String> payloads = new java.util.ArrayList<>();
    String groqReply = DualBrainRouter.callGitHubModelOnce(
      "GROQ_API_KEY=" + sampleGroq,
      "openai/gpt-4o",
      "You are Vishal Jarvis.",
      "হ্যালো জারভিস, কেমন আছো?",
      1024,
      url -> new StubHttpsConnection(url) {
        @Override public int getResponseCode() {
          urls.add(url.toString());
          payloads.add(writtenBody());
          return 200;
        }
        @Override public java.io.InputStream getInputStream() {
          return new java.io.ByteArrayInputStream(
            "{\"choices\":[{\"message\":{\"content\":\"আমি ভালো আছি! Groq LPU থেকে বলছি।\"}}]}".getBytes(java.nio.charset.StandardCharsets.UTF_8)
          );
        }
      },
      c -> {}
    );
    assertEquals("আমি ভালো আছি! Groq LPU থেকে বলছি।", groqReply);
    assertFalse(urls.isEmpty());
    assertTrue("Groq key must route to api.groq.com, got: " + urls.get(0),
      urls.get(0).startsWith("https://api.groq.com/openai/v1/chat/completions"));
    org.json.JSONObject groqSent = new org.json.JSONObject(payloads.get(0));
    assertEquals("llama-3.3-70b-versatile", groqSent.getString("model"));
  }

  @Test public void voiceAudioClarityAndActionAccuracyRegressionTests() throws Exception {
    // 1. SpeechEnhancer must NOT amplify quiet room noise 8x during silence
    SpeechEnhancer enhancer = new SpeechEnhancer();
    byte[] frame = new byte[SpeechEnhancer.FRAME * 2];
    double maxSilenceRms = 0.0;
    for (int f = 0; f < 40; f++) {
      for (int i = 0; i < SpeechEnhancer.FRAME; i++) {
        double t = (f * SpeechEnhancer.FRAME + i) / 16000.0;
        double roomNoise = 0.004 * Math.sin(2.0 * Math.PI * 500.0 * t);
        int sample = (int) Math.round(roomNoise * 32767.0);
        frame[i * 2] = (byte) (sample & 0xFF);
        frame[i * 2 + 1] = (byte) ((sample >> 8) & 0xFF);
      }
      enhancer.process(frame, 0, frame.length);
      if (f >= 25) {
        double energy = 0.0;
        for (int i = 0; i < SpeechEnhancer.FRAME; i++) {
          short s = (short) ((frame[i * 2] & 0xFF) | (frame[i * 2 + 1] << 8));
          double norm = s / 32768.0;
          energy += norm * norm;
        }
        double rms = Math.sqrt(energy / SpeechEnhancer.FRAME);
        if (rms > maxSilenceRms) maxSilenceRms = rms;
      }
    }
    assertTrue("Silence noise must NOT be boosted by AGC (was " + maxSilenceRms + ")", maxSilenceRms < 0.012);

    // 2. CodeArchitectEngine must NOT hijack app opens, installs, scores, or news
    assertFalse(CodeArchitectEngine.isInteractiveHtmlBuildRequest("আজকের ক্রিকেট ম্যাচের স্কোর কত?"));
    assertFalse(CodeArchitectEngine.isInteractiveHtmlBuildRequest("লুডো কিং খোলো"));
    assertFalse(CodeArchitectEngine.isInteractiveHtmlBuildRequest("ফুটবল খবর বলো"));
    assertFalse(CodeArchitectEngine.isInteractiveHtmlBuildRequest("ফ্রি ফায়ার ইনস্টল করো"));
    assertFalse(CodeArchitectEngine.isInteractiveHtmlBuildRequest("what is the live cricket score"));
    assertTrue(CodeArchitectEngine.isInteractiveHtmlBuildRequest("একটা 3D কার রেসিং গেম বানিয়ে দাও"));
    assertTrue(CodeArchitectEngine.isInteractiveHtmlBuildRequest("build a cricket game"));

    // 3. Compact system prompt fits cleanly within the 3600-char OpenAI budget without mid-sentence truncation
    String compact = MobileTools.compactSystemPrompt("", new org.json.JSONArray());
    assertTrue("Compact prompt must include STRICT ACTION ACCURACY guardrail", compact.contains("STRICT ACTION ACCURACY"));
    assertTrue("Compact prompt should stay <= 3200 chars, got " + compact.length(), compact.length() <= 3200);

    // 4. Groq failed_generation XML tool call salvage handles missing '>' after function name
    org.json.JSONArray salvaged = AiAgent.parseFailedGenerationToolCalls(
      "<function=mobile_action {\"action\":\"open_app\",\"app\":\"youtube\"}</function>"
    );
    assertEquals(1, salvaged.length());
    assertEquals("mobile_action", salvaged.getJSONObject(0).getString("name"));
    assertEquals("open_app", salvaged.getJSONObject(0).getJSONObject("args").getString("action"));
  }

  @Test public void worldTasteThreePipelineAndBlueprints() throws Exception {
    // 1. CodeArchitectEngine injects 3-step WorldTaste pipeline across 3D racing, 3D games, and 3D studio blueprints
    String carBlueprint = CodeArchitectEngine.buildSystemBlueprint("3D car racing game");
    assertTrue(carBlueprint.contains("THREE.WorldTaste.applyArtDirection"));
    assertTrue(carBlueprint.contains("createTerrain"));
    assertTrue(carBlueprint.contains("createFoliage"));
    assertTrue(carBlueprint.contains("createCar"));

    String jetGameBlueprint = CodeArchitectEngine.buildSystemBlueprint("Build a 3D island jet flight game");
    assertTrue(jetGameBlueprint.contains("THREE.WorldTaste"));
    assertTrue(jetGameBlueprint.contains("validateSceneHealth"));
    assertTrue(jetGameBlueprint.contains("golden-hour-valley"));

    String studioBlueprint = CodeArchitectEngine.buildSystemBlueprint("360° 3D model of Taj Mahal monument");
    assertTrue(studioBlueprint.contains("THREE.WorldTaste.applyArtDirection"));
    assertTrue(studioBlueprint.contains("createWater"));

    // 2. MainActivity sandbox auto-injects canvas-three.js when HTML uses WorldTaste
    String wtDoc = MainActivity.buildSandboxedPreviewDoc(
      "<html><head></head><body><script>const decl = WorldTaste.declareWorld({ preset: 'alpine-dawn' });</script></body></html>");
    assertTrue(wtDoc.contains("https://appassets.androidplatform.net/assets/canvas-three.js"));

    // 3. Built offline canvas-three.js asset exists and exports WorldTaste + all presets
    java.io.File cwdBundle = new java.io.File("app/src/main/assets/canvas-three.js");
    java.io.File parentBundle = new java.io.File("../app/src/main/assets/canvas-three.js");
    java.io.File bundle = cwdBundle.exists() ? cwdBundle : parentBundle;
    assertTrue("Built canvas-three.js must exist in app/src/main/assets/", bundle.exists() && bundle.length() > 100_000);
    String js = new String(java.nio.file.Files.readAllBytes(bundle.toPath()), java.nio.charset.StandardCharsets.UTF_8);
    assertTrue(js.contains("WorldTaste"));
    assertTrue(js.contains("golden-hour-valley"));
    assertTrue(js.contains("neon-rain-tokyo"));
    assertTrue(js.contains("bioluminescent-cove"));
  }

  @Test public void omniRouteGatewayRoutingCompressionAndSecurityTests() throws Exception {
    OmniRouteEngine.clearCooldowns();

    // 1. Custom OmniRoute URL validation + SSRF guard
    assertEquals("", OmniRouteEngine.validateCustomEndpoint(""));
    assertEquals("https://omni.example.com/v1", OmniRouteEngine.validateCustomEndpoint("https://omni.example.com/v1/chat/completions"));
    assertEquals("https://router.example.org:8443/api/v1", OmniRouteEngine.validateCustomEndpoint("https://router.example.org:8443/api/v1/models/"));
    String[] unsafeUrls = {
      "http://omni.example.com/v1",
      "https://user:secret@omni.example.com/v1",
      "https://localhost:3000/v1",
      "https://127.0.0.1/v1",
      "https://169.254.169.254/latest",
      "https://192.168.1.10/v1",
      "https://10.0.0.5/v1",
      "https://172.16.4.2/v1"
    };
    for (String bad : unsafeUrls) {
      boolean rejected = false;
      try {
        OmniRouteEngine.validateCustomEndpoint(bad);
      } catch (IllegalArgumentException expected) {
        rejected = true;
      }
      assertTrue("Unsafe OmniRoute URL must be rejected: " + bad, rejected);
    }

    // 2. Provider auto-detection, model matching & clean badges
    assertEquals(GeminiAccess.PROVIDER_OPENROUTER, GeminiAccess.detectProvider("sk-or-v1-abcdefghijklmnopqrstuvwxyz1234", ""));
    assertEquals(GeminiAccess.PROVIDER_OPENAI, GeminiAccess.detectProvider("sk-proj-abcdefghijklmnopqrstuvwxyz1234", ""));
    assertEquals(GeminiAccess.PROVIDER_DEEPSEEK, GeminiAccess.detectProvider("sk-abcdefghijklmnopqrstuvwxyz1234", "deepseek-chat"));
    assertEquals(GeminiAccess.PROVIDER_CUSTOM, GeminiAccess.detectProvider("sk-omni-custom-key-1234567890", "", "https://omni.example.com/v1"));
    assertEquals("Claude Sonnet 4", GeminiAccess.shortModelLabel(GeminiAccess.PROVIDER_OPENROUTER, "anthropic/claude-sonnet-4"));
    assertEquals("GPT-4.1", GeminiAccess.shortModelLabel(GeminiAccess.PROVIDER_OPENAI, "gpt-4.1"));
    assertEquals("DeepSeek Chat", GeminiAccess.shortModelLabel(GeminiAccess.PROVIDER_DEEPSEEK, "deepseek-chat"));
    assertEquals("Codestral", GeminiAccess.shortModelLabel(GeminiAccess.PROVIDER_MISTRAL, "codestral-latest"));
    assertTrue(GeminiAccess.isProviderModelMatch(GeminiAccess.PROVIDER_OPENROUTER, "anthropic/claude-3.7-sonnet"));
    assertTrue(GeminiAccess.isProviderModelMatch(GeminiAccess.PROVIDER_OPENAI, "o4-mini"));
    assertTrue(OmniRouteEngine.isReasoningModel("openai/o4-mini"));
    assertTrue(OmniRouteEngine.isReasoningModel("deepseek-reasoner"));
    assertFalse(OmniRouteEngine.isReasoningModel("anthropic/claude-sonnet-4"));

    // 3. Quota-aware cooldown circuit breaker skips rate-limited 429 models
    long now = 1_700_000_000_000L;
    java.util.List<String> pool = java.util.Arrays.asList("anthropic/claude-sonnet-4", "openai/gpt-4.1", "google/gemini-2.5-flash");
    OmniRouteEngine.recordFailure(GeminiAccess.PROVIDER_OPENROUTER, "anthropic/claude-sonnet-4", 429, now);
    java.util.List<String> reordered = OmniRouteEngine.orderAvailableCandidates(GeminiAccess.PROVIDER_OPENROUTER, pool, now + 1000L);
    assertEquals("openai/gpt-4.1", reordered.get(0));
    assertEquals("anthropic/claude-sonnet-4", reordered.get(2));
    assertFalse(OmniRouteEngine.isCoolingDown(GeminiAccess.PROVIDER_OPENROUTER, "anthropic/claude-sonnet-4", now + 60_000L));
    OmniRouteEngine.recordSuccess(GeminiAccess.PROVIDER_OPENROUTER, "anthropic/claude-sonnet-4");

    // 4. RTK / Caveman token & history compression
    String noisyPrompt = "Hello   world   from   Jarvis   \n\n\n\n<!-- verbose build remark -->\n\nKeep line 2";
    OmniRouteEngine.CompressionResult compressed = OmniRouteEngine.compressPromptText(noisyPrompt, 0);
    assertFalse(compressed.text.contains("verbose build remark"));
    assertTrue(compressed.estimatedTokensSaved > 0);
    assertTrue(compressed.text.contains("Keep line 2"));

    org.json.JSONArray msgs = new org.json.JSONArray()
      .put(new org.json.JSONObject().put("role", "system").put("content", "System prompt"))
      .put(new org.json.JSONObject().put("role", "user").put("content", "Turn 1"))
      .put(new org.json.JSONObject().put("role", "assistant").put("content", new String(new char[900]).replace('\0', 'a')))
      .put(new org.json.JSONObject().put("role", "user").put("content", "Recent 1"))
      .put(new org.json.JSONObject().put("role", "assistant").put("content", "Recent 2"))
      .put(new org.json.JSONObject().put("role", "user").put("content", "Recent 3"))
      .put(new org.json.JSONObject().put("role", "user").put("content", "Latest message"));
    OmniRouteEngine.MessagesCompressionResult msgRes = OmniRouteEngine.compressOpenAiMessages(msgs, 260);
    assertTrue(msgRes.estimatedTokensSaved > 100);
    assertEquals("System prompt", msgRes.messages.getJSONObject(0).getString("content"));
    assertEquals("Latest message", msgRes.messages.getJSONObject(6).getString("content"));

    // 5. Mock OpenRouter & Custom OmniRoute verification over HttpsURLConnection
    java.util.List<String> hitUrls = new java.util.ArrayList<>();
    java.util.Map<String, String> seenHeaders = new java.util.LinkedHashMap<>();
    GeminiAccess mockAccess = new GeminiAccess(url -> {
      hitUrls.add(url.toString());
      return new StubHttpsConnection(url) {
        @Override public void setRequestProperty(String k, String v) {
          super.setRequestProperty(k, v);
          seenHeaders.put(k, v);
        }
        @Override public int getResponseCode() {
          return url.toString().endsWith("/models") ? 200 : 200;
        }
        @Override public java.io.InputStream getInputStream() {
          return new java.io.ByteArrayInputStream(
            "{\"data\":[{\"id\":\"anthropic/claude-sonnet-4\"},{\"id\":\"openai/gpt-4.1\"}]}".getBytes(java.nio.charset.StandardCharsets.UTF_8)
          );
        }
      };
    });
    GeminiAccess.VerificationResult orRes = mockAccess.verifyAndDetectModel("sk-or-v1-testtoken1234567890", "", c -> {});
    assertEquals(GeminiAccess.PROVIDER_OPENROUTER, orRes.provider);
    assertEquals("anthropic/claude-sonnet-4", orRes.model);
    assertEquals("https://openrouter.ai/api/v1/models", hitUrls.get(0));
    assertEquals(OmniRouteEngine.OPENROUTER_REFERER, seenHeaders.get("HTTP-Referer"));

    // 6. Single-key cross-gateway resolution (Claude Sonnet, Grok 3, DeepSeek, GPT-4.1 via 1 OpenRouter or GitHub token)
    OmniRouteEngine.RouteTarget claudeViaOr = OmniRouteEngine.resolveTargetForModel(
      "anthropic/claude-sonnet-4", "AIzaSyTest1234567890", "", "sk-or-v1-hubtoken1234567890", ""
    );
    assertNotNull(claudeViaOr);
    assertEquals(GeminiAccess.PROVIDER_OPENROUTER, claudeViaOr.provider);
    assertEquals("anthropic/claude-sonnet-4", claudeViaOr.model);

    OmniRouteEngine.RouteTarget grokViaGh = OmniRouteEngine.resolveTargetForModel(
      "x-ai/grok-3", "AIzaSyTest1234567890", "", "", "ghp_githubtoken1234567890"
    );
    assertNotNull(grokViaGh);
    assertEquals(GeminiAccess.PROVIDER_GITHUB, grokViaGh.provider);
    assertEquals("xai/grok-3", grokViaGh.model);

    OmniRouteEngine.RouteTarget freeDeepSeekViaOr = OmniRouteEngine.resolveTargetForModel(
      "deepseek-reasoner", "", "", "sk-or-v1-hubtoken1234567890", ""
    );
    assertNotNull(freeDeepSeekViaOr);
    assertEquals(GeminiAccess.PROVIDER_OPENROUTER, freeDeepSeekViaOr.provider);
    assertEquals("deepseek/deepseek-r1:free", freeDeepSeekViaOr.model);

    // 7. Live Server Auto-Router builds deduplicated multi-gateway failover plan and pushes cooling targets to the back
    OmniRouteEngine.clearCooldowns();
    OmniRouteEngine.recordFailure(GeminiAccess.PROVIDER_GEMINI, "gemini-2.5-flash", 429);
    java.util.List<OmniRouteEngine.RouteTarget> livePlan = OmniRouteEngine.buildLiveAutoPlan(
      "Explain quantum tunneling step by step",
      false,
      true,
      false,
      "AIzaSyTest1234567890",
      "",
      java.util.Arrays.asList("gemini-2.5-flash", "gemini-2.5-pro"),
      "sk-or-v1-hubtoken1234567890",
      java.util.Arrays.asList("openrouter/free", "anthropic/claude-sonnet-4", "x-ai/grok-3"),
      "ghp_githubtoken1234567890",
      java.util.Arrays.asList("openai/gpt-4.1", "xai/grok-3", "deepseek/DeepSeek-R1")
    );
    assertTrue("Live plan must include multiple healthy servers", livePlan.size() >= 6);
    assertFalse("Cooling-down gemini-2.5-flash must not be first in live plan",
      "gemini-2.5-flash".equals(livePlan.get(0).model));
    OmniRouteEngine.clearCooldowns();

    // 8. Model labels & GitHub xAI Grok / OpenRouter Free matching
    assertEquals("OpenRouter Free", GeminiAccess.shortModelLabel(GeminiAccess.PROVIDER_OPENROUTER, "openrouter/free"));
    assertEquals("Grok 3", GeminiAccess.shortModelLabel(GeminiAccess.PROVIDER_GITHUB, "xai/grok-3"));
    assertEquals("DeepSeek R1 Free", GeminiAccess.shortModelLabel(GeminiAccess.PROVIDER_OPENROUTER, "deepseek/deepseek-r1:free"));
    assertTrue(GeminiAccess.isProviderModelMatch(GeminiAccess.PROVIDER_GITHUB, "xai/grok-3"));
    assertTrue(GeminiAccess.isProviderModelMatch(GeminiAccess.PROVIDER_OPENROUTER, "openrouter/free"));

    // 9. Large (>600KB) OpenRouter /models catalog & HTTP 402 insufficient-credits cooldown failover
    StringBuilder bigCatalog = new StringBuilder("{\"data\":[{\"id\":\"openrouter/free\"}");
    for (int idx = 0; idx < 6500; idx++) {
      bigCatalog.append(",{\"id\":\"vendor/model-entry-").append(idx)
        .append("\",\"description\":\"Extended live gateway catalog metadata padding entry ")
        .append(idx).append("\"}");
    }
    bigCatalog.append("]}");
    byte[] bigCatalogBytes = bigCatalog.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    assertTrue("Simulated OpenRouter catalog must exceed 600KB", bigCatalogBytes.length > 600_000);
    GeminiAccess largeCatalogAccess = new GeminiAccess(url -> new StubHttpsConnection(url) {
      @Override public int getResponseCode() { return 200; }
      @Override public java.io.InputStream getInputStream() {
        return new java.io.ByteArrayInputStream(bigCatalogBytes);
      }
    });
    GeminiAccess.VerificationResult largeRes = largeCatalogAccess.verifyAndDetectModel("sk-or-v1-largetoken1234567890", "", c -> {});
    assertEquals(GeminiAccess.PROVIDER_OPENROUTER, largeRes.provider);
    assertTrue(largeRes.availableModels.contains("openrouter/free"));

    GeminiAccess.Failure creditFail = GeminiAccess.failure(
      GeminiAccess.PROVIDER_OPENROUTER, 402, "{\"error\":{\"message\":\"Insufficient credits\"}}"
    );
    assertEquals("INSUFFICIENT_CREDITS", creditFail.code);
    assertEquals(402, creditFail.status);

    OmniRouteEngine.clearCooldowns();
    long creditNow = 1_700_000_000_000L;
    OmniRouteEngine.recordFailure(GeminiAccess.PROVIDER_OPENROUTER, "anthropic/claude-sonnet-4", 402, creditNow);
    assertTrue(OmniRouteEngine.isCoolingDown(GeminiAccess.PROVIDER_OPENROUTER, "anthropic/claude-sonnet-4", creditNow + 300_000L));
    java.util.List<String> reorderedAfter402 = OmniRouteEngine.orderAvailableCandidates(
      GeminiAccess.PROVIDER_OPENROUTER,
      java.util.Arrays.asList("anthropic/claude-sonnet-4", "openrouter/free", "deepseek/deepseek-chat-v3-0324:free"),
      creditNow + 10_000L
    );
    assertEquals("openrouter/free", reorderedAfter402.get(0));
    assertEquals("anthropic/claude-sonnet-4", reorderedAfter402.get(2));
    assertFalse(OmniRouteEngine.isCoolingDown(GeminiAccess.PROVIDER_OPENROUTER, "anthropic/claude-sonnet-4", creditNow + 601_000L));
    assertTrue("402 on OpenRouter must enable free-only credit protection",
      OmniRouteEngine.isOpenRouterCreditLimited(creditNow + 10_000L));
    OmniRouteEngine.markOpenRouterCreditLimited();
    String pickedAfter402 = GeminiAccess.pickSmartOpenRouterModel(
      "Build a snake game",
      java.util.Arrays.asList("anthropic/claude-sonnet-4", "x-ai/grok-3", "deepseek/deepseek-chat-v3-0324:free", "openrouter/free"),
      true, false, false
    );
    assertEquals("deepseek/deepseek-chat-v3-0324:free", pickedAfter402);
    OmniRouteEngine.clearCooldowns();

    // 10. Live Code Writer streaming <think> split-tag filter, reasoning_content detection, intent routing & JSON salvage
    CodeArchitectEngine.ThinkTagFilter filter = new CodeArchitectEngine.ThinkTagFilter();
    StringBuilder streamedHtml = new StringBuilder();
    streamedHtml.append(filter.feed("<thi"));
    streamedHtml.append(filter.feed("nk>planning the layout"));
    assertTrue(filter.isInsideThink());
    streamedHtml.append(filter.feed(" cleanly</th"));
    streamedHtml.append(filter.feed("ink><!doctype html><html><body>OK</body></html>"));
    assertFalse(filter.isInsideThink());
    streamedHtml.append(filter.flush());
    assertEquals("<!doctype html><html><body>OK</body></html>", streamedHtml.toString());

    org.json.JSONObject reasonChunk = new org.json.JSONObject("{\"choices\":[{\"delta\":{\"reasoning_content\":\"Planning 3D scene\",\"content\":\"\"}}]}");
    CodeArchitectEngine.OpenAiDelta reasonDelta = CodeArchitectEngine.extractOpenAiDelta(reasonChunk);
    assertTrue(reasonDelta.hasReasoning);
    assertEquals("", reasonDelta.content);

    assertTrue(CodeArchitectEngine.isInteractiveHtmlBuildRequest("Build a cricket game with live score"));
    assertTrue(CodeArchitectEngine.isInteractiveHtmlBuildRequest("ekta snake game banao"));
    assertTrue(CodeArchitectEngine.isInteractiveHtmlBuildRequest("একটা ক্যালকুলেটর বানাও"));
    assertFalse(CodeArchitectEngine.isInteractiveHtmlBuildRequest("today's live score"));
    assertFalse(CodeArchitectEngine.isInteractiveHtmlBuildRequest("open YouTube"));

    org.json.JSONObject salvagedCanvas = AiAgent.salvageTruncatedToolArgs(
      "{\"action\":\"open_canvas\",\"kind\":\"html\",\"title\":\"Neon Racer\",\"query\":\"3D car racing game with nitro"
    );
    assertEquals("open_canvas", salvagedCanvas.optString("action"));
    assertEquals("html", salvagedCanvas.optString("kind"));
    assertEquals("Neon Racer", salvagedCanvas.optString("title"));
    assertTrue(salvagedCanvas.optString("query").contains("3D car racing"));
  }

  @Test public void nativeVoiceRoutingLanguageFallbackAndWavHeader() {
    java.util.List<OmniRouteEngine.RouteTarget> geminiFirst = java.util.Collections.singletonList(
      new OmniRouteEngine.RouteTarget(GeminiAccess.PROVIDER_GEMINI, GeminiAccess.PROVIDER_GEMINI, "AIzaTest1234", "gemini-2.5-flash")
    );
    java.util.List<OmniRouteEngine.RouteTarget> openRouterFirst = java.util.Collections.singletonList(
      new OmniRouteEngine.RouteTarget(GeminiAccess.PROVIDER_OPENROUTER, GeminiAccess.PROVIDER_OPENROUTER, "sk-or-test", "openrouter/free")
    );

    // Explicit OpenRouter / GitHub slots always use native voice loop even when primary key is Gemini
    assertTrue(OmniRouteEngine.shouldUseNativeVoice(GeminiAccess.PROVIDER_OPENROUTER, GeminiAccess.PROVIDER_GEMINI, true, false, geminiFirst));
    assertTrue(OmniRouteEngine.shouldUseNativeVoice(GeminiAccess.PROVIDER_GITHUB, GeminiAccess.PROVIDER_GEMINI, true, false, geminiFirst));
    // AUTO slot strictly mirrors the top healthy server in buildLiveAutoPlan
    assertFalse(OmniRouteEngine.shouldUseNativeVoice(JarvisPrefs.SLOT_AUTO, GeminiAccess.PROVIDER_GEMINI, true, false, geminiFirst));
    assertTrue(OmniRouteEngine.shouldUseNativeVoice(JarvisPrefs.SLOT_AUTO, GeminiAccess.PROVIDER_GEMINI, true, false, openRouterFirst));
    // Primary non-Gemini provider (e.g. Groq / Grok) uses native voice
    assertTrue(OmniRouteEngine.shouldUseNativeVoice(GeminiAccess.PROVIDER_GEMINI, GeminiAccess.PROVIDER_GROQ, true, false, java.util.Collections.emptyList()));
    // Primary Gemini uses Gemini Live unless forceNative
    assertFalse(OmniRouteEngine.shouldUseNativeVoice(GeminiAccess.PROVIDER_GEMINI, GeminiAccess.PROVIDER_GEMINI, true, false, java.util.Collections.emptyList()));
    assertTrue(OmniRouteEngine.shouldUseNativeVoice(GeminiAccess.PROVIDER_GEMINI, GeminiAccess.PROVIDER_GEMINI, true, true, java.util.Collections.emptyList()));

    // Language fallback steps bn-IN -> en-IN -> en-US on service/language errors
    assertEquals("en-IN", OmniRouteEngine.nextNativeSpeechLanguage(null, "bn-IN", 12));
    assertEquals("en-US", OmniRouteEngine.nextNativeSpeechLanguage("en-IN", "bn-IN", 5));
    assertEquals("en-US", OmniRouteEngine.nextNativeSpeechLanguage("en-US", "bn-IN", 11));
    assertEquals("bn-IN", OmniRouteEngine.nextNativeSpeechLanguage(null, "bn-IN", 7));

    // RIFF/WAVE PCM16 mono 16kHz header verification
    byte[] pcm = new byte[] { 1, 2, 3, 4, 5, 6 };
    byte[] wav = OmniRouteEngine.encodePcm16ToWav(pcm, 16000);
    assertEquals(44 + pcm.length, wav.length);
    assertEquals('R', wav[0]);
    assertEquals('I', wav[1]);
    assertEquals('F', wav[2]);
    assertEquals('F', wav[3]);
    assertEquals('W', wav[8]);
    assertEquals('A', wav[9]);
    assertEquals('V', wav[10]);
    assertEquals('E', wav[11]);
    assertEquals(16000 & 0xff, wav[24] & 0xff);
    assertEquals((16000 >> 8) & 0xff, wav[25] & 0xff);
    assertEquals(pcm.length, wav[40] & 0xff);
    assertEquals(5, wav[48]);
  }

  private static class StubHttpsConnection extends javax.net.ssl.HttpsURLConnection {
    final java.util.Map<String, String> reqHeaders = new java.util.LinkedHashMap<>();
    final java.io.ByteArrayOutputStream reqOut = new java.io.ByteArrayOutputStream();
    StubHttpsConnection(java.net.URL u) { super(u); }
    @Override public void setRequestProperty(String key, String value) { reqHeaders.put(key, value); }
    @Override public java.io.OutputStream getOutputStream() { return reqOut; }
    String writtenBody() { return new String(reqOut.toByteArray(), java.nio.charset.StandardCharsets.UTF_8); }
    @Override public void disconnect() {}
    @Override public boolean usingProxy() { return false; }
    @Override public void connect() {}
    @Override public String getCipherSuite() { return ""; }
    @Override public java.security.cert.Certificate[] getLocalCertificates() { return null; }
    @Override public java.security.cert.Certificate[] getServerCertificates() { return null; }
  }

  @Test public void providerFixesExplicitSlotQuotaTokenParamsAndCatalog() throws Exception {
    // Custom OmniRoute URL must not hijack a recognisable OpenAI key.
    assertEquals(GeminiAccess.PROVIDER_OPENAI,
      GeminiAccess.detectProvider("sk-proj-test1234567890", "gpt-4.1", "https://gateway.example.com/v1"));
    assertEquals(GeminiAccess.PROVIDER_OPENAI,
      GeminiAccess.detectProvider("sk-test1234567890", "gpt-5", "https://gateway.example.com/v1"));
    assertEquals(GeminiAccess.PROVIDER_CUSTOM,
      GeminiAccess.detectProvider("gatewaykey1234567890", "gpt-4.1", "https://gateway.example.com/v1"));
    assertEquals(GeminiAccess.PROVIDER_OPENAI, GeminiAccess.detectProvider("", "gpt-5-mini", ""));

    // insufficient_quota is distinct from a transient 429 rate limit.
    GeminiAccess.Failure quota = GeminiAccess.failure(GeminiAccess.PROVIDER_OPENAI, 429,
      "{\"error\":{\"message\":\"You exceeded your current quota\",\"code\":\"insufficient_quota\"}}");
    assertEquals("INSUFFICIENT_QUOTA", quota.code);
    assertTrue(quota.getMessage().contains("insufficient_quota"));
    GeminiAccess.Failure rate = GeminiAccess.failure(GeminiAccess.PROVIDER_OPENAI, 429,
      "{\"error\":{\"message\":\"Rate limit reached\",\"code\":\"rate_limit_exceeded\"}}");
    assertEquals("QUOTA_EXCEEDED", rate.code);

    // o-series / GPT-5 require max_completion_tokens on OpenAI and GitHub.
    assertTrue(GeminiAccess.requiresMaxCompletionTokens(GeminiAccess.PROVIDER_OPENAI, "o4-mini"));
    assertTrue(GeminiAccess.requiresMaxCompletionTokens(GeminiAccess.PROVIDER_OPENAI, "gpt-5"));
    assertTrue(GeminiAccess.requiresMaxCompletionTokens(GeminiAccess.PROVIDER_GITHUB, "openai/o3-mini"));
    assertFalse(GeminiAccess.requiresMaxCompletionTokens(GeminiAccess.PROVIDER_OPENAI, "gpt-4.1"));
    assertFalse(GeminiAccess.requiresMaxCompletionTokens(GeminiAccess.PROVIDER_OPENROUTER, "openai/gpt-5"));
    org.json.JSONObject req = GeminiAccess.putTokenLimit(new org.json.JSONObject(),
      GeminiAccess.PROVIDER_OPENAI, "o3-mini", 1024);
    assertEquals(1024, req.getInt("max_completion_tokens"));
    assertFalse(req.has("max_tokens"));

    // 400 parameter errors are recognised so models are not rotated pointlessly.
    assertTrue(GeminiAccess.isParameterError(GeminiAccess.failure(GeminiAccess.PROVIDER_OPENAI, 400,
      "{\"error\":{\"message\":\"Unsupported parameter: 'max_tokens' is not supported with this model. Use 'max_completion_tokens' instead.\"}}")));
    assertFalse(GeminiAccess.isParameterError(GeminiAccess.failure(GeminiAccess.PROVIDER_OPENAI, 400,
      "{\"error\":{\"message\":\"context length exceeded\"}}")));

    // Smart GitHub picker is intersected with the discovered catalog.
    assertEquals("openai/gpt-4o-mini", GeminiAccess.pickSmartGithubModel(
      "describe this photo", java.util.Arrays.asList("openai/gpt-4o-mini"), false, false, true, false));
    assertEquals("openai/gpt-4o", GeminiAccess.pickSmartGithubModel(
      "describe this photo", java.util.Arrays.asList("openai/gpt-4o", "openai/gpt-4o-mini"), false, false, true, false));

    // Same-provider fallback rotation is capped.
    assertTrue(GeminiAccess.providerFallbackCandidates(GeminiAccess.PROVIDER_GITHUB, "openai/gpt-4o").size() <= 3);
    assertTrue(GeminiAccess.providerFallbackCandidates(GeminiAccess.PROVIDER_OPENROUTER, "anthropic/claude-sonnet-4").size() <= 3);

    // Explicit-save slot mapping, including the OpenAI slot.
    assertEquals(GeminiAccess.PROVIDER_OPENAI, MainActivity.slotForProvider(GeminiAccess.PROVIDER_OPENAI));
    assertEquals(GeminiAccess.PROVIDER_GITHUB, MainActivity.slotForProvider(GeminiAccess.PROVIDER_GITHUB));
    assertEquals(GeminiAccess.PROVIDER_OPENROUTER, MainActivity.slotForProvider(GeminiAccess.PROVIDER_OPENROUTER));
    assertEquals(GeminiAccess.PROVIDER_GEMINI, MainActivity.slotForProvider(GeminiAccess.PROVIDER_GEMINI));
    assertTrue(OmniRouteEngine.shouldUseNativeVoice(
      GeminiAccess.PROVIDER_OPENAI, GeminiAccess.PROVIDER_OPENAI, true, false, java.util.Collections.emptyList()));
  }

  @Test public void githubVerifyStopsOnTokenLevelErrorsWithoutAzureMasking() throws Exception {
    final int[] calls = { 0 };
    try {
      new GeminiAccess(url -> new StubHttpsConnection(url) {
        @Override public int getResponseCode() { calls[0]++; return 403; }
        @Override public java.io.InputStream getErrorStream() {
          return new java.io.ByteArrayInputStream(
            "{\"error\":{\"message\":\"token lacks models permission\"}}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
      }).verifyGitHubModels("github_pat_1234567890abcdef1234567890", "openai/gpt-4o", c -> {});
      fail("Expected GitHub verify to surface the 403");
    } catch (GeminiAccess.Failure expected) {
      assertEquals(403, expected.status);
      assertTrue(expected.getMessage().contains("Models: Read-only"));
    }
    assertEquals("401/403/429 must not ping every model or the Azure mirror", 1, calls[0]);
  }

  @Test public void openAiVerifyPingsChatAndSurfacesInsufficientQuota() throws Exception {
    final java.util.List<String> hitUrls = new java.util.ArrayList<>();
    try {
      new GeminiAccess(url -> {
        hitUrls.add(url.toString());
        return new StubHttpsConnection(url) {
          @Override public int getResponseCode() {
            return url.toString().endsWith("/models") ? 200 : 429;
          }
          @Override public java.io.InputStream getInputStream() {
            return new java.io.ByteArrayInputStream(
              "{\"data\":[{\"id\":\"gpt-4.1\"}]}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
          }
          @Override public java.io.InputStream getErrorStream() {
            return new java.io.ByteArrayInputStream(
              "{\"error\":{\"message\":\"You exceeded your current quota\",\"code\":\"insufficient_quota\"}}"
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
          }
        };
      }).verifyAndDetectModel("sk-proj-test1234567890abcdef", "", c -> {});
      fail("Expected OpenAI verify chat ping to surface insufficient_quota");
    } catch (GeminiAccess.Failure expected) {
      assertEquals("INSUFFICIENT_QUOTA", expected.code);
    }
    assertTrue(hitUrls.contains("https://api.openai.com/v1/models"));
    assertTrue(hitUrls.contains("https://api.openai.com/v1/chat/completions"));
  }

  @Test public void streamsGitHubModelsAndOpenRouterButKeepsGroqNonStreaming() {
    assertTrue(AiAgent.shouldStreamOpenAi(GeminiAccess.PROVIDER_GITHUB));
    assertTrue(AiAgent.shouldStreamOpenAi(GeminiAccess.PROVIDER_OPENROUTER));
    assertTrue(AiAgent.shouldStreamOpenAi(GeminiAccess.PROVIDER_OPENAI));
    assertFalse(AiAgent.shouldStreamOpenAi(GeminiAccess.PROVIDER_GROQ));
  }
}
