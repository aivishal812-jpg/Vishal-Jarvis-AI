package com.myraa.mobile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LiveChimeTest {
  @Test public void twoNoteChimeShape() {
    short[] pcm = LiveChime.synthesize();
    assertEquals((int) (LiveChime.SAMPLE_RATE * LiveChime.DURATION_SECONDS), pcm.length);

    int peak = 0;
    for (short s : pcm) peak = Math.max(peak, Math.abs((int) s));
    // Moderate volume: clearly audible, well below full scale.
    assertTrue(peak > Short.MAX_VALUE / 4);
    assertTrue(peak < (int) (Short.MAX_VALUE * 0.65));

    // First note sounds immediately; second note adds energy after 0.14s;
    // tail decays toward silence by the end.
    assertTrue(rms(pcm, 0.02, 0.12) > 1000);
    assertTrue(rms(pcm, 0.16, 0.30) > 1000);
    assertTrue(rms(pcm, 1.05, 1.19) < rms(pcm, 0.16, 0.30) / 4);
  }

  private static double rms(short[] pcm, double fromSec, double toSec) {
    int from = (int) (fromSec * LiveChime.SAMPLE_RATE);
    int to = Math.min(pcm.length, (int) (toSec * LiveChime.SAMPLE_RATE));
    double sum = 0;
    for (int i = from; i < to; i++) sum += (double) pcm[i] * pcm[i];
    return Math.sqrt(sum / Math.max(1, to - from));
  }
}
