package com.myraa.mobile;
import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
/**
 * Experienced-coder layer for the Coding Agent: repo map of the existing
 * project, plan-first prompt, Context7 up-to-date docs lookup, and error
 * memory (past defects + fixes are fed back so they are not repeated).
 */
final class CodingAgent {
  private static final String ERR_KEY="pro.codingErrorMemory";
  /** Structural map of the existing draft: sections, ids, functions, libs. */
  static String repoMap(String html){
    if(html==null||html.trim().length()<80)return "";
    StringBuilder sb=new StringBuilder("\n## REPO MAP (existing project structure - keep these working)\n");
    sb.append("Size: ").append(html.length()).append(" chars\n");
    Matcher libs=Pattern.compile("<script[^>]+src=[\"']([^\"']+)[\"']").matcher(html);
    Set<String> seen=new LinkedHashSet<>();
    while(libs.find())seen.add(libs.group(1));
    if(!seen.isEmpty())sb.append("Libraries: ").append(String.join(", ",seen)).append('\n');
    Matcher ids=Pattern.compile("id=[\"']([A-Za-z0-9_-]+)[\"']").matcher(html);
    List<String> idList=new ArrayList<>();
    while(ids.find()&&idList.size()<40)if(!idList.contains(ids.group(1)))idList.add(ids.group(1));
    if(!idList.isEmpty())sb.append("Element ids: ").append(String.join(", ",idList)).append('\n');
    Matcher fns=Pattern.compile("function\\s+([A-Za-z_$][A-Za-z0-9_$]*)\\s*\\(").matcher(html);
    List<String> fnList=new ArrayList<>();
    while(fns.find()&&fnList.size()<40)if(!fnList.contains(fns.group(1)))fnList.add(fns.group(1));
    if(!fnList.isEmpty())sb.append("Functions: ").append(String.join(", ",fnList)).append('\n');
    Matcher cls=Pattern.compile("class\\s+([A-Za-z_$][A-Za-z0-9_$]*)").matcher(html);
    List<String> clsList=new ArrayList<>();
    while(cls.find()&&clsList.size()<20)if(!clsList.contains(cls.group(1)))clsList.add(cls.group(1));
    if(!clsList.isEmpty())sb.append("Classes: ").append(String.join(", ",clsList)).append('\n');
    return sb.toString();
  }
  /** Plan-first instruction: model must internally plan architecture before code. */
  static String planFirst(){
    return "\n## PLAN FIRST (internal, do not output the plan)\n"
      +"Before writing code, silently plan: 1) architecture (CONFIG/STATE/modules), "
      +"2) every screen/state and control, 3) data flow + storage, 4) edge cases + error states, "
      +"5) self-check list (ids match, no TODO, mobile touch, resize). Then write the complete code following that plan.\n";
  }
  /** Context7 docs for libraries mentioned in the spec (keyless public API, best-effort). */
  static String context7Docs(String spec){
    if(spec==null)return "";
    String low=spec.toLowerCase(Locale.ROOT);
    String[][] libs={{"three","three.js"},{"react","react"},{"tone","tone.js"},{"chart","chart.js"},
      {"tailwind","tailwindcss"},{"gsap","gsap"},{"phaser","phaser"},{"babylon","babylon.js"}};
    StringBuilder out=new StringBuilder();
    for(String[] lib:libs){
      if(!low.contains(lib[0]))continue;
      try{
        String q=URLEncoder.encode(lib[1],"UTF-8");
        String search=httpGet("https://context7.com/api/v1/search?query="+q,6000);
        JSONObject obj=new JSONObject(search);
        JSONArray results=obj.optJSONArray("results");
        if(results==null||results.length()==0)continue;
        String id=results.optJSONObject(0).optString("id");
        if(id.isEmpty())continue;
        String docs=httpGet("https://context7.com/api/v1"+id+"?type=txt&tokens=2500",9000);
        if(docs.length()>200){
          out.append("\n## UP-TO-DATE DOCS (Context7: ").append(lib[1]).append(")\n")
             .append(docs.length()>3500?docs.substring(0,3500):docs).append('\n');
        }
      }catch(Exception ignored){ /* docs are best-effort, never block the build */ }
      if(out.length()>6000)break;
    }
    return out.toString();
  }
  private static String httpGet(String url,int timeoutMs) throws Exception {
    HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
    c.setConnectTimeout(timeoutMs); c.setReadTimeout(timeoutMs);
    c.setRequestProperty("Accept","application/json, text/plain");
    int code=c.getResponseCode();
    if(code<200||code>=300)throw new IOException("HTTP "+code);
    StringBuilder sb=new StringBuilder();
    try(BufferedReader r=new BufferedReader(new InputStreamReader(c.getInputStream(),StandardCharsets.UTF_8))){
      String line; while((line=r.readLine())!=null){sb.append(line).append('\n'); if(sb.length()>20000)break;}
    }
    return sb.toString();
  }
  /** Past defects to avoid repeating. */
  static String errorMemory(Context ctx){
    try{
      JSONArray a=new JSONArray(JarvisPrefs.get(ctx).getString(ERR_KEY,"[]"));
      if(a.length()==0)return "";
      StringBuilder sb=new StringBuilder("\n## ERROR MEMORY (past mistakes - do NOT repeat these)\n");
      for(int i=Math.max(0,a.length()-8);i<a.length();i++){
        JSONObject o=a.optJSONObject(i); if(o==null)continue;
        sb.append("- ").append(o.optString("defect")).append('\n');
      }
      return sb.toString();
    }catch(Exception e){ return ""; }
  }
  static void recordError(Context ctx,String defect){
    if(defect==null||defect.trim().isEmpty())return;
    try{
      JSONArray a=new JSONArray(JarvisPrefs.get(ctx).getString(ERR_KEY,"[]"));
      String d=defect.length()>220?defect.substring(0,220):defect;
      for(int i=0;i<a.length();i++)if(d.equals(a.optJSONObject(i).optString("defect")))return;
      a.put(new JSONObject().put("defect",d).put("at",System.currentTimeMillis()));
      JSONArray out=new JSONArray();
      for(int i=Math.max(0,a.length()-30);i<a.length();i++)out.put(a.optJSONObject(i));
      JarvisPrefs.get(ctx).edit().putString(ERR_KEY,out.toString()).apply();
    }catch(Exception ignored){}
  }
  private CodingAgent(){}
}
