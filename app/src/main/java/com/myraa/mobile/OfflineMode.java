package com.myraa.mobile;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import java.text.SimpleDateFormat;
import java.util.*;
/** Offline fallback: Android TTS + on-device recognizer + basic commands. */
final class OfflineMode {
  static final String PREF="pro.offlineMode";
  static boolean enabled(Context c){ return JarvisPrefs.get(c).getBoolean(PREF,true); }
  static boolean online(Context c){
    try{
      ConnectivityManager cm=(ConnectivityManager)c.getSystemService(Context.CONNECTIVITY_SERVICE);
      if(cm==null||cm.getActiveNetwork()==null)return false;
      NetworkCapabilities caps=cm.getNetworkCapabilities(cm.getActiveNetwork());
      return caps!=null&&caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }catch(RuntimeException e){ return false; }
  }
  interface Reply { void onReply(String text); }
  private static TextToSpeech tts; private static boolean ttsReady=false;
  static void speak(Context c,String text){
    if(tts==null){
      tts=new TextToSpeech(c.getApplicationContext(),status->{
        ttsReady=status==TextToSpeech.SUCCESS;
        if(ttsReady){ try{tts.setLanguage(new Locale("bn","IN"));}catch(RuntimeException ignored){}
          tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,"vj-offline"); }
      });
    }else if(ttsReady)tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,"vj-offline");
  }
  /** Listen once with offline recognizer when available. Must call on main thread. */
  static void listen(Context c,Reply reply){
    if(!SpeechRecognizer.isRecognitionAvailable(c)){ reply.onReply("Offline speech recognition is not available on this phone."); return; }
    SpeechRecognizer rec=SpeechRecognizer.createSpeechRecognizer(c);
    rec.setRecognitionListener(new RecognitionListener(){
      public void onResults(Bundle b){
        ArrayList<String> list=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        String heard=list==null||list.isEmpty()?"":list.get(0);
        rec.destroy();
        reply.onReply(heard.isEmpty()?"কিছু শুনতে পেলাম না।":command(c,heard));
      }
      public void onError(int e){ rec.destroy(); reply.onReply("শুনতে পেলাম না, আবার বলো।"); }
      public void onReadyForSpeech(Bundle b){} public void onBeginningOfSpeech(){}
      public void onRmsChanged(float v){} public void onBufferReceived(byte[] b){}
      public void onEndOfSpeech(){} public void onPartialResults(Bundle b){}
      public void onEvent(int t,Bundle b){}
    });
    Intent intent=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
    intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
    intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"bn-IN");
    intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true);
    rec.startListening(intent);
  }
  /** Basic offline commands; returns spoken reply. */
  static String command(Context c,String heard){
    String low=heard.toLowerCase(Locale.ROOT);
    String mission=MissionControl.start(c,"📴 Offline: "+heard,"offline");
    String out;
    if(low.contains("সময়")||low.contains("time")||low.contains("কটা বাজে")){
      out="এখন "+new SimpleDateFormat("h:mm a",Locale.ENGLISH).format(new Date());
    }else if(low.contains("তারিখ")||low.contains("date")||low.contains("আজ কী বার")){
      out="আজ "+new SimpleDateFormat("EEEE, d MMMM yyyy",Locale.ENGLISH).format(new Date());
    }else if(low.contains("খোল")||low.contains("open")||low.contains("চালু")){
      String app=heard.replaceAll("(?i)open|খোলো|খোল|চালু করো|চালু","").trim();
      out=openApp(c,app)?app+" খুলেছি।":app+" app খুঁজে পেলাম না।";
    }else if(low.contains("call")||low.contains("কল কর")){
      out="Offline mode-এ সরাসরি call করা যায় না, তবে dialer খুলে দিচ্ছি।";
      try{ Intent i=new Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); c.startActivity(i);}catch(RuntimeException ignored){}
    }else if(low.contains("reminder")||low.contains("মনে করিয়ে")){
      out="Reminder-এর জন্য online mode লাগবে, বা VJ app-এ reminder বসাও।";
    }else{
      out="Offline আছি। সময়, তারিখ, app খোলা — এই কাজগুলো net ছাড়াই পারি। বাকিগুলোর জন্য net লাগবে।";
    }
    MissionControl.update(c,mission,"done",out);
    speak(c,out);
    return out;
  }
  private static boolean openApp(Context c,String name){
    if(name.isEmpty())return false;
    String needle=name.toLowerCase(Locale.ROOT);
    android.content.pm.PackageManager pm=c.getPackageManager();
    for(android.content.pm.ApplicationInfo info:pm.getInstalledApplications(0)){
      String label=pm.getApplicationLabel(info).toString();
      if(label.equalsIgnoreCase(name)||label.toLowerCase(Locale.ROOT).contains(needle)){
        Intent launch=pm.getLaunchIntentForPackage(info.packageName);
        if(launch!=null){ launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); c.startActivity(launch); return true; }
      }
    }
    return false;
  }
  private OfflineMode(){}
}
