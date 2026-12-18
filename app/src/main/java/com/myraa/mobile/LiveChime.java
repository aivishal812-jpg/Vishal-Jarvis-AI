package com.myraa.mobile;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.util.Log;

/**
 * ChatGPT-style smooth two-note chime played once when a Live voice session
 * starts and once when the user hangs up (same sound both times).
 *
 * Synthesized natively with AudioTrack (no bundled asset) so it also plays
 * when hangup comes from the HyperIsland / call notification while the app
 * is backgrounded. Exact approved sound: soft notes at 659.25 Hz (t=0) and
 * 987.77 Hz (t=0.14s), harmonics 1x/2x/3x with fast-decaying overtones,
 * 8 ms soft attack, ~1.2 s tail.
 */
final class LiveChime {
  static final int SAMPLE_RATE = 44100;
  static final double DURATION_SECONDS = 1.2;
  private static final double[] NOTE_FREQS = {659.25, 987.77};
  private static final double[] NOTE_STARTS = {0.0, 0.14};
  private static final double[] HARMONIC_MULT = {1.0, 2.0, 3.0};
  private static final double[] HARMONIC_AMP = {1.0, 0.25, 0.08};
  private static final double[] HARMONIC_DECAY = {5.0, 8.0, 12.0};
  private static final double PEAK = 0.8; // clearly audible, below full scale

  private LiveChime() { }

  /** Pure synthesis, unit-testable without Android audio. */
  static short[] synthesize() {
    int frames = (int) (SAMPLE_RATE * DURATION_SECONDS);
    double[] mix = new double[frames];
    for (int n = 0; n < NOTE_FREQS.length; n++) {
      int start = (int) (NOTE_STARTS[n] * SAMPLE_RATE);
      for (int i = start; i < frames; i++) {
        double t = (i - start) / (double) SAMPLE_RATE;
        double attack = Math.min(1.0, t / 0.008);
        double sample = 0.0;
        for (int h = 0; h < HARMONIC_MULT.length; h++) {
          sample += HARMONIC_AMP[h]
            * Math.sin(2.0 * Math.PI * NOTE_FREQS[n] * HARMONIC_MULT[h] * t)
            * Math.exp(-HARMONIC_DECAY[h] * t);
        }
        mix[i] += 0.9 * attack * sample;
      }
    }
    double peak = 0.0;
    for (double v : mix) peak = Math.max(peak, Math.abs(v));
    double scale = peak > 0 ? PEAK / peak : 0.0;
    short[] pcm = new short[frames];
    for (int i = 0; i < frames; i++) {
      double v = Math.max(-1.0, Math.min(1.0, mix[i] * scale));
      pcm[i] = (short) Math.round(v * Short.MAX_VALUE);
    }
    return pcm;
  }

  private static volatile long lastStartPlayedAtMs;
  private static volatile long lastEndPlayedAtMs;
  private static volatile long playingUntilMs;

  /**
   * Milliseconds of chime still to play (0 when silent). The start chime was
   * being cut short because, moments after it began, the Telecom call was
   * placed and native capture switched the phone to MODE_IN_COMMUNICATION +
   * transient audio focus, which ducks/reroutes the media stream the chime
   * plays on. Callers that switch audio mode/routing wait this long first.
   */
  static long millisRemaining() {
    return Math.max(0L, playingUntilMs - System.currentTimeMillis());
  }

  /** Start chime with dedupe: bridge provision + service fresh-session both call. */
  static void playStart(Context context) {
    long now = System.currentTimeMillis();
    if (now - lastStartPlayedAtMs < 2500) return;
    lastStartPlayedAtMs = now;
    play(context);
  }

  /**
   * Hangup chime with dedupe: island hangup (service end) and the JS
   * stop-live path can both fire for the same hangup within milliseconds;
   * only the first sounds.
   */
  static void playEnd(Context context) {
    long now = System.currentTimeMillis();
    if (now - lastEndPlayedAtMs < 1500) return;
    lastEndPlayedAtMs = now;
    play(context);
  }

  /** Fire-and-forget playback on a short-lived thread; never throws. */
  static void play(Context context) {
    if (context == null) return;
    final Context app = context.getApplicationContext();
    // BeepMuter mutes music/system/notification around recognizer start/stop,
    // which is exactly when this chime plays; exempt it or it is silent.
    BeepMuter.exemptForChime(app);
    playingUntilMs = System.currentTimeMillis() + (long) (DURATION_SECONDS * 1000) + 150;
    Log.i("JarvisLiveChime", "playing two-note chime");
    new Thread(() -> {
      AudioTrack track = null;
      try {
        short[] pcm = synthesize();
        int minBuffer = AudioTrack.getMinBufferSize(
          SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        track = new AudioTrack.Builder()
          .setAudioAttributes(new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build())
          .setAudioFormat(new AudioFormat.Builder()
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .build())
          .setBufferSizeInBytes(Math.max(minBuffer, pcm.length * 2))
          .setTransferMode(AudioTrack.MODE_STATIC)
          .build();
        track.write(pcm, 0, pcm.length);
        track.play();
        Thread.sleep((long) (DURATION_SECONDS * 1000) + 150);
      } catch (RuntimeException | InterruptedException ignored) {
        // Chime is cosmetic: a playback failure must never break the call.
      } finally {
        if (track != null) {
          try { track.stop(); } catch (RuntimeException ignored) { }
          track.release();
        }
      }
    }, "jarvis-live-chime").start();
  }
}
