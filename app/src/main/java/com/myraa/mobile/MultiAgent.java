package com.myraa.mobile;
import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
/** Parallel Gemini sub-agents (news/study/message/custom), results in Mission Control. */
final class MultiAgent {
  private static final ExecutorService pool=Executors.newFixedThreadPool(3);
  static void run(Context c,String role,String task){
    String mission=MissionControl.start(c,"🤖 "+role+" agent: "+task,"agent");
    pool.execute(()->{
      try{
        String key=CredentialVault.read(JarvisPrefs.get(c));
        if(key==null||key.isEmpty()){ MissionControl.update(c,mission,"failed","Gemini API key not saved in Settings."); return; }
        String prompt="You are the "+role+" sub-agent of VJ, a Bengali-first assistant. "
          +"Answer in Bengali (mix English terms naturally), short and useful. Task: "+task;
        String answer=generate(key,prompt);
        MissionControl.update(c,mission,"done",answer);
      }catch(Exception e){
        MissionControl.update(c,mission,"failed",e.getMessage()==null?"Agent failed":e.getMessage());
      }
    });
  }
  private static String generate(String key,String prompt) throws Exception {
    String model=GeminiAccess.DEFAULT_GEMINI_MODEL;
    URL url=new URL("https://generativelanguage.googleapis.com/v1beta/models/"+model+":generateContent");
    HttpURLConnection conn=(HttpURLConnection)url.openConnection();
    conn.setRequestMethod("POST"); conn.setConnectTimeout(20000); conn.setReadTimeout(60000);
    conn.setRequestProperty("Content-Type","application/json");
    conn.setRequestProperty("x-goog-api-key",key);
    conn.setDoOutput(true);
    JSONObject body=new JSONObject().put("contents",new JSONArray().put(new JSONObject()
      .put("parts",new JSONArray().put(new JSONObject().put("text",prompt)))));
    try(OutputStream out=conn.getOutputStream()){ out.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
    int code=conn.getResponseCode();
    InputStream in=code>=200&&code<300?conn.getInputStream():conn.getErrorStream();
    StringBuilder sb=new StringBuilder();
    if(in!=null)try(BufferedReader r=new BufferedReader(new InputStreamReader(in,StandardCharsets.UTF_8))){
      String line; while((line=r.readLine())!=null)sb.append(line);
    }
    if(code<200||code>=300)throw new IOException("Gemini HTTP "+code);
    JSONObject resp=new JSONObject(sb.toString());
    JSONArray cands=resp.optJSONArray("candidates");
    if(cands==null||cands.length()==0)throw new IOException("Empty Gemini reply");
    JSONArray parts=cands.optJSONObject(0).optJSONObject("content").optJSONArray("parts");
    StringBuilder text=new StringBuilder();
    for(int i=0;i<parts.length();i++)text.append(parts.optJSONObject(i).optString("text"));
    return text.toString().trim();
  }
  private MultiAgent(){}
}
