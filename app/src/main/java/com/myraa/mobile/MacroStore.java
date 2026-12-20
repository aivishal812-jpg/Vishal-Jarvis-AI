package com.myraa.mobile;
import android.content.Context;
import android.content.Intent;
import org.json.JSONArray;
import org.json.JSONObject;
/** Recorded action sequences: app opens + taps (by label), replayed via Autopilot. */
final class MacroStore {
  private static final String KEY="pro.macros";
  static volatile boolean recording=false;
  private static JSONArray current=new JSONArray();
  private static String lastPkg="";
  static synchronized void startRecording(){ recording=true; current=new JSONArray(); lastPkg=""; }
  static synchronized int stopRecording(Context c,String name){
    recording=false;
    if(current.length()==0)return 0;
    try{ JSONArray all=all(c);
      all.put(new JSONObject().put("name",name).put("steps",current).put("at",System.currentTimeMillis()));
      JarvisPrefs.get(c).edit().putString(KEY,all.toString()).apply();
      return current.length();
    }catch(Exception e){ return 0; }
  }
  static synchronized void onEvent(String pkg,String label,boolean isClick){
    if(!recording||pkg==null||pkg.isEmpty()||"com.myraa.mobile".equals(pkg))return;
    if(PaymentGuard.isPaymentPackage(pkg))return; // never record payment flows
    try{
      if(!pkg.equals(lastPkg)){ lastPkg=pkg;
        current.put(new JSONObject().put("op","open").put("pkg",pkg)); }
      if(isClick&&label!=null&&!label.trim().isEmpty()&&label.length()<=80)
        current.put(new JSONObject().put("op","tap").put("target",label.trim()));
    }catch(Exception ignored){}
  }
  static JSONArray all(Context c){ try{return new JSONArray(JarvisPrefs.get(c).getString(KEY,"[]"));}catch(Exception e){return new JSONArray();} }
  static void delete(Context c,int index){
    JSONArray all=all(c), out=new JSONArray();
    for(int i=0;i<all.length();i++)if(i!=index)out.put(all.optJSONObject(i));
    JarvisPrefs.get(c).edit().putString(KEY,out.toString()).apply();
  }
  /** Replay on a background thread; progress goes to Mission Control. */
  static void replay(Context c,int index){
    JSONObject macro=all(c).optJSONObject(index); if(macro==null)return;
    String name=macro.optString("name","Macro");
    JSONArray steps=macro.optJSONArray("steps"); if(steps==null)return;
    String mission=MissionControl.start(c,"▶ Macro: "+name,"macro");
    new Thread(()->{
      int done=0;
      for(int i=0;i<steps.length();i++){
        JSONObject s=steps.optJSONObject(i); if(s==null)continue;
        try{
          if("open".equals(s.optString("op"))){
            Intent launch=c.getPackageManager().getLaunchIntentForPackage(s.optString("pkg"));
            if(launch!=null){ launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); c.startActivity(launch); done++; }
            Thread.sleep(1800);
          }else if("tap".equals(s.optString("op"))){
            MissionControl.update(c,mission,"running","Tap: "+s.optString("target"));
            JSONObject r=MessageAutomationService.executeScreenAction(
              new JSONObject().put("operation","tap").put("target",s.optString("target")));
            if("tapped".equals(r.optString("status")))done++;
            Thread.sleep(1200);
          }
        }catch(Exception ignored){}
      }
      MissionControl.update(c,mission,"done",done+"/"+steps.length()+" steps done");
    },"vj-macro").start();
  }
  private MacroStore(){}
}
