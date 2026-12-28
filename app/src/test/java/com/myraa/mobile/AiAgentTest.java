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
  @Test public void geminiOnlyKeyDetectionAndModelSelection() {
    // Only Gemini key formats are accepted; every other key shape is
    // treated as "no key saved" and must never be sent anywhere.
    assertTrue(GeminiAccess.isGeminiKey("AIzaSyD1234567890abcdefghijklmnopqrstu"));
    assertTrue(GeminiAccess.isGeminiKey("AQ.Ab8RN6abcdefghijklmnopqrstuvwxyz0123456789"));
    assertTrue(GeminiAccess.isGeminiKey("GEMINI_API_KEY=AIzaSyD1234567890abcdefghijklmnopqrstu"));
    assertFalse(GeminiAccess.isGeminiKey("sk-proj-1234567890abcdefghijklmnop"));
    assertFalse(GeminiAccess.isGeminiKey("sk-or-v1-1234567890abcdefghijklmnop"));
    assertFalse(GeminiAccess.isGeminiKey("ghp_1234567890abcdefghijklmnopqrstuv"));
    assertFalse(GeminiAccess.isGeminiKey("gsk_1234567890abcdefghijklmnopqrstuv"));
    assertFalse(GeminiAccess.isGeminiKey("xai-1234567890abcdefghijklmnopqrstuv"));
    assertFalse(GeminiAccess.isGeminiKey(""));
    assertFalse(GeminiAccess.isGeminiKey(null));
    assertEquals("AIzaSyD1234567890abcdefghijklmnopqrstu",
      GeminiAccess.sanitizeKey("  GEMINI_API_KEY = \"AIzaSyD1234567890abcdefghijklmnopqrstu\" "));

    assertTrue(GeminiAccess.isGeminiModel("gemini-2.5-flash"));
    assertTrue(GeminiAccess.isGeminiModel("models/gemini-2.5-pro"));
    assertFalse(GeminiAccess.isGeminiModel("gpt-4o"));
    assertFalse(GeminiAccess.isGeminiModel("llama-3.3-70b-versatile"));
    assertFalse(GeminiAccess.isGeminiModel(""));

    // Stale non-Gemini entries in a discovered list are ignored.
    assertEquals("gemini-2.5-pro", GeminiAccess.pickSmartGeminiModel(
      "architect a complex compiler",
      java.util.Arrays.asList("gpt-4o", "gemini-2.5-flash", "gemini-2.5-pro"), true, false, false));
    assertEquals("gemini-2.5-flash", GeminiAccess.pickBestGeminiModel(
      java.util.Arrays.asList("gpt-4o", "gemini-2.5-flash")));
    assertEquals("", GeminiAccess.pickBestGeminiModel(java.util.Arrays.asList("gpt-4o")));

    // Gemini fallback rotation is capped.
    java.util.List<String> fb = GeminiAccess.geminiFallbackCandidates("gemini-2.5-flash");
    assertTrue(fb.size() <= 3);
    assertFalse(fb.contains("gemini-2.5-flash"));
    assertEquals("Gemini 2.5 Flash", GeminiAccess.shortModelLabel("gemini-2.5-flash"));
    assertEquals("Gemini 2.5 Flash", GeminiAccess.shortModelLabel("gpt-4o"));
    assertEquals("Gemini 2.5 Flash", GeminiAccess.shortModelLabel(""));
  }

  @Test public void mobileToolsGeminiFunctionDeclarationsSchema() throws Exception {
    org.json.JSONArray tools = MobileTools.declarations();
    assertEquals(2, tools.length());
    org.json.JSONObject first = tools.getJSONObject(0);
    assertEquals(MobileTools.ACTION, first.getString("name"));
    org.json.JSONObject params = first.getJSONObject("parameters");
    assertEquals("OBJECT", params.getString("type"));
    org.json.JSONObject actionProp = params.getJSONObject("properties").getJSONObject("action");
    assertEquals("STRING", actionProp.getString("type"));
    assertEquals(53, actionProp.getJSONArray("enum").length());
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
  @Test public void compactSystemPromptIsSmallerThanFullPrompt() throws Exception {
    String compactPrompt = MobileTools.compactSystemPrompt("Jarvis", new org.json.JSONArray());
    assertTrue(compactPrompt.length() < MobileTools.systemPrompt("Jarvis", new org.json.JSONArray()).length());
  }

  @Test public void systemPromptFollowsSelectedLanguage() throws Exception {
    String english = MobileTools.systemPrompt("Jarvis", new org.json.JSONArray(), "en-IN");
    assertTrue(english.contains("Always reply in English"));
    assertFalse(english.contains("clarifying question in Bengali"));
    assertFalse(english.contains("answer directly in natural Bengali"));
    assertFalse(english.contains("translate the text clearly in Bengali"));

    String bengali = MobileTools.systemPrompt("Jarvis", new org.json.JSONArray(), "bn-IN");
    assertTrue(bengali.contains("Always reply in Bengali"));
    assertTrue(bengali.contains("চলিত বাংলা"));

    String hindi = MobileTools.compactSystemPrompt("Jarvis", new org.json.JSONArray(), "hi-IN");
    assertTrue(hindi.contains("Always reply in Hindi"));
    assertFalse(hindi.contains("Default to natural West Bengal Bengali"));

    // No selection yet: English default, matching the first-launch picker.
    assertEquals("en-IN", JarvisPrefs.normalizeLanguage(null));
    assertEquals("en-IN", JarvisPrefs.normalizeLanguage(""));
    assertEquals("bn-IN", JarvisPrefs.normalizeLanguage("bn-IN"));
  }

  @Test public void speechRecognitionTriesSelectedLanguageFirst() {
    // Selected language is tried first (listen() starts from the pref);
    // this helper only steps to the fallback after a language error.
    assertEquals("en-IN", MainActivity.nextNativeSpeechLanguage(null, "bn-IN", 12));
    assertEquals("en-IN", MainActivity.nextNativeSpeechLanguage("bn-IN", "bn-IN", 12));
    assertEquals("en-US", MainActivity.nextNativeSpeechLanguage("en-IN", "bn-IN", 12));
    assertEquals("en-IN", MainActivity.nextNativeSpeechLanguage(null, "hi-IN", 12));
    assertEquals("en-IN", MainActivity.nextNativeSpeechLanguage("hi-IN", "hi-IN", 12));
    assertEquals("en-US", MainActivity.nextNativeSpeechLanguage("en-IN", "en-IN", 12));
    assertEquals("en-US", MainActivity.nextNativeSpeechLanguage("en-US", "en-US", 12));
    // Non-language errors keep the current language.
    assertEquals("bn-IN", MainActivity.nextNativeSpeechLanguage("bn-IN", "bn-IN", 7));
  }

  @Test public void stripsReasoningTagsFromVisibleText() throws Exception {
    assertEquals("হোয়াটসঅ্যাপে পাঠিয়ে দিয়েছি।", AiAgent.stripReasoningTags("<think>internal steps</think>\nহোয়াটসঅ্যাপে পাঠিয়ে দিয়েছি।"));
    assertEquals("ঠিক আছে", AiAgent.stripReasoningTags("ঠিক আছে<think>cut off"));
    assertEquals("", AiAgent.stripReasoningTags(null));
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
    org.json.JSONArray fullEnum = fullDecls.getJSONObject(0)
      .getJSONObject("parameters").getJSONObject("properties")
      .getJSONObject("action").getJSONArray("enum");
    assertEquals(53, fullEnum.length());
    java.util.Set<String> fullSet = new java.util.HashSet<>();
    for (int i = 0; i < fullEnum.length(); i++) {
      fullSet.add(fullEnum.getString(i));
    }
    assertEquals(fullEnum.length(), fullSet.size());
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
    assertEquals("VJ Voice", LiveVoiceService.PILL_TITLE);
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
    // Gemini Live alternate keys: "question", "choices", text answer "কলকাতা", fenced wrapper {"questions": [...]}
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

  @Test public void semanticMemoryCrawl4AiAndReal3DStudio() {
    // 1. Offline local fallback (math/time/memory, no cloud provider)
    String offlineGst = AiAgent.offlineLocalFallback(null, "1500 টাকার 18% GST কত?");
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
      "<html><body><nav>Skip Nav</nav><script>alert(1)</script><h1>Vishal Jarvis</h1><ul><li>Gemini Brain</li></ul><pre><code>const x = 1;</code></pre></body></html>");
    assertTrue(md.contains("# Vishal Jarvis"));
    assertTrue(md.contains("- Gemini Brain"));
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
    assertTrue("Gemini fallback rotation must be capped", fb.size() <= 3);

    // 3. Gemini chunk parser skips thought parts and extracts real code text cleanly
    org.json.JSONObject geminiChunk = new org.json.JSONObject(
      "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"thinking...\",\"thought\":true},{\"text\":\"<!doctype html>\"}]}}]}");
    assertEquals("<!doctype html>", CodeArchitectEngine.extractGeminiChunkText(geminiChunk));

    // 3. Gemini dynamic model picker
    assertEquals("gemini-3-flash-preview",
      GeminiAccess.pickBestGeminiModel(java.util.Arrays.asList("gemini-1.5-pro", "gemini-3-flash-preview")));
    assertEquals("gemini-2.5-flash-preview-05-20",
      GeminiAccess.pickBestGeminiModel(java.util.Arrays.asList("gemini-2.5-pro-exp", "gemini-2.5-flash-preview-05-20")));
  }

  @Test public void geminiAutoSwitchAndFileAttachmentStaging() {
    // 1. Smart Gemini auto-switch picks from discovered API-key models by task
    java.util.List<String> discovered = java.util.Arrays.asList("gemini-2.5-pro", "gemini-2.5-flash", "gemini-2.5-flash-lite");
    assertEquals("gemini-2.5-pro", GeminiAccess.pickSmartGeminiModel("architect a complex compiler", discovered, true, false, false));
    assertEquals("gemini-2.5-flash", GeminiAccess.pickSmartGeminiModel("hi", discovered, false, false, false));
    assertEquals("gemini-2.5-pro", GeminiAccess.pickSmartGeminiModel("analyze this attached picture and explain", discovered, false, false, true));
    assertEquals("gemini-2.5-flash-lite", GeminiAccess.pickSmartGeminiModel("hi", java.util.Collections.singletonList("gemini-2.5-flash-lite"), false, false, false));

    // 2. Short model labels for top real-time header
    assertEquals("Gemini 2.5 Flash", GeminiAccess.shortModelLabel("gemini-2.5-flash"));
    assertEquals("Gemini 2.5 Pro", GeminiAccess.shortModelLabel("gemini-2.5-pro"));

    // 3. FileAttachment MIME/extension support, size formatting & PDF text extraction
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

    // 3. Compact system prompt fits cleanly within a tight Gemini token budget without mid-sentence truncation
    String compact = MobileTools.compactSystemPrompt("", new org.json.JSONArray());
    assertTrue("Compact prompt must include STRICT ACTION ACCURACY guardrail", compact.contains("STRICT ACTION ACCURACY"));
    assertTrue("Compact prompt should stay <= 3200 chars, got " + compact.length(), compact.length() <= 3200);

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

  @Test public void thinkTagFilterCanvasIntentAndJsonSalvage() throws Exception {
    // Live Code Writer streaming <think> split-tag filter, intent routing & JSON salvage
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

  @Test public void geminiVerifyRejectsNonGeminiKeysWithoutNetwork() throws Exception {
    final int[] calls = { 0 };
    GeminiAccess access = new GeminiAccess(url -> {
      calls[0]++;
      throw new AssertionError("Non-Gemini key must never reach the network: " + url);
    });
    String[] nonGeminiKeys = {
      "sk-proj-1234567890abcdefghijklmnop",
      "sk-or-v1-1234567890abcdefghijklmnop",
      "ghp_1234567890abcdefghijklmnopqrstuv",
      "gsk_1234567890abcdefghijklmnopqrstuv",
      "xai-1234567890abcdefghijklmnopqrstuv"
    };
    for (String bad : nonGeminiKeys) {
      try {
        access.verifyAndDetectModel(bad, "gemini-2.5-flash", c -> {});
        fail("Expected non-Gemini key to be rejected");
      } catch (GeminiAccess.Failure expected) {
        assertEquals("GEMINI_KEY_REQUIRED", expected.code);
        assertTrue(expected.getMessage().contains("Gemini"));
      }
    }
    try {
      access.createLiveToken(nonGeminiKeys[0], c -> {});
      fail("Expected Live token minting to reject a non-Gemini key");
    } catch (GeminiAccess.Failure expected) {
      assertEquals("GEMINI_KEY_REQUIRED", expected.code);
    }
    assertEquals("A non-Gemini key must not be sent anywhere", 0, calls[0]);
    // Transcription with a non-Gemini key is a no-op, not a network call.
    assertEquals("", access.transcribeWavAudio(nonGeminiKeys[0], new byte[100], "bn-IN", c -> {}));
    assertEquals(0, calls[0]);
  }

  @Test public void geminiVerifyAndTranscribeUseGeminiEndpointOnly() throws Exception {
    final java.util.List<String> hitUrls = new java.util.ArrayList<>();
    final java.util.List<java.util.Map<String, String>> seenHeaders = new java.util.ArrayList<>();
    GeminiAccess access = new GeminiAccess(url -> new StubHttpsConnection(url) {
      @Override public int getResponseCode() {
        hitUrls.add(url.toString());
        seenHeaders.add(new java.util.LinkedHashMap<>(reqHeaders));
        return 200;
      }
      @Override public java.io.InputStream getInputStream() {
        String body = url.toString().contains(":generateContent")
          ? "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"আমি ভালো আছি\"}]}}]}"
          : "{\"name\":\"models/gemini-2.5-flash\",\"supportedGenerationMethods\":[\"generateContent\"]}";
        return new java.io.ByteArrayInputStream(body.getBytes(java.nio.charset.StandardCharsets.UTF_8));
      }
    });
    // A stale non-Gemini saved model auto-detects back to the Gemini default.
    GeminiAccess.VerificationResult ver =
      access.verifyAndDetectModel("AIzaSyD1234567890abcdefghijklmnopqrstu", "gpt-4o", c -> {});
    assertEquals(GeminiAccess.PROVIDER_GEMINI, ver.provider);
    assertEquals("Google Gemini", ver.providerLabel());
    assertEquals(GeminiAccess.DEFAULT_GEMINI_MODEL, ver.model);
    assertTrue(ver.autoDetectedModel);
    assertEquals("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash", hitUrls.get(0));
    assertEquals("AIzaSyD1234567890abcdefghijklmnopqrstu", seenHeaders.get(0).get("x-goog-api-key"));

    String transcript = access.transcribeWavAudio(
      "AIzaSyD1234567890abcdefghijklmnopqrstu", new byte[100], "bn-IN", c -> {});
    assertEquals("আমি ভালো আছি", transcript);
    assertTrue(hitUrls.get(1).startsWith("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"));
    assertEquals("AIzaSyD1234567890abcdefghijklmnopqrstu", seenHeaders.get(1).get("x-goog-api-key"));
  }

  @Test public void geminiFailureWordingAndQuota() throws Exception {
    // insufficient_quota is distinct from a transient 429 rate limit.
    GeminiAccess.Failure quota = GeminiAccess.failure(429,
      "{\"error\":{\"message\":\"You exceeded your current quota\",\"code\":\"insufficient_quota\"}}");
    assertEquals("INSUFFICIENT_QUOTA", quota.code);
    assertTrue(quota.getMessage().contains("Gemini"));
    GeminiAccess.Failure rate = GeminiAccess.failure(429,
      "{\"error\":{\"message\":\"Rate limit reached\",\"code\":\"RESOURCE_EXHAUSTED\"}}");
    assertEquals("QUOTA_EXCEEDED", rate.code);
    GeminiAccess.Failure invalid = GeminiAccess.failure(400,
      "{\"error\":{\"message\":\"API key not valid. Please pass a valid API key.\",\"status\":\"INVALID_ARGUMENT\"}}");
    assertEquals("API_KEY_INVALID", invalid.code);
    assertTrue(invalid.getMessage().contains("Google AI Studio"));
  }

  @Test public void geminiOnlyMigrationNormalization() {
    // Saved model names normalize to Gemini; anything else becomes the default.
    assertEquals("gemini-2.5-pro", JarvisPrefs.normalizeModelName("gemini-2.5-pro"));
    assertEquals("gemini-2.5-flash", JarvisPrefs.normalizeModelName("models/gemini-2.5-flash"));
    assertEquals(GeminiAccess.DEFAULT_GEMINI_MODEL, JarvisPrefs.normalizeModelName("gpt-4o"));
    assertEquals(GeminiAccess.DEFAULT_GEMINI_MODEL, JarvisPrefs.normalizeModelName("anthropic/claude-sonnet-4"));
    assertEquals(GeminiAccess.DEFAULT_GEMINI_MODEL, JarvisPrefs.normalizeModelName("gemini-3.5-flash"));
    assertEquals(GeminiAccess.DEFAULT_GEMINI_MODEL, JarvisPrefs.normalizeModelName(""));
    assertEquals(GeminiAccess.DEFAULT_GEMINI_MODEL, JarvisPrefs.normalizeModelName(null));

    // Migration deletes exactly the obsolete multi-provider prefs and
    // never notes/reminders/wake/Gemini settings.
    assertTrue(JarvisPrefs.isObsoletePrefKey("pro.activeSlot"));
    assertTrue(JarvisPrefs.isObsoletePrefKey("pro.dualBrainModel"));
    assertTrue(JarvisPrefs.isObsoletePrefKey("pro.githubDiscoveredModels"));
    assertTrue(JarvisPrefs.isObsoletePrefKey("pro.openrouterModel"));
    assertTrue(JarvisPrefs.isObsoletePrefKey("pro.omniEndpoint"));
    assertFalse(JarvisPrefs.isObsoletePrefKey("pro.notes"));
    assertFalse(JarvisPrefs.isObsoletePrefKey("pro.reminders"));
    assertFalse(JarvisPrefs.isObsoletePrefKey(JarvisPrefs.LANGUAGE));
    assertFalse(JarvisPrefs.isObsoletePrefKey(JarvisPrefs.GEMINI_DISCOVERED_MODELS));
    assertFalse(JarvisPrefs.isObsoletePrefKey(JarvisPrefs.FALLBACK_MODEL));
    assertFalse(JarvisPrefs.obsoletePrefKeys().contains("model"));
    assertFalse(JarvisPrefs.obsoletePrefKeys().contains("provider"));

    assertEquals(GeminiAccess.PROVIDER_GEMINI, JarvisPrefs.activeSlot(null));
  }

}
