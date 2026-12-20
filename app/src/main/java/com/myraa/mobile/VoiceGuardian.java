package com.myraa.mobile;
import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import org.json.JSONArray;
/**
 * On-device owner voiceprint: mel-filterbank statistics embedding (mean+std
 * of 24 mel bands over voiced frames), cosine similarity. No audio leaves
 * the phone; only the embedding vector is stored. This is a lightweight
 * speaker check, not bank-grade biometrics.
 */
final class VoiceGuardian {
  static final String PREF_ON="pro.voiceGuardian", PREF_PRINT="pro.voicePrint";
  static final double THRESHOLD=0.82;
  static boolean enabled(Context c){ return JarvisPrefs.get(c).getBoolean(PREF_ON,false)&&enrolled(c); }
  static boolean enrolled(Context c){ return JarvisPrefs.get(c).getString(PREF_PRINT,"").length()>10; }
  /** Record ~3s and store embedding. Blocking; call off UI thread. Returns status. */
  static String enroll(Context c){
    short[] audio=record(3000);
    if(audio==null)return "Microphone could not start. Allow mic permission and try again.";
    double[] emb=embedding(audio);
    if(emb==null)return "Too quiet - speak clearly for 3 seconds and try again.";
    try{ JSONArray a=new JSONArray(); for(double v:emb)a.put(v);
      JarvisPrefs.get(c).edit().putString(PREF_PRINT,a.toString()).apply();
      return "Voice enrolled. Only your voice will wake VJ now.";
    }catch(Exception e){ return "Could not save voiceprint."; }
  }
  static void clear(Context c){ JarvisPrefs.get(c).edit().remove(PREF_PRINT).putBoolean(PREF_ON,false).apply(); }
  /** Verify a captured utterance (16kHz mono int16). True if owner or guardian off. */
  static boolean verify(Context c,short[] audio){
    if(!enabled(c))return true;
    if(audio==null||audio.length<4000)return false;
    double[] emb=embedding(audio); if(emb==null)return false;
    try{ JSONArray a=new JSONArray(JarvisPrefs.get(c).getString(PREF_PRINT,"[]"));
      double[] ref=new double[a.length()]; for(int i=0;i<a.length();i++)ref[i]=a.optDouble(i);
      return cosine(emb,ref)>=THRESHOLD;
    }catch(Exception e){ return false; }
  }
  static double lastScore(Context c,short[] audio){
    if(!enrolled(c)||audio==null)return -1;
    double[] emb=embedding(audio); if(emb==null)return -1;
    try{ JSONArray a=new JSONArray(JarvisPrefs.get(c).getString(PREF_PRINT,"[]"));
      double[] ref=new double[a.length()]; for(int i=0;i<a.length();i++)ref[i]=a.optDouble(i);
      return cosine(emb,ref);
    }catch(Exception e){ return -1; }
  }
  private static short[] record(int ms){
    int rate=16000, total=rate*ms/1000;
    int min=AudioRecord.getMinBufferSize(rate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
    AudioRecord r=null;
    try{
      r=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,rate,AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,Math.max(min,rate));
      if(r.getState()!=AudioRecord.STATE_INITIALIZED)return null;
      short[] buf=new short[total]; r.startRecording();
      int got=0; while(got<total){ int n=r.read(buf,got,total-got); if(n<=0)break; got+=n; }
      r.stop();
      if(got<rate)return null;
      short[] out=new short[got]; System.arraycopy(buf,0,out,0,got); return out;
    }catch(RuntimeException e){ return null; }
    finally{ if(r!=null)try{r.release();}catch(RuntimeException ignored){} }
  }
  /** 24 mel bands x (mean,std) over voiced 25ms frames = 48-dim embedding. */
  static double[] embedding(short[] audio){
    int rate=16000, frame=400, hop=160, bands=24;
    double[][] filters=melFilters(bands,frame,rate);
    double[] sum=new double[bands], sumSq=new double[bands]; int voiced=0;
    double[] win=new double[frame];
    for(int start=0;start+frame<audio.length;start+=hop){
      double energy=0; for(int i=0;i<frame;i++){double v=audio[start+i]/32768.0; energy+=v*v;}
      if(Math.sqrt(energy/frame)<0.01)continue; // silence gate
      for(int i=0;i<frame;i++)win[i]=(audio[start+i]/32768.0)*(0.54-0.46*Math.cos(2*Math.PI*i/(frame-1)));
      double[] mag=fftMag(win);
      for(int b=0;b<bands;b++){
        double e=0; for(int k=0;k<mag.length;k++)e+=filters[b][k]*mag[k]*mag[k];
        double v=Math.log(e+1e-9); sum[b]+=v; sumSq[b]+=v*v;
      }
      voiced++;
    }
    if(voiced<20)return null;
    double[] emb=new double[bands*2];
    for(int b=0;b<bands;b++){
      double mean=sum[b]/voiced;
      emb[b]=mean;
      emb[bands+b]=Math.sqrt(Math.max(0,sumSq[b]/voiced-mean*mean));
    }
    // Centre means so loudness/channel offset does not dominate cosine.
    double m=0; for(int b=0;b<bands;b++)m+=emb[b]; m/=bands;
    for(int b=0;b<bands;b++)emb[b]-=m;
    return emb;
  }
  private static double[][] melFilters(int bands,int frame,int rate){
    int bins=frame/2+1;
    double melLow=2595*Math.log10(1+80/700.0), melHigh=2595*Math.log10(1+7600/700.0);
    double[] pts=new double[bands+2];
    for(int i=0;i<pts.length;i++){
      double mel=melLow+(melHigh-melLow)*i/(bands+1);
      double hz=700*(Math.pow(10,mel/2595)-1);
      pts[i]=hz*frame/rate;
    }
    double[][] f=new double[bands][bins];
    for(int b=0;b<bands;b++)for(int k=0;k<bins;k++){
      if(k>pts[b]&&k<=pts[b+1])f[b][k]=(k-pts[b])/(pts[b+1]-pts[b]);
      else if(k>pts[b+1]&&k<pts[b+2])f[b][k]=(pts[b+2]-k)/(pts[b+2]-pts[b+1]);
    }
    return f;
  }
  private static double[] fftMag(double[] x){
    int n=1; while(n<x.length)n*=2;
    double[] re=new double[n], im=new double[n];
    System.arraycopy(x,0,re,0,x.length);
    for(int i=1,j=0;i<n;i++){ int bit=n>>1; for(; (j&bit)!=0; bit>>=1)j^=bit; j^=bit;
      if(i<j){double t=re[i];re[i]=re[j];re[j]=t; t=im[i];im[i]=im[j];im[j]=t;} }
    for(int len=2;len<=n;len*=2){
      double ang=-2*Math.PI/len;
      for(int i=0;i<n;i+=len)for(int k=0;k<len/2;k++){
        double wr=Math.cos(ang*k), wi=Math.sin(ang*k);
        int a=i+k, b=i+k+len/2;
        double tr=re[b]*wr-im[b]*wi, ti=re[b]*wi+im[b]*wr;
        re[b]=re[a]-tr; im[b]=im[a]-ti; re[a]+=tr; im[a]+=ti;
      }
    }
    double[] mag=new double[n/2+1];
    for(int k=0;k<mag.length;k++)mag[k]=Math.hypot(re[k],im[k]);
    return mag;
  }
  private static double cosine(double[] a,double[] b){
    if(a.length!=b.length||a.length==0)return 0;
    double dot=0,na=0,nb=0;
    for(int i=0;i<a.length;i++){dot+=a[i]*b[i];na+=a[i]*a[i];nb+=b[i]*b[i];}
    return na==0||nb==0?0:dot/Math.sqrt(na*nb);
  }
  private VoiceGuardian(){}
}
