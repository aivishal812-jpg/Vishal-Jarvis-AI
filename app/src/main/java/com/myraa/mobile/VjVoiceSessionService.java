package com.myraa.mobile;
import android.content.Intent;
import android.os.Bundle;
import android.service.voice.*;
public final class VjVoiceSessionService extends VoiceInteractionSessionService {
  @Override public VoiceInteractionSession onNewSession(Bundle args){
    return new VoiceInteractionSession(this){
      @Override public void onHandleAssist(Bundle data, android.app.assist.AssistStructure structure, android.app.assist.AssistContent content){
        Intent open=new Intent(getContext(),VoiceCommandActivity.class)
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP)
          .putExtra(JarvisPrefs.EXTRA_FROM_WAKE,true);
        try{ startAssistantActivity(open); }catch(RuntimeException e){
          try{ getContext().startActivity(open); }catch(RuntimeException ignored){}
        }
        finish();
      }
    };
  }
}
