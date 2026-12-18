package com.myraa.mobile;

/**
 * Real-time speech enhancement for 16 kHz mono PCM.
 * Adaptive Wiener spectral subtraction, high-pass, AGC, and VAD.
 * Strength follows measured noise so quiet rooms stay natural and
 * traffic / wind / crowd noise is suppressed without a second pass
 * that would hollow out the voice.
 */
public final class SpeechEnhancer {
  public static final int SAMPLE_RATE = 16000;
  public static final int HOP = 160;          // 10 ms legacy constant
  private static final int STFT_HOP = 128;    // 8 ms exact 75% COLA overlap (FFT / STFT_HOP = 4)
  private static final float COLA_NORM = 2f / 3f; // exact inverse of sum(hann^2) = 1.5 for 75% overlap
  public static final int FFT = 512;          // 32 ms analysis window
  public static final int FRAME = HOP * 2;    // 20 ms public I/O (320 samples)

  private final float[] hann = new float[FFT];
  private final float[] inFifo = new float[FFT];
  private final float[] outFifo = new float[FFT];
  private final float[] outQueue = new float[1024];
  private final float[] re = new float[FFT];
  private final float[] im = new float[FFT];
  private final float[] windowed = new float[FFT];
  private final float[] noisePsd = new float[FFT / 2 + 1];
  private final float[] smoothPsd = new float[FFT / 2 + 1];
  private final float[] lastGain = new float[FFT / 2 + 1];
  private final float[] prevHigh = new float[2];
  private int fifoFill;
  private int outQueueLen = STFT_HOP; // 8 ms lookahead keeps every 320-sample frame continuous
  private int processedHops;
  private boolean calibrated;
  private float noiseRms = 0.02f;
  private float speechRms = 0.08f;
  private float agcGain = 1f;
  private float prevFrameGain = 1f;
  private float envelope = 0.08f;
  private int speechHold;
  private int noiseHold;
  private boolean speaking;
  private float nsStrength = 1f;
  private boolean lightMode;
  private int clipCount;
  private int sampleCount;
  private float peak;
  private float lastRms;
  private float dc;
  private float speechBandSnr = 1f;
  private boolean outdoorBoost;
  private static final float TARGET_RMS = 0.13f;
  private static final float GMIN_STRONG = 0.09f;
  private static final float GMIN_LIGHT = 0.22f;

  public SpeechEnhancer() {
    for (int i = 0; i < FFT; i++) {
      // Periodic Hann window satisfies exact Constant Overlap-Add (COLA) at 75% overlap.
      hann[i] = 0.5f * (1f - (float) Math.cos(2.0 * Math.PI * i / FFT));
    }
    for (int i = 0; i < lastGain.length; i++) lastGain[i] = 1f;
  }

  /** Resets stateful DSP buffers and adaptive estimates for a fresh capture session. */
  public void reset() {
    java.util.Arrays.fill(inFifo, 0f);
    java.util.Arrays.fill(outFifo, 0f);
    java.util.Arrays.fill(outQueue, 0f);
    java.util.Arrays.fill(noisePsd, 0f);
    java.util.Arrays.fill(smoothPsd, 0f);
    java.util.Arrays.fill(lastGain, 1f);
    prevHigh[0] = 0f;
    prevHigh[1] = 0f;
    fifoFill = 0;
    outQueueLen = STFT_HOP;
    processedHops = 0;
    calibrated = false;
    noiseRms = 0.02f;
    speechRms = 0.08f;
    agcGain = 1f;
    envelope = 0.08f;
    speechHold = 0;
    noiseHold = 0;
    speaking = false;
    nsStrength = 1f;
    clipCount = 0;
    sampleCount = 0;
    peak = 0f;
    lastRms = 0f;
    dc = 0f;
    speechBandSnr = 1f;
    outdoorBoost = false;
  }

  /** Light software NS when the device already runs a hardware suppressor. */
  public void setLightMode(boolean light) { this.lightMode = light; }

  public boolean isCalibrated() { return calibrated; }
  public boolean isSpeaking() { return speaking; }
  public boolean isOutdoorBoost() { return outdoorBoost; }
  public float noiseFloorDb() { return db(noiseRms); }
  public float inputRmsDb() { return db(lastRms); }
  public float peak() { return peak; }
  public boolean clipping() { return sampleCount > 0 && clipCount * 100 > sampleCount; }
  public float nsStrength() { return nsStrength; }
  public int latencyMs() { return 1000 * STFT_HOP / SAMPLE_RATE + 20; }

  public void resetDiagnosticsWindow() { clipCount = 0; sampleCount = 0; peak = 0; }

  /**
   * Process one 20 ms (320 sample) little-endian PCM16 frame in place.
   * Returns true when the frame is classified as speech or hangover.
   */
  public boolean process(byte[] pcm, int offset, int length) {
    int samples = length / 2;
    float[] input = new float[samples];
    float energy = 0;
    for (int i = 0; i < samples; i++) {
      int lo = pcm[offset + i * 2] & 0xff;
      int hi = pcm[offset + i * 2 + 1];
      float x = (short) ((hi << 8) | lo) / 32768f;
      dc = dc * 0.995f + x * 0.005f;
      x -= dc;
      x = highPass(x);
      input[i] = x;
      energy += x * x;
      float ax = Math.abs(x);
      if (ax > peak) peak = ax;
      if (ax > 0.98f) clipCount++;
      sampleCount++;
    }
    lastRms = (float) Math.sqrt(energy / Math.max(1, samples));
    boolean vad = observeVad(input, lastRms);

    int cursor = 0;
    while (cursor < samples) {
      int take = Math.min(STFT_HOP - fifoFill, samples - cursor);
      System.arraycopy(input, cursor, inFifo, FFT - STFT_HOP + fifoFill, take);
      fifoFill += take;
      cursor += take;
      if (fifoFill < STFT_HOP) break;
      float[] hop = enhanceHop(vad);
      fifoFill = 0;
      System.arraycopy(inFifo, STFT_HOP, inFifo, 0, FFT - STFT_HOP);
      if (outQueueLen + STFT_HOP <= outQueue.length) {
        System.arraycopy(hop, 0, outQueue, outQueueLen, STFT_HOP);
        outQueueLen += STFT_HOP;
      }
    }
    float[] output = new float[samples];
    int available = Math.min(samples, outQueueLen);
    if (available > 0) {
      System.arraycopy(outQueue, 0, output, 0, available);
      int rem = outQueueLen - available;
      if (rem > 0) System.arraycopy(outQueue, available, outQueue, 0, rem);
      outQueueLen = rem;
    }
    if (available < samples) {
      for (int i = available; i < samples; i++) output[i] = input[i];
    }
    applyAgc(output, vad);
    for (int i = 0; i < samples; i++) {
      float y = output[i];
      // Soft knee instead of hard clipping (hard clip = crackle sent to Gemini).
      float ay = Math.abs(y);
      if (ay > 0.8f) y = Math.signum(y) * (0.8f + 0.17f * (float) Math.tanh((ay - 0.8f) / 0.17f));
      int v = Math.round(y * 32767f);
      pcm[offset + i * 2] = (byte) (v & 0xff);
      pcm[offset + i * 2 + 1] = (byte) ((v >> 8) & 0xff);
    }
    return speaking;
  }

  public void calibrateNoise(byte[] pcm, int offset, int length) {
    boolean previous = lightMode;
    lightMode = false;
    process(pcm, offset, length);
    lightMode = previous;
    if (lastRms > 1e-5f) noiseRms = 0.8f * noiseRms + 0.2f * lastRms;
    adaptStrength();
    processedHops++;
    if (processedHops >= 20) calibrated = true; // ~400 ms
  }

  private float highPass(float x) {
    // Cascaded 2-stage high-pass at ~120 Hz to aggressively strip outdoor wind & traffic rumble while keeping vowels full.
    float cutoff = 0.047f;
    prevHigh[0] += cutoff * (x - prevHigh[0]);
    float stage1 = x - prevHigh[0];
    prevHigh[1] += cutoff * (stage1 - prevHigh[1]);
    return stage1 - prevHigh[1];
  }

  private boolean observeVad(float[] input, float rms) {
    int zc = 0;
    for (int i = 1; i < input.length; i++) {
      if ((input[i] >= 0) != (input[i - 1] >= 0)) zc++;
    }
    float zcr = zc / (float) input.length;
    outdoorBoost = noiseRms > 0.018f;
    // Realistic auto-adaptive threshold: never locks out speech in noisy streets/wind.
    float mult = outdoorBoost ? 1.85f : (2.15f + 0.45f * nsStrength);
    float adaptive = Math.max(0.007f, Math.min(0.16f, noiseRms * mult));
    boolean energyHit = rms >= adaptive && zcr > 0.012f && zcr < 0.42f;
    boolean spectralHit = speechBandSnr >= (outdoorBoost ? 2.0f : 2.5f)
      && rms >= Math.max(0.006f, noiseRms * 1.32f)
      && zcr > 0.015f && zcr < 0.45f;
    boolean band = energyHit || spectralHit;
    if (!calibrated) {
      if (rms > 1e-5f) noiseRms = 0.8f * noiseRms + 0.2f * rms;
      adaptStrength();
      noiseHold++;
      if (noiseHold >= 20) calibrated = true;
      speaking = false;
      return false;
    }
    if (band) {
      speechHold = outdoorBoost ? 22 : 18; // 440 ms outdoor hangover keeps words intact between noisy breaths
      speechRms = 0.9f * speechRms + 0.1f * rms;
      speaking = true;
      return true;
    }
    if (speechHold > 0) {
      speechHold--;
      speaking = true;
      return true;
    }
    speaking = false;
    // Drop noise floor faster when entering a quiet room; rise slowly outdoors so voices don't inflate the floor.
    float alpha = rms < noiseRms ? 0.08f : 0.03f;
    noiseRms = (1f - alpha) * noiseRms + alpha * rms;
    adaptStrength();
    return false;
  }

  private void adaptStrength() {
    float snr = speechRms / Math.max(1e-5f, noiseRms);
    if (outdoorBoost || snr < 2.5f) nsStrength = 1.32f;
    else if (snr < 6f) nsStrength = 1.02f;
    else nsStrength = 0.68f;
    if (lightMode) nsStrength *= outdoorBoost ? 0.65f : 0.45f;
  }

  private float[] enhanceHop(boolean vad) {
    for (int i = 0; i < FFT; i++) {
      windowed[i] = inFifo[i] * hann[i];
      re[i] = windowed[i];
      im[i] = 0;
    }
    fft(re, im, false);
    int bins = FFT / 2 + 1;
    float gmin = lightMode ? GMIN_LIGHT : GMIN_STRONG;
    float oversub = lightMode ? (outdoorBoost ? 0.9f : 0.7f) * nsStrength : 1.18f * nsStrength;
    float bandSignal = 0f;
    float bandNoise = 0f;
    for (int k = 0; k < bins; k++) {
      float psd = re[k] * re[k] + im[k] * im[k];
      smoothPsd[k] = 0.7f * smoothPsd[k] + 0.3f * psd;
      if (!vad || !calibrated) {
        noisePsd[k] = Math.max(1e-12f, 0.92f * noisePsd[k] + 0.08f * smoothPsd[k]);
      }
      float hz = k * (SAMPLE_RATE / (float) FFT);
      if (hz >= 300 && hz <= 3400) {
        bandSignal += smoothPsd[k];
        bandNoise += noisePsd[k];
      }
      float extra = 1f;
      if (hz < 130) extra = 3.8f;           // outdoor wind / rumble
      else if (hz < 280) extra = 1.65f;     // traffic engine body
      else if (hz > 6500) extra = 1.75f;    // hiss / tire noise
      float n = noisePsd[k] * oversub * extra;
      float postSnr = Math.max(0f, smoothPsd[k] / Math.max(1e-12f, n) - 1f);
      float wiener = postSnr / (postSnr + 1f);
      if (hz >= 300 && hz <= 3400) {
        wiener = Math.max(wiener, outdoorBoost ? 0.38f : 0.35f);   // preserve human vocal formants outdoors
      }
      float gain = Math.max(gmin, wiener);
      gain = 0.55f * lastGain[k] + 0.45f * gain;
      lastGain[k] = gain;
      re[k] *= gain;
      im[k] *= gain;
      if (k > 0 && k < FFT - k) {
        re[FFT - k] *= gain;
        im[FFT - k] *= gain;
      }
    }
    if (bandNoise > 1e-10f) {
      float instSnr = bandSignal / bandNoise;
      speechBandSnr = 0.65f * speechBandSnr + 0.35f * Math.min(20f, instSnr);
    }
    fft(re, im, true);
    float[] hop = new float[STFT_HOP];
    for (int i = 0; i < FFT; i++) {
      outFifo[i] += re[i] * hann[i];
    }
    for (int i = 0; i < STFT_HOP; i++) {
      hop[i] = outFifo[i] * COLA_NORM;
    }
    System.arraycopy(outFifo, STFT_HOP, outFifo, 0, FFT - STFT_HOP);
    for (int i = FFT - STFT_HOP; i < FFT; i++) outFifo[i] = 0;
    return hop;
  }

  private void applyAgc(float[] output, boolean vad) {
    float energy = 0;
    for (int i = 0; i < output.length; i++) energy += output[i] * output[i];
    float rms = (float) Math.sqrt(energy / Math.max(1, output.length));
    if (vad && rms > 0.004f) {
      envelope = 0.88f * envelope + 0.12f * rms;
      float target = lightMode ? TARGET_RMS * 0.9f : (outdoorBoost ? TARGET_RMS * 1.1f : TARGET_RMS);
      float desired = envelope > 1e-4f ? target / envelope : 1f;
      if (desired > 2.2f) desired = 2.2f;
      if (desired < 0.45f) desired = 0.45f;
      agcGain += 0.08f * (desired - agcGain);
    } else {
      // Never pump gain up during silence/room noise — gently return toward unity and soften background floor.
      agcGain += 0.03f * (1f - agcGain);
    }
    float frameGain = (!vad && calibrated && !speaking) ? Math.min(agcGain, 1f) * 0.45f : agcGain;
    // Ramp gain across the frame: step changes every 20 ms are zipper noise.
    for (int i = 0; i < output.length; i++) {
      float t = output.length <= 1 ? 1f : i / (float) (output.length - 1);
      output[i] *= prevFrameGain + (frameGain - prevFrameGain) * t;
    }
    prevFrameGain = frameGain;
  }

  static void fft(float[] re, float[] im, boolean inverse) {
    int n = re.length;
    if (inverse) {
      for (int i = 0; i < n; i++) im[i] = -im[i];
    }
    int j = 0;
    for (int i = 1; i < n; i++) {
      int bit = n >> 1;
      for (; (j & bit) != 0; bit >>= 1) j &= ~bit;
      j |= bit;
      if (i < j) {
        float tr = re[i]; re[i] = re[j]; re[j] = tr;
        float ti = im[i]; im[i] = im[j]; im[j] = ti;
      }
    }
    for (int len = 2; len <= n; len <<= 1) {
      float ang = (float) (-2 * Math.PI / len);
      float wlenRe = (float) Math.cos(ang);
      float wlenIm = (float) Math.sin(ang);
      for (int i = 0; i < n; i += len) {
        float wRe = 1f, wIm = 0f;
        int half = len >> 1;
        for (int k = 0; k < half; k++) {
          int u = i + k, v = u + half;
          float tRe = wRe * re[v] - wIm * im[v];
          float tIm = wRe * im[v] + wIm * re[v];
          re[v] = re[u] - tRe;
          im[v] = im[u] - tIm;
          re[u] += tRe;
          im[u] += tIm;
          float nRe = wRe * wlenRe - wIm * wlenIm;
          wIm = wRe * wlenIm + wIm * wlenRe;
          wRe = nRe;
        }
      }
    }
    if (inverse) {
      float s = 1f / n;
      for (int i = 0; i < n; i++) {
        re[i] *= s;
        im[i] = -im[i] * s;
      }
    }
  }

  private static float db(float rms) {
    if (rms < 1e-8f) return -100f;
    return (float) (20.0 * Math.log10(rms));
  }
}
