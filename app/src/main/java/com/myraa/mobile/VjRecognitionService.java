package com.myraa.mobile;
import android.content.Intent;
import android.speech.RecognitionService;
/** Minimal recognition service required by the assistant role declaration. */
public final class VjRecognitionService extends RecognitionService {
  @Override protected void onStartListening(Intent intent,Callback cb){
    try{ cb.error(android.speech.SpeechRecognizer.ERROR_CLIENT); }catch(Exception ignored){}
  }
  @Override protected void onCancel(Callback cb){}
  @Override protected void onStopListening(Callback cb){}
}
