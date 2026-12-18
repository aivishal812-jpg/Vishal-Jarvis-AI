package com.myraa.mobile;
import android.content.Context;
import android.media.*;
import ai.onnxruntime.*;
import java.io.*;
import java.net.*;
import java.nio.FloatBuffer;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
/** On-device keyword spotting (openWakeWord "hey_jarvis", CC BY-NC-SA 4.0
 *  pre-trained model; code Apache-2.0). Models download on first use from the
 *  official GitHub release and are SHA-256 verified, so the APK stays small
 *  and no binary is pushed through the text-only connector. Continuous
 *  AudioRecord at 16kHz: no recognizer restart loop, therefore no mic beeps.
 *  A simple energy gate skips inference in silence to save battery. */
public final class WakeEngine {
  public interface Listener { void onWake(float score); void onError(String msg); }
  private static final String BASE="https://github.com/dscripka/openWakeWord/releases/download/v0.5.1/";
  private static final String[][] MODELS={
    {"melspectrogram.onnx","ba2b0e0f8b7b875369a2c89cb13360ff53bac436f2895cced9f479fa65eb176f"},
    {"embedding_model.onnx","70d164290c1d095d1d4ee149bc5e00543250a7316b59f31d056cff7bd3075c1f"},
    {"hey_jarvis_v0.1.onnx","94a13cfe60075b132f6a472e7e462e8123ee70861bc3fb58434a73712ee0d2cb"}};
  private final Context ctx; private final Listener listener;
  private volatile boolean running; private Thread thread; private AudioRecord recorder;
  public WakeEngine(Context c,Listener l){ctx=c.getApplicationContext();listener=l;}
  public static boolean modelsReady(Context c){
    File dir=new File(c.getFilesDir(),"wake");
    for(String[] m:MODELS){ File f=new File(dir,m[0]); if(!f.exists()||f.length()<100000) return false; }
    return true;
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
      HttpURLConnection conn=(HttpURLConnection)new URL(BASE+m[0]).openConnection();
      conn.setConnectTimeout(15000); conn.setReadTimeout(60000);
      try(InputStream in=conn.getInputStream(); OutputStream out=new FileOutputStream(tmp)){
        byte[] buf=new byte[16384]; int n; while((n=in.read(buf))>0) out.write(buf,0,n);
      }
      if(!sha256(tmp).equals(m[1])){ tmp.delete(); throw new IOException("checksum mismatch "+m[0]); }
      if(f.exists()) f.delete(); tmp.renameTo(f);
    }
    return dir;
  }
  private static String sha256(File f) throws Exception{
    MessageDigest md=MessageDigest.getInstance("SHA-256");
    try(InputStream in=new FileInputStream(f)){ byte[] b=new byte[16384]; int n; while((n=in.read(b))>0) md.update(b,0,n); }
    StringBuilder s=new StringBuilder(); for(byte x:md.digest()) s.append(String.format("%02x",x)); return s.toString();
  }
  private void run(){
    OrtEnvironment env=null; OrtSession mel=null,emb=null,cls=null;
    try{
      File dir=ensureModels(); if(!running) return;
      env=OrtEnvironment.getEnvironment();
      OrtSession.SessionOptions opt=new OrtSession.SessionOptions();
      opt.setIntraOpNumThreads(1);
      mel=env.createSession(new File(dir,MODELS[0][0]).getAbsolutePath(),opt);
      emb=env.createSession(new File(dir,MODELS[1][0]).getAbsolutePath(),opt);
      cls=env.createSession(new File(dir,MODELS[2][0]).getAbsolutePath(),opt);
      int minBuf=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
      recorder=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,
        AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(minBuf,1280*4));
      recorder.startRecording();
      short[] chunk=new short[1280];
      ArrayDeque<float[]> melFrames=new ArrayDeque<>();
      ArrayDeque<float[]> embeddings=new ArrayDeque<>();
      int framesSinceEmb=0; long lastWake=0;
      while(running){
        int read=recorder.read(chunk,0,chunk.length);
        if(read<=0){ Thread.sleep(20); continue; }
        double energy=0; for(int i=0;i<read;i++) energy+=(double)chunk[i]*chunk[i];
        double rms=Math.sqrt(energy/read);
        if(rms<180){ // silence gate: skip inference, keep buffer warm with zeros occasionally
          if(melFrames.size()>0 && rms<60){ melFrames.clear(); embeddings.clear(); }
          continue;
        }
        float[] audio=new float[read]; for(int i=0;i<read;i++) audio[i]=chunk[i];
        try(OnnxTensor in=OnnxTensor.createTensor(env,FloatBuffer.wrap(audio),new long[]{1,read});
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
              long now=System.currentTimeMillis();
              if(score>0.5f && now-lastWake>4000){ lastWake=now; embeddings.clear(); listener.onWake(score); }
            }
          }
        }
      }
    }catch(Exception e){
      if(running) listener.onError("wake model unavailable: "+e.getMessage());
    }finally{
      try{ if(mel!=null)mel.close(); if(emb!=null)emb.close(); if(cls!=null)cls.close(); }catch(Exception ignored){}
      try{ if(recorder!=null){recorder.stop();recorder.release();recorder=null;} }catch(RuntimeException ignored){}
    }
  }
}
