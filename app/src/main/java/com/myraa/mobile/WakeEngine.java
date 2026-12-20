package com.myraa.mobile;
import android.content.Context;
import android.media.*;
import ai.onnxruntime.*;
import java.io.*;
import java.net.*;
import java.nio.FloatBuffer;
import java.security.MessageDigest;
import java.util.*;
/** On-device keyword spotting (openWakeWord "hey_jarvis", CC BY-NC-SA 4.0
 *  pre-trained model; code Apache-2.0). Models download on first use from the
 *  official GitHub release (jsDelivr mirror as fallback) and are SHA-256
 *  verified. Continuous AudioRecord at 16kHz: no recognizer restart loop,
 *  therefore no mic beeps.
 *
 *  v2.9.1 robustness (user: notification said listening, never woke):
 *  - AudioRecord state is validated; read() error codes surface as errors
 *    instead of looping forever on a dead recorder.
 *  - Partial reads are accumulated to exactly 1280 samples (a short read
 *    previously indexed chunk[read-480] and could kill the thread).
 *  - All-zero audio (HyperOS/Android silencing a background mic) is detected
 *    and the capture source cycles VOICE_RECOGNITION -> MIC -> UNPROCESSED.
 *  - Slow AGC normalises far/quiet speech. Numeric check (3 Piper voices,
 *    gain 1.0..0.01, added noise): max score 0.997-0.999 with and without
 *    AGC; other speech 0.000; noise-only <=0.179. Threshold 0.40. */
public final class WakeEngine {
  public interface Listener { void onWake(float score); void onError(String msg); }
  private static final String[] BASES={
    "https://github.com/dscripka/openWakeWord/releases/download/v0.5.1/",
    "https://cdn.jsdelivr.net/gh/dscripka/openWakeWord@v0.5.1/openwakeword/resources/models/"};
  private static final String[][] MODELS={
    {"melspectrogram.onnx","ba2b0e0f8b7b875369a2c89cb13360ff53bac436f2895cced9f479fa65eb176f"},
    {"embedding_model.onnx","70d164290c1d095d1d4ee149bc5e00543250a7316b59f31d056cff7bd3075c1f"},
    {"hey_jarvis_v0.1.onnx","94a13cfe60075b132f6a472e7e462e8123ee70861bc3fb58434a73712ee0d2cb"}};
  public static final float THRESHOLD=0.40f;
  /** Diagnostics for Settings / Wake Test screen. */
  public static volatile String diagModel="not started";
  public static volatile float diagScore=-1f;
  public static volatile float diagMaxScore=0f;
  public static volatile long diagMaxScoreAt=0;
  public static volatile double diagRms=0;
  public static volatile long diagScoreAt=0;
  public static volatile long diagAudioAt=0;
  public static volatile String diagSource="-";
  public static volatile int diagDownloadPct=-1;
  public static volatile long diagWakeAt=0;
  public static volatile int diagSessionId=0;
  public static void resetMaxScore(){ diagMaxScore=0f; diagMaxScoreAt=System.currentTimeMillis(); }
  private final Context ctx; private final Listener listener;
  private volatile boolean running; private Thread thread; private AudioRecord recorder;
  public WakeEngine(Context c,Listener l){ctx=c.getApplicationContext();listener=l;}
  public static boolean modelsReady(Context c){
    File dir=new File(c.getFilesDir(),"wake");
    for(String[] m:MODELS){ File f=new File(dir,m[0]); if(!f.exists()||f.length()<100000) return false; }
    return true;
  }
  /** Force re-download (Wake Test screen repair button). */
  public static void deleteModels(Context c){
    File dir=new File(c.getFilesDir(),"wake");
    for(String[] m:MODELS){ new File(dir,m[0]).delete(); new File(dir,m[0]+".tmp").delete(); }
    diagModel="models deleted, will re-download";
  }
  public void start(){
    if(running) return; running=true;
    thread=new Thread(this::run,"vj-wake-engine"); thread.setDaemon(true); thread.start();
  }
  public void stop(){
    running=false;
    try{ if(recorder!=null){recorder.stop();recorder.release();recorder=null;} }catch(RuntimeException ignored){}
    if(thread!=null) thread.interrupt();
  }
  private File ensureModels() throws Exception{
    File dir=new File(ctx.getFilesDir(),"wake"); if(!dir.exists()) dir.mkdirs();
    for(String[] m:MODELS){
      File f=new File(dir,m[0]);
      if(f.exists()&&sha256(f).equals(m[1])) continue;
      File tmp=new File(dir,m[0]+".tmp");
      IOException last=null;
      // 3 attempts on the official release, then 2 on the mirror.
      for(int attempt=0;attempt<5&&running;attempt++){
        String base=BASES[attempt<3?0:1];
        diagModel="downloading "+m[0]+" (try "+(attempt+1)+"/5)";
        try{
          HttpURLConnection conn=(HttpURLConnection)new URL(base+m[0]).openConnection();
          conn.setConnectTimeout(15000); conn.setReadTimeout(60000);
          conn.setInstanceFollowRedirects(true);
          int total=conn.getContentLength();
          try(InputStream in=conn.getInputStream(); OutputStream out=new FileOutputStream(tmp)){
            byte[] buf=new byte[16384]; int n; long got=0;
            while((n=in.read(buf))>0){ out.write(buf,0,n); got+=n;
              if(total>0) diagDownloadPct=(int)(got*100/total); }
          }
          diagDownloadPct=-1;
          if(sha256(tmp).equals(m[1])){ last=null; break; }
          last=new IOException("checksum mismatch "+m[0]);
        }catch(IOException e){ last=e; diagDownloadPct=-1; }
        try{ Thread.sleep(1500L*(attempt+1)); }catch(InterruptedException ie){ Thread.currentThread().interrupt(); throw ie; }
      }
      if(last!=null){ tmp.delete(); diagModel="download failed: "+last.getMessage(); throw last; }
      if(f.exists()) f.delete(); tmp.renameTo(f);
    }
    return dir;
  }
  private static String sha256(File f) throws Exception{
    MessageDigest md=MessageDigest.getInstance("SHA-256");
    try(InputStream in=new FileInputStream(f)){ byte[] b=new byte[16384]; int n; while((n=in.read(b))>0) md.update(b,0,n); }
    StringBuilder s=new StringBuilder(); for(byte x:md.digest()) s.append(String.format("%02x",x)); return s.toString();
  }
  private AudioRecord openRecorder(int source) throws Exception{
    int minBuf=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
    if(minBuf<=0) throw new IOException("AudioRecord buffer unsupported");
    AudioRecord r=new AudioRecord(source,16000,AudioFormat.CHANNEL_IN_MONO,
      AudioFormat.ENCODING_PCM_16BIT,Math.max(minBuf,1280*8));
    if(r.getState()!=AudioRecord.STATE_INITIALIZED){ r.release(); throw new IOException("microphone could not start (source "+source+")"); }
    r.startRecording();
    if(r.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING){ r.release(); throw new IOException("microphone refused to record (source "+source+")"); }
    diagSessionId=r.getAudioSessionId();
    diagSource=source==MediaRecorder.AudioSource.VOICE_RECOGNITION?"voice-recognition"
      :source==MediaRecorder.AudioSource.MIC?"mic":"unprocessed";
    return r;
  }
  private void run(){
    OrtEnvironment env=null; OrtSession mel=null,emb=null,cls=null;
    try{
      File dir=ensureModels(); if(!running) return;
      diagModel="ready";
      env=OrtEnvironment.getEnvironment();
      OrtSession.SessionOptions opt=new OrtSession.SessionOptions();
      opt.setIntraOpNumThreads(1);
      mel=env.createSession(new File(dir,MODELS[0][0]).getAbsolutePath(),opt);
      emb=env.createSession(new File(dir,MODELS[1][0]).getAbsolutePath(),opt);
      cls=env.createSession(new File(dir,MODELS[2][0]).getAbsolutePath(),opt);
      int[] sources={MediaRecorder.AudioSource.VOICE_RECOGNITION,MediaRecorder.AudioSource.MIC,MediaRecorder.AudioSource.UNPROCESSED};
      int sourceIdx=0;
      recorder=openRecorder(sources[sourceIdx]);
      short[] chunk=new short[1280];
      // openWakeWord reference: mel input is 1280 new samples PLUS 480 lookback.
      float[] prev=new float[480];
      ArrayDeque<float[]> melFrames=new ArrayDeque<>();
      ArrayDeque<float[]> embeddings=new ArrayDeque<>();
      int framesSinceEmb=0; long lastWake=0;
      short[] ring=new short[40000]; int ringPos=0; // last 2.5s for Voice Guardian
      int zeroChunks=0; double gain=1.0, rmsSmooth=0;
      while(running){
        int filled=0;
        while(filled<1280&&running){
          int read=recorder.read(chunk,filled,1280-filled);
          if(read<0) throw new IOException("microphone read error "+read);
          if(read==0){ Thread.sleep(10); continue; }
          filled+=read;
        }
        if(!running) break;
        diagAudioAt=System.currentTimeMillis();
        for(int i=0;i<1280;i++){ ring[ringPos]=chunk[i]; ringPos=(ringPos+1)%ring.length; }
        double energy=0; boolean allZero=true;
        for(int i=0;i<1280;i++){ energy+=(double)chunk[i]*chunk[i]; if(chunk[i]!=0) allZero=false; }
        double rms=Math.sqrt(energy/1280);
        diagRms=rms;
        if(allZero){
          // Android/HyperOS feeds exact zeros when it silences a background
          // mic. A real room is never sample-perfect silence: cycle source.
          if(++zeroChunks>=50){ // ~4s of zeros
            zeroChunks=0;
            if(sourceIdx<sources.length-1){
              sourceIdx++;
              try{ recorder.stop(); recorder.release(); }catch(RuntimeException ignored){}
              recorder=openRecorder(sources[sourceIdx]);
              melFrames.clear(); embeddings.clear(); framesSinceEmb=0;
              diagModel="ready (mic was silenced, switched source)";
              continue;
            } else {
              diagModel="microphone silenced by Android - open VJ once / allow background mic";
            }
          }
        } else zeroChunks=0;
        // Slow AGC toward speech RMS ~3000 (numeric-tested, see class doc).
        rmsSmooth=rmsSmooth==0?rms:0.95*rmsSmooth+0.05*rms;
        if(rmsSmooth>80){
          double target=Math.max(0.5,Math.min(12.0,3000.0/rmsSmooth));
          gain=0.98*gain+0.02*target;
        }
        float[] audio=new float[480+1280];
        System.arraycopy(prev,0,audio,0,480);
        for(int i=0;i<1280;i++){
          double v=chunk[i]*gain;
          audio[480+i]=(float)Math.max(-32767,Math.min(32767,v));
        }
        System.arraycopy(audio,1280,prev,0,480);
        try(OnnxTensor in=OnnxTensor.createTensor(env,FloatBuffer.wrap(audio),new long[]{1,audio.length});
            OrtSession.Result out=mel.run(Collections.singletonMap("input",in))){
          float[][][][] spec=(float[][][][])out.get(0).getValue();
          for(float[] frame:spec[0][0]){
            float[] f=new float[32];
            for(int i=0;i<32;i++) f[i]=frame[i]/10f+2f;
            melFrames.addLast(f); framesSinceEmb++;
            while(melFrames.size()>76) melFrames.pollFirst();
          }
        }
        if(framesSinceEmb>=8 && melFrames.size()>=76){
          framesSinceEmb=0;
          float[] win=new float[76*32]; int p=0;
          for(float[] f:melFrames) for(float v:f) win[p++]=v;
          try(OnnxTensor in=OnnxTensor.createTensor(env,FloatBuffer.wrap(win),new long[]{1,76,32,1});
              OrtSession.Result out=emb.run(Collections.singletonMap("input_1",in))){
            float[][][][] e=(float[][][][])out.get(0).getValue();
            embeddings.addLast(e[0][0][0].clone());
            while(embeddings.size()>16) embeddings.pollFirst();
          }
          if(embeddings.size()>=16){
            float[] feat=new float[16*96]; p=0;
            for(float[] e:embeddings) for(float v:e) feat[p++]=v;
            try(OnnxTensor in=OnnxTensor.createTensor(env,FloatBuffer.wrap(feat),new long[]{1,16,96});
                OrtSession.Result out=cls.run(Collections.singletonMap("x.1",in))){
              float score=((float[][])out.get(0).getValue())[0][0];
              diagScore=score; diagScoreAt=System.currentTimeMillis();
              if(score>diagMaxScore){ diagMaxScore=score; diagMaxScoreAt=diagScoreAt; }
              long now=System.currentTimeMillis();
              if(score>THRESHOLD && now-lastWake>4000){
                lastWake=now; embeddings.clear();
                if(VoiceGuardian.enabled(ctx)){
                  short[] recent=new short[ring.length];
                  for(int i=0;i<ring.length;i++)recent[i]=ring[(ringPos+i)%ring.length];
                  double gs=VoiceGuardian.lastScore(ctx,recent);
                  if(gs<VoiceGuardian.THRESHOLD){
                    diagModel="ready (Voice Guardian: not owner, score "+String.format("%.2f",gs)+")";
                    String gm=MissionControl.start(ctx,"Voice Guardian blocked a non-owner wake","guardian"); MissionControl.update(ctx,gm,"done","score "+String.format("%.2f",gs));
                    continue;
                  }
                }
                diagWakeAt=now; listener.onWake(score);
              }
            }
          }
        }
      }
    }catch(Exception e){
      diagModel="failed: "+e.getMessage();
      if(running) listener.onError("wake engine: "+e.getMessage());
    }finally{
      try{ if(mel!=null)mel.close(); if(emb!=null)emb.close(); if(cls!=null)cls.close(); }catch(Exception ignored){}
      try{ if(recorder!=null){recorder.stop();recorder.release();recorder=null;} }catch(RuntimeException ignored){}
    }
  }
}
