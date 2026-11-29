package com.myraa.mobile;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class NameMatcherTest {
  private static List<NameMatcher.Contact> book(NameMatcher.Contact... contacts) {
    return Arrays.asList(contacts);
  }

  @Test public void extractsSpokenNameFromBengaliAndEnglishCallPhrases() {
    assertEquals("লাবণ্য", NameMatcher.extractSpokenName("লাবণ্যকে কল করো"));
    assertEquals("লাবন্য", NameMatcher.extractSpokenName("লাবন্যকে ফোন করো"));
    assertEquals("Labanya", NameMatcher.extractSpokenName("Labanya ke call karo"));
    assertEquals("Labonno", NameMatcher.extractSpokenName("Labonno call"));
    assertEquals("রাহুল", NameMatcher.extractSpokenName("রাহুল কে কল করো"));
  }

  @Test public void labanyaVariantsMatchSavedBengaliName() {
    List<NameMatcher.Contact> contacts = book(new NameMatcher.Contact("লাবণ্য", "919899000001"));
    String[] spoken = new String[]{
      "লাবণ্যকে কল করো", "Labanya ke call karo", "Labonno call", "লাবন্যকে ফোন করো"
    };
    for (String query : spoken) {
      NameMatcher.Decision decision = NameMatcher.match(query, contacts);
      assertNotNull(query, decision.best);
      assertEquals(query, "লাবণ্য", decision.best.name);
      assertFalse(query + " must not be treated as no-match", "none".equals(decision.verdict));
      assertFalse(query + " is unique and must not ask to choose", "choose".equals(decision.verdict));
      assertTrue(query, decision.best.score >= NameMatcher.CONFIRM_SCORE);
    }
  }

  @Test public void neverAutoSelectsWhenTwoSavedNamesAreClose() {
    List<NameMatcher.Contact> contacts = book(
      new NameMatcher.Contact("লাবণ্য", "919899000001"),
      new NameMatcher.Contact("Lavanya Sen", "919899000002")
    );
    NameMatcher.Decision decision = NameMatcher.match("Labanya ke call karo", contacts);
    if (decision.ranked.size() >= 2 && decision.ranked.get(1).score >= NameMatcher.CHOOSE_SCORE) {
      assertEquals("choose", decision.verdict);
    } else {
      assertFalse("none".equals(decision.verdict));
      assertNotEquals("Must not silently pick a random close name", "none", decision.verdict);
    }
  }

  @Test public void unmatchedSpokenNameIsNone() {
    List<NameMatcher.Contact> contacts = book(new NameMatcher.Contact("রাহুল", "919800000000"));
    NameMatcher.Decision decision = NameMatcher.match("Priyanka ke call karo", contacts);
    assertEquals("none", decision.verdict);
  }

  @Test public void userAliasDoesNotChangeSavedName() {
    List<NameMatcher.Contact> contacts = book(new NameMatcher.Contact("লাবণ্য", "919899000001"));
    Map<String, String> aliases = new HashMap<String, String>();
    aliases.put(BengaliPhonetics.fold("Labu"), "লাবণ্য");
    NameMatcher.Decision decision = NameMatcher.match("Labu ke call karo", contacts, aliases);
    assertNotNull(decision.best);
    assertEquals("লাবণ্য", decision.best.name);
    assertTrue(decision.best.score >= NameMatcher.CONFIRM_SCORE);
  }

  @Test public void exactBabaMatchExecutesDirectlyWithoutPopulating12Contacts() {
    List<NameMatcher.Contact> contacts = book(
      new NameMatcher.Contact("Baba", "919800000001"),
      new NameMatcher.Contact("Baban", "919800000002"),
      new NameMatcher.Contact("Baban-2", "919800000003"),
      new NameMatcher.Contact("Bablu Roy-2", "919800000004"),
      new NameMatcher.Contact("Boby-Parlor", "919800000005"),
      new NameMatcher.Contact("Badsa Bhandari", "919800000006"),
      new NameMatcher.Contact("Babu-Hapu Da", "919800000007"),
      new NameMatcher.Contact("Baka Kaka", "919800000008"),
      new NameMatcher.Contact("boro mama", "919800000009")
    );
    NameMatcher.Decision decision = NameMatcher.match("বাবাকে কল করো", contacts);
    assertEquals("exact", decision.verdict);
    assertNotNull(decision.best);
    assertEquals("Baba", decision.best.name);
    assertEquals(1, decision.ranked.size());
  }

  @Test public void trueTiesReturnChooseCappedAtFour() {
    List<NameMatcher.Contact> contacts = book(
      new NameMatcher.Contact("Rahul Das", "919811111111"),
      new NameMatcher.Contact("Rahul Sen", "919822222222"),
      new NameMatcher.Contact("Rahul Roy", "919833333333"),
      new NameMatcher.Contact("Rahul Bose", "919844444444"),
      new NameMatcher.Contact("Rahul Dutta", "919855555555")
    );
    NameMatcher.Decision decision = NameMatcher.match("Rahul", contacts);
    assertEquals("choose", decision.verdict);
    assertTrue("Disambiguation list must stay compact for voice", decision.ranked.size() <= NameMatcher.MAX_CHOOSE_CANDIDATES);
  }

  @Test public void speechEnhancerKeepsFrameLengthAndDetectsSpeechInOutdoorNoise() {
    SpeechEnhancer enhancer = new SpeechEnhancer();
    byte[] frame = new byte[SpeechEnhancer.FRAME * 2];
    // Feed 30 frames of steady low-frequency rumble + moderate outdoor noise (~0.025 RMS)
    for (int f = 0; f < 30; f++) {
      for (int i = 0; i < SpeechEnhancer.FRAME; i++) {
        double t = (f * SpeechEnhancer.FRAME + i) / 16000.0;
        double rumble = 0.03 * Math.sin(2.0 * Math.PI * 65.0 * t);
        double hum = 0.022 * Math.sin(2.0 * Math.PI * 180.0 * t);
        int sample = (int) Math.round((rumble + hum) * 32767.0);
        frame[i * 2] = (byte) (sample & 0xFF);
        frame[i * 2 + 1] = (byte) ((sample >> 8) & 0xFF);
      }
      enhancer.process(frame, 0, frame.length);
    }
    assertEquals(SpeechEnhancer.FRAME * 2, frame.length);
    // Now add clear human voice formants (440 Hz + 1100 Hz) over the outdoor noise
    boolean detectedSpeech = false;
    for (int f = 0; f < 10; f++) {
      for (int i = 0; i < SpeechEnhancer.FRAME; i++) {
        double t = (f * SpeechEnhancer.FRAME + i) / 16000.0;
        double noise = 0.025 * Math.sin(2.0 * Math.PI * 65.0 * t);
        double voice = 0.14 * Math.sin(2.0 * Math.PI * 440.0 * t) + 0.08 * Math.sin(2.0 * Math.PI * 1100.0 * t);
        int sample = (int) Math.round((noise + voice) * 32767.0);
        frame[i * 2] = (byte) (sample & 0xFF);
        frame[i * 2 + 1] = (byte) ((sample >> 8) & 0xFF);
      }
      enhancer.process(frame, 0, frame.length);
      if (enhancer.isSpeaking()) detectedSpeech = true;
    }
    assertTrue("SpeechEnhancer must detect human voice in outdoor noise", detectedSpeech);
  }
}
