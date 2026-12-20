package com.myraa.mobile;
import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
/** Live multi-task board: every tool/agent task is recorded with status. */
final class MissionControl {
  private static final String KEY="pro.missions";
  private static final List<Runnable> listeners=new ArrayList<>();
  static synchronized void listen(Runnable r){ if(r!=null&&!listeners.contains(r))listeners.add(r); }
  static synchronized void unlisten(Runnable r){ listeners.remove(r); }
  private static void notifyAll_(){ List<Runnable> copy; synchronized(MissionControl.class){copy=new ArrayList<>(listeners);} for(Runnable r:copy)try{r.run();}catch(RuntimeException ignored){} }
  static JSONArray all(Context c){ try{return new JSONArray(JarvisPrefs.get(c).getString(KEY,"[]"));}catch(Exception e){return new JSONArray();} }
  private static void save(Context c,JSONArray a){ JSONArray out=new JSONArray(); for(int i=Math.max(0,a.length()-40);i<a.length();i++)out.put(a.optJSONObject(i)); JarvisPrefs.get(c).edit().putString(KEY,out.toString()).apply(); notifyAll_(); }
  static String start(Context c,String title,String kind){
    String id="m"+System.currentTimeMillis()+"-"+(int)(Math.random()*9999);
    try{ JSONArray a=all(c); a.put(new JSONObject().put("id",id).put("title",title).put("kind",kind)
      .put("status","running").put("detail","").put("at",System.currentTimeMillis())); save(c,a);}catch(Exception ignored){}
    return id;
  }
  static void update(Context c,String id,String status,String detail){
    try{ JSONArray a=all(c); for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);
      if(o!=null&&id.equals(o.optString("id"))){o.put("status",status); if(detail!=null)o.put("detail",detail.length()>600?detail.substring(0,600):detail); o.put("at",System.currentTimeMillis());}}
      save(c,a);}catch(Exception ignored){}
  }
  static void clear(Context c){ JarvisPrefs.get(c).edit().putString(KEY,"[]").apply(); notifyAll_(); }
  private MissionControl(){}
}
