package com.myraa.mobile;

import android.Manifest;
import android.app.*;
import android.app.SearchManager;
import android.content.*;
import android.content.pm.*;
import android.database.Cursor;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.StatFs;
import android.os.SystemClock;
import android.provider.AlarmClock;
import android.provider.CalendarContract;
import android.provider.MediaStore;
import android.provider.Settings;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.telecom.PhoneAccount;
import android.telecom.PhoneAccountHandle;
import android.telecom.TelecomManager;
import android.telephony.*;
import android.view.KeyEvent;
import org.json.*;
import java.util.*;

/** Bounded Android intents and direct device actions for the Vishal Jarvis agent.
 *
 *  Direct actions (calls, SMS, third-party chat sends) are permission-gated, always
 *  preceded by the user's explicit instruction, and report only what actually happened.
 *  There is no accessibility access outside MessageAutomationService, no shell, no
 *  arbitrary URL intent and no silent background sending. */
public final class MobileActions {
  public static final int CONTACTS_REQUEST=88;
  public static final int TORCH_REQUEST=89;
  public static final int PHONE_REQUEST=91;
  private static final int MAX_APPS=150;
  private static final long PENDING_TTL=5*60*1000L;
  private static final String SMS_RECEIPT="com.myraa.mobile.SMS_RECEIPT";
  /** Music players that accept media-browse intents, in the order I try them. */
  private static final LinkedHashMap<String,String> PLAYERS=new LinkedHashMap<>();
  /** Bengali / Banglish app names the user says, mapped to what Android can resolve. */
  private static final String[][] APP_ALIASES={
    {"ইউটিউব","youtube"},{"ইউ টিউব","youtube"},{"यूट्यूब","youtube"},
    {"হোয়াটসঅ্যাপ","whatsapp"},{"হোয়াটস এপ","whatsapp"},{"হোয়াটসঅ্যাপ","whatsapp"},{"व्हाट्सएप","whatsapp"},{"व्हाट्सऐप","whatsapp"},
    {"ইনস্টাগ্রাম","instagram"},{"इंस्टाग्राम","instagram"},
    {"ফেসবুক","facebook"},{"फेसबुक","facebook"},
    {"টেলিগ্রাম","telegram"},{"টেলিগ্ৰাম","telegram"},{"टेलीग्राम","telegram"},
    {"মেসেঞ্জার","messenger"},{"मैसेंजर","messenger"},
    {"ক্যালকুলেটর","calculator"},{"ক্যালকুলেটার","calculator"},{"कैलकुलेटर","calculator"},
    {"ক্যামেরা","camera"},{"कैमरा","camera"},
    {"গ্যালারি","gallery"},{"गैलरी","gallery"},
    {"সেটিংস","settings"},{"सेटिंग्स","settings"},
    {"প্লে স্টোর","play store"},{"গুগল প্লে স্টোর","play store"},{"प्ले स्टोर","play store"},
    {"জিমেইল","gmail"},{"ग्मेल","gmail"},
    {"ফোন","phone"},{"फोन","phone"},
    {"কন্ট্যাক্টস","contacts"},{"কনট্যাক্ট","contacts"},{"संपर्क","contacts"},
    {"ম্যাপস","maps"},{"ম্যাপ","maps"},{"मैप्स","maps"},
    {"ক্লক","clock"},{"ঘড়ি","clock"},{"घड़ी","clock"},
    {"ফাইলস","files"},{"ফাইল","files"},{"फाइल","files"},
    {"ক্রোম","chrome"},{"গুগল ক্রোম","chrome"},
    {"স্পটিফাই","spotify"},{"ইউটিউব মিউজিক","youtube music"},{"ইউ টিউব মিউজিক","youtube music"},
    {"স্ন্যাপচ্যাট","snapchat"},{"ফ্লিপকার্ট","flipkart"},{"অ্যামাজন","amazon"},
    {"জোমাটো","zomato"},{"সুইগি","swiggy"},{"পেটিএম","paytm"},{"ফোনপে","phonepe"},{"ফোন পে","phonepe"},
    {"গুগল পে","google pay"},{"জিপে","gpay"},{"নেটফ্লিক্স","netflix"},{"হটস্টার","hotstar"},{"জিওহটস্টার","jiohotstar"},{"জিও হটস্টার","jiohotstar"},
    {"জিওসিনেমা","jiocinema"},{"জিও সিনেমা","jiocinema"},{"জিওটিভি","jiotv"},{"মাইজিও","myjio"},
    {"गाना","gaana"},{"গানা","gaana"},{"জিওসাভন","jiosaavn"},
    {"ফিজিক্সওয়ালা","physics wallah"},{"ফিজিক্স ওয়ালা","physics wallah"},{"ফিজিক্সওয়ালা","physics wallah"},{"ফিজিক্স ওয়ালা","physics wallah"},
    {"ফিজিক্স বালা","physics wallah"},{"ফিজিক্সবালা","physics wallah"},{"পিডব্লিউ","pw"},{"পি ডব্লিউ","pw"},
    {"फिजिक्स वाला","physics wallah"},{"फिजिक्सवाला","physics wallah"},{"पीडब्ल्यू","pw"},
    {"physicswala","physics wallah"},{"physicswallah","physics wallah"},{"physics wala","physics wallah"},
    {"আনঅ্যাকাডেমি","unacademy"},{"বাইজুস","byjus"},{"ভেদান্তু","vedantu"},{"অ্যালেন","allen"},{"ডাউটনাট","doubtnut"},
    {"মিশো","meesho"},{"মিন্ট্রা","myntra"},{"জেপ্টো","zepto"},{"ব্লিঙ্কিট","blinkit"},
    {"চ্যাটজিপিটি","chatgpt"},{"ডিসকর্ড","discord"},{"ক্যানভা","canva"},{"ট্রুকলার","truecaller"},
    {"উবার","uber"},{"ওলা","ola"},{"র‍্যাপিডো","rapido"},{"র্যাপিডো","rapido"},
    {"ডিজিলকার","digilocker"},{"এয়ারটেল","airtel"},{"ইয়োনো","yono"},{"গ্রো","groww"},{"জেরোধা","zerodha"},
    {"ফ্রি ফায়ার","free fire"},{"বিজিএমআই","bgmi"},{"লুডো কিং","ludo king"},{"ক্যাপকাট","capcut"},
    {"পিন্টারেস্ট","pinterest"},{"রেডিট","reddit"},{"লিঙ্কডইন","linkedin"},{"জুম","zoom"},{"গুগল মিট","google meet"},
    {"ভিএলসি","vlc"},{"এমএক্স প্লেয়ার","mx player"},{"প্রাইম ভিডিও","prime video"},{"টুইটার","twitter"},{"থ্রেডস","threads"}
  };
  private static final String[] PLAYER_ORDER={"spotify","youtube_music","youtube","prime_music","gaana","jiosaavn"};
  static final Map<String,String> KNOWN_PLAY_PACKAGES=new LinkedHashMap<>();
  static{
    PLAYERS.put("youtube","com.google.android.youtube");
    PLAYERS.put("youtube_music","com.google.android.apps.youtube.music");
    PLAYERS.put("spotify","com.spotify.music");
    PLAYERS.put("prime_music","com.amazon.mp3");
    PLAYERS.put("gaana","com.gaana");
    PLAYERS.put("jiosaavn","com.jio.media.ondemand");

    KNOWN_PLAY_PACKAGES.put("whatsapp","com.whatsapp");
    KNOWN_PLAY_PACKAGES.put("whatsapp business","com.whatsapp.w4b");
    KNOWN_PLAY_PACKAGES.put("instagram","com.instagram.android");
    KNOWN_PLAY_PACKAGES.put("facebook","com.facebook.katana");
    KNOWN_PLAY_PACKAGES.put("messenger","com.facebook.orca");
    KNOWN_PLAY_PACKAGES.put("telegram","org.telegram.messenger");
    KNOWN_PLAY_PACKAGES.put("snapchat","com.snapchat.android");
    KNOWN_PLAY_PACKAGES.put("spotify","com.spotify.music");
    KNOWN_PLAY_PACKAGES.put("youtube","com.google.android.youtube");
    KNOWN_PLAY_PACKAGES.put("youtube music","com.google.android.apps.youtube.music");
    KNOWN_PLAY_PACKAGES.put("yt music","com.google.android.apps.youtube.music");
    KNOWN_PLAY_PACKAGES.put("prime music","com.amazon.mp3");
    KNOWN_PLAY_PACKAGES.put("gaana","com.gaana");
    KNOWN_PLAY_PACKAGES.put("jiosaavn","com.jio.media.ondemand");
    KNOWN_PLAY_PACKAGES.put("twitter","com.twitter.android");
    KNOWN_PLAY_PACKAGES.put("x","com.twitter.android");
    KNOWN_PLAY_PACKAGES.put("threads","com.instagram.barcelona");
    KNOWN_PLAY_PACKAGES.put("flipkart","com.flipkart.android");
    KNOWN_PLAY_PACKAGES.put("amazon","in.amazon.mShop.android.shopping");
    KNOWN_PLAY_PACKAGES.put("meesho","com.meesho.supply");
    KNOWN_PLAY_PACKAGES.put("myntra","com.myntra.android");
    KNOWN_PLAY_PACKAGES.put("zepto","com.zeptoconsumerapp");
    KNOWN_PLAY_PACKAGES.put("zomato","com.application.zomato");
    KNOWN_PLAY_PACKAGES.put("swiggy","in.swiggy.android");
    KNOWN_PLAY_PACKAGES.put("blinkit","com.grofers.customerapp");
    KNOWN_PLAY_PACKAGES.put("paytm","net.one97.paytm");
    KNOWN_PLAY_PACKAGES.put("phonepe","com.phonepe.app");
    KNOWN_PLAY_PACKAGES.put("google pay","com.google.android.apps.nbu.paisa.user");
    KNOWN_PLAY_PACKAGES.put("gpay","com.google.android.apps.nbu.paisa.user");
    KNOWN_PLAY_PACKAGES.put("netflix","com.netflix.mediaclient");
    KNOWN_PLAY_PACKAGES.put("hotstar","in.startv.hotstar");
    KNOWN_PLAY_PACKAGES.put("jiohotstar","in.startv.hotstar");
    KNOWN_PLAY_PACKAGES.put("jiocinema","com.jio.media.ondemand");
    KNOWN_PLAY_PACKAGES.put("jiotv","com.jio.jioplay.tv");
    KNOWN_PLAY_PACKAGES.put("myjio","com.jio.myjio");
    KNOWN_PLAY_PACKAGES.put("airtel","com.myairtelapp");
    KNOWN_PLAY_PACKAGES.put("sonyliv","com.sonyliv");
    KNOWN_PLAY_PACKAGES.put("zee5","com.graymatrix.did");
    KNOWN_PLAY_PACKAGES.put("prime video","com.amazon.avod.thirdpartyclient");
    KNOWN_PLAY_PACKAGES.put("physics wallah","xyz.penpencil.physicswala");
    KNOWN_PLAY_PACKAGES.put("physicswallah","xyz.penpencil.physicswala");
    KNOWN_PLAY_PACKAGES.put("physicswala","xyz.penpencil.physicswala");
    KNOWN_PLAY_PACKAGES.put("pw","xyz.penpencil.physicswala");
    KNOWN_PLAY_PACKAGES.put("unacademy","com.unacademyapp");
    KNOWN_PLAY_PACKAGES.put("byjus","com.byjus.thelearningapp");
    KNOWN_PLAY_PACKAGES.put("vedantu","com.vedantu.app");
    KNOWN_PLAY_PACKAGES.put("allen","in.allen.digital");
    KNOWN_PLAY_PACKAGES.put("doubtnut","com.doubtnutapp");
    KNOWN_PLAY_PACKAGES.put("digilocker","com.digilocker.android");
    KNOWN_PLAY_PACKAGES.put("irctc","cris.org.in.prs.ima");
    KNOWN_PLAY_PACKAGES.put("groww","com.nextbillion.groww");
    KNOWN_PLAY_PACKAGES.put("zerodha","com.zerodha.kite3");
    KNOWN_PLAY_PACKAGES.put("kite","com.zerodha.kite3");
    KNOWN_PLAY_PACKAGES.put("yono","com.sbi.lotusintouch");
    KNOWN_PLAY_PACKAGES.put("yono sbi","com.sbi.lotusintouch");
    KNOWN_PLAY_PACKAGES.put("cred","com.dreamplug.androidapp");
    KNOWN_PLAY_PACKAGES.put("truecaller","com.truecaller");
    KNOWN_PLAY_PACKAGES.put("uber","com.ubercab");
    KNOWN_PLAY_PACKAGES.put("ola","com.olacabs.customer");
    KNOWN_PLAY_PACKAGES.put("rapido","com.rapido.passenger");
    KNOWN_PLAY_PACKAGES.put("canva","com.canva.editor");
    KNOWN_PLAY_PACKAGES.put("capcut","com.lemon.lvoverseas");
    KNOWN_PLAY_PACKAGES.put("bgmi","com.pubg.imobile");
    KNOWN_PLAY_PACKAGES.put("free fire","com.dts.freefiremax");
    KNOWN_PLAY_PACKAGES.put("ludo king","com.ludo.king");
    KNOWN_PLAY_PACKAGES.put("discord","com.discord");
    KNOWN_PLAY_PACKAGES.put("chatgpt","com.openai.chatgpt");
    KNOWN_PLAY_PACKAGES.put("grok","ai.x.grok");
    KNOWN_PLAY_PACKAGES.put("linkedin","com.linkedin.android");
    KNOWN_PLAY_PACKAGES.put("duolingo","com.duolingo");
    KNOWN_PLAY_PACKAGES.put("shazam","com.shazam.android");
    KNOWN_PLAY_PACKAGES.put("vlc","org.videolan.vlc");
    KNOWN_PLAY_PACKAGES.put("mx player","com.mxtech.videoplayer.ad");
    KNOWN_PLAY_PACKAGES.put("pinterest","com.pinterest");
    KNOWN_PLAY_PACKAGES.put("reddit","com.reddit.frontpage");
    KNOWN_PLAY_PACKAGES.put("zoom","us.zoom.videomeetings");
    KNOWN_PLAY_PACKAGES.put("google meet","com.google.android.apps.meetings");
    KNOWN_PLAY_PACKAGES.put("chrome","com.android.chrome");
    KNOWN_PLAY_PACKAGES.put("gmail","com.google.android.gm");
    KNOWN_PLAY_PACKAGES.put("maps","com.google.android.apps.maps");
  }

  public interface Result { void complete(String id,JSONObject result); }
  public interface Launcher { boolean installed(String pkg); Intent app(String label); boolean open(Intent intent); }
  public interface Contacts { boolean needsPermission(); List<Recipient> find(String name); }
  public static final class Recipient {
    public final String name,phone;
    public final double score;
    public Recipient(String name,String phone){this(name,phone,1);}
    public Recipient(String name,String phone,double score){this.name=name;this.phone=phone;this.score=score;}
  }
  public interface Speech { void speak(String text); }
  private final Activity activity;
  private final Result result;
  private final Launcher launcher;
  private final Contacts contacts;
  private ContactMatcher matcher;
  private Speech speech;
  private Runnable pending;
  private String pendingId;
  private String pendingPhonePermission;
  private String pendingTorchId;
  private Boolean pendingTorchState;
  private AlertDialog chooser;
  private String chooserId;
  private JSONObject pendingSend;
  private final Map<String,JSONObject> completed=new LinkedHashMap<>();
  private boolean permissionsGranted=false;
  private boolean gateOpen=false;
  private ProActions proActions;
  private ProActions pro(){if(proActions==null)proActions=new ProActions(activity,(id,status,message,data)->finish(id,status,message,data));return proActions;}
  private final String smsToken=UUID.randomUUID().toString();
  private boolean smsReceiverRegistered;
  private final BroadcastReceiver smsReceiver=new BroadcastReceiver(){
    @Override public void onReceive(Context context,Intent intent){
      if(intent==null||!SMS_RECEIPT.equals(intent.getAction()))return;
      if(!smsToken.equals(intent.getStringExtra("token")))return;
      String id=intent.getStringExtra("id"),to=intent.getStringExtra("to");
      if(id==null||to==null)return;
      boolean ok=getResultCode()==Activity.RESULT_OK;
      result.complete(id,status(ok?"sms_delivered_to_network":"sms_failed",ok
        ?"SMS accepted by the network for +"+to+"."
        :"Android could not send the SMS (code "+getResultCode()+"). Nothing was sent.",null));
    }
  };

  public MobileActions(Activity activity,Result result) {
    this(activity,result,new Launcher(){
      public boolean installed(String pkg){try{activity.getPackageManager().getPackageInfo(pkg,0);return true;}catch(Exception e){return false;}}
      public Intent app(String label){
        PackageManager pm=activity.getPackageManager();
        String wanted=appQuery(label);
        if(wanted.isEmpty())return null;
        // 1. Direct known package lookup (catches apps whose icon label differs from brand name, e.g. Physics Wallah -> "PW")
        String knownPkg=KNOWN_PLAY_PACKAGES.get(wanted);
        if(knownPkg!=null){
          Intent direct=pm.getLaunchIntentForPackage(knownPkg);
          if(direct!=null)return direct;
        }
        // 2. Smart multi-signal match across every launchable app (activity label, application label, package segments, initials, Bengali phonetics & fuzzy match)
        Intent main=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        ResolveInfo bestInfo=null;
        double bestScore=0.0;
        for(ResolveInfo info:pm.queryIntentActivities(main,0)){
          if(info==null||info.activityInfo==null||!info.activityInfo.exported)continue;
          String actLabel=info.loadLabel(pm)==null?"":info.loadLabel(pm).toString();
          String appLabel="";
          try{
            if(info.activityInfo.applicationInfo!=null){
              CharSequence cs=info.activityInfo.applicationInfo.loadLabel(pm);
              if(cs!=null)appLabel=cs.toString();
            }
          }catch(RuntimeException ignored){}
          String pkgName=info.activityInfo.packageName==null?"":info.activityInfo.packageName;
          double score=scoreAppCandidate(wanted,actLabel,appLabel,pkgName);
          if(score>bestScore){
            bestScore=score;
            bestInfo=info;
          }
        }
        if(bestInfo!=null&&bestScore>=0.78)return launcherIntent(pm,bestInfo);
        return null;
      }
      private Intent launcherIntent(PackageManager pm,ResolveInfo info){
        if(info.activityInfo!=null&&info.activityInfo.packageName!=null){
          Intent pkgLaunch=pm.getLaunchIntentForPackage(info.activityInfo.packageName);
          if(pkgLaunch!=null)return pkgLaunch;
        }
        return new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
          .setClassName(info.activityInfo.packageName,info.activityInfo.name);
      }
      public boolean open(Intent intent){
        if(intent==null)return false;
        try{
          activity.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
          return true;
        }catch(ActivityNotFoundException|SecurityException missing){
          // A stale shortcut or a removed app must not crash or look like a silent failure.
          return false;
        }catch(RuntimeException broken){
          android.util.Log.w("MyraaActions","Intent could not be started: "+broken.getClass().getSimpleName());
          return false;
        }
      }
    },new Contacts() {
      public boolean needsPermission(){
        // The test seam injects its own Contacts, so this branch only runs in the real app.
        // Reading the field here is illegal before the super constructor; read the grant live.
        return activity.checkSelfPermission(Manifest.permission.READ_CONTACTS)!=PackageManager.PERMISSION_GRANTED;
      }
      public List<Recipient> find(String name){
        List<Recipient> found=new ArrayList<>();Set<String> seen=new HashSet<>();
        String escaped=name.replace("\\","\\\\").replace("%","\\%").replace("_","\\_");
        try(Cursor c=activity.getContentResolver().query(Phone.CONTENT_URI,new String[]{Phone.DISPLAY_NAME,Phone.NUMBER,Phone.NORMALIZED_NUMBER},Phone.DISPLAY_NAME+" LIKE ? ESCAPE '\\'",new String[]{"%"+escaped+"%"},Phone.DISPLAY_NAME+" ASC")){
          if(c!=null)while(c.moveToNext()&&found.size()<20){
            String raw=c.getString(2);if(raw==null||raw.isEmpty())raw=c.getString(1);
            String phone=international(raw,activity);if(phone!=null&&seen.add(phone))found.add(new Recipient(c.getString(0),phone));
          }
        }
        List<Recipient> exact=new ArrayList<>();for(Recipient r:found)if(normalize(r.name).equals(normalize(name)))exact.add(r);
        return exact.isEmpty()?found:exact;
      }
    });
    try {
      IntentFilter filter=new IntentFilter(SMS_RECEIPT);
      if(Build.VERSION.SDK_INT>=33)activity.registerReceiver(smsReceiver,filter,Context.RECEIVER_EXPORTED);
      else activity.registerReceiver(smsReceiver,filter);
      smsReceiverRegistered=true;
    } catch(RuntimeException ignored){smsReceiverRegistered=false;}
    this.matcher=new ContactMatcher(activity,new ContactAliasStore(activity.getSharedPreferences("myraa.mobile.v1",0)));
  }
  /** Test seam: injected fakes run with permissions treated as granted. */
  public MobileActions(Activity activity,Result result,Launcher launcher,Contacts contacts){this.activity=activity;this.result=result;this.launcher=launcher;this.contacts=contacts;this.permissionsGranted=true;}
  public void setSpeech(Speech speech){this.speech=speech;}
  public static String normalize(String input){return input==null?"":input.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");}
  private static String international(String raw,Activity activity){
    if(raw==null)return null;String clean=raw.replaceAll("[ ()-]","");if(clean.startsWith("00"))clean="+"+clean.substring(2);
    if(clean.matches("\\+[1-9][0-9]{7,14}"))return clean.substring(1);
    String country="";try{country=activity.getSystemService(TelephonyManager.class).getNetworkCountryIso();}catch(Exception ignored){}
    if(country==null||country.length()!=2){String language=activity.getSharedPreferences("myraa.mobile.v1",0).getString("language","bn-IN");country=language.endsWith("IN")?"IN":"US";}
    String e164=PhoneNumberUtils.formatNumberToE164(raw,country.toUpperCase(Locale.ROOT));return e164==null?null:e164.substring(1);
  }
  /** Digits only, no plus sign, using the device's country for local numbers. */
  private static String numberDigits(String raw,Activity activity){
    if(raw==null)return null;
    String clean=raw.trim().replaceAll("[^0-9+]","");
    if(clean.isEmpty())return null;
    if(clean.startsWith("00"))clean="+"+clean.substring(2);
    if(clean.matches("\\+[1-9][0-9]{7,14}"))return clean.substring(1);
    if(clean.length()>=11&&clean.matches("[1-9][0-9]{7,14}"))return clean;
    String e164=international(raw,activity);
    return e164;
  }
  public static Intent search(String target,String query){
    if(query==null||query.trim().isEmpty()||query.length()>1000)throw new IllegalArgumentException("Say what you want to search for.");
    Uri uri="youtube".equals(target)?Uri.parse("https://www.youtube.com/results").buildUpon().appendQueryParameter("search_query",query.trim()).build():Uri.parse("https://www.google.com/search").buildUpon().appendQueryParameter("q",query.trim()).build();
    return new Intent(Intent.ACTION_VIEW,uri).addCategory(Intent.CATEGORY_BROWSABLE);
  }
  public static Intent web(String raw){
    if(raw==null)throw new IllegalArgumentException("Say which page to open.");
    String value=raw.trim();
    if(value.isEmpty()||value.length()>2048)throw new IllegalArgumentException("Include the full page address.");
    if(!value.matches("(?i)https?://[^\\s]+"))throw new IllegalArgumentException("Only https links can be opened. Give the full address including https://.");
    Uri uri=Uri.parse(value);
    String scheme=uri.getScheme()==null?"":uri.getScheme().toLowerCase(Locale.ROOT);
    String host=uri.getHost()==null?"":uri.getHost().toLowerCase(Locale.ROOT);
    if(!scheme.equals("https")&&!scheme.equals("http"))throw new IllegalArgumentException("Only https links can be opened.");
    if(host.isEmpty()||!host.contains(".")||host.equals("localhost")||host.endsWith(".local")||host.endsWith(".internal"))throw new IllegalArgumentException("That address is not a public web page.");
    if(uri.getUserInfo()!=null)throw new IllegalArgumentException("Links with embedded credentials are not allowed.");
    return new Intent(Intent.ACTION_VIEW,uri).addCategory(Intent.CATEGORY_BROWSABLE);
  }
  private static JSONObject json(Object... values){
    JSONObject value=new JSONObject();
    try{for(int i=0;i<values.length;i+=2)value.put(String.valueOf(values[i]),values[i+1]);}catch(JSONException ignored){}
    return value;
  }
  private static JSONObject status(String status,String message,JSONObject data){
    JSONObject value=new JSONObject();
    try{value.put("status",status).put("message",message);if(data!=null)value.put("data",data);}catch(JSONException ignored){}
    return value;
  }
  private void finish(String id,String status,String message){finish(id,status,message,null);}
  private void finish(String id,String status,String message,JSONObject data){
    // A completed action must never leave a stale dialog or permission waiter behind,
    // otherwise every later action reports "busy" until the app restarts.
    if(id!=null&&id.equals(pendingId)&&!"busy".equals(status)){pending=null;pendingId=null;pendingPhonePermission=null;}
    if(id!=null&&id.equals(chooserId)&&!"busy".equals(status)){if(chooser!=null){try{chooser.dismiss();}catch(RuntimeException ignored){}}chooser=null;chooserId=null;}
    publish(id,status(status,message,data));
  }
  private void publish(String id,JSONObject value){
    completed.put(id,value);while(completed.size()>64)completed.remove(completed.keySet().iterator().next());result.complete(id,value);
  }
  private boolean granted(String permission){return permissionsGranted||activity.checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED;}
  /** Real OS grants only: SIM and call-account data cannot be faked by a test seam. */
  private boolean hasPermission(String permission){return activity.checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED;}
  private void requestCallPermission(String id,Runnable retry){
    if(pending!=null||pendingTorchId!=null){finish(id,"busy","Finish the current permission request first.");return;}
    pendingId=id;pending=retry;pendingPhonePermission=Manifest.permission.CALL_PHONE;
    activity.requestPermissions(new String[]{Manifest.permission.CALL_PHONE},PHONE_REQUEST);
  }
  private void requestSmsPermission(String id,Runnable retry){
    if(pending!=null||pendingTorchId!=null){finish(id,"busy","Finish the current permission request first.");return;}
    pendingId=id;pending=retry;pendingPhonePermission=Manifest.permission.SEND_SMS;
    activity.requestPermissions(new String[]{Manifest.permission.SEND_SMS},PHONE_REQUEST);
  }

  public void execute(String id,String name,String raw){
    if(id==null||!id.matches("[A-Za-z0-9-]{1,80}"))return;
    if(completed.containsKey(id)){result.complete(id,completed.get(id));return;}
    if(!"mobile_action".equals(name)){finish(id,"unsupported","That mobile action is unavailable.");return;}
    try{
      JSONObject args=new JSONObject(raw);String action=args.optString("action");
      if(!gateOpen&&SecureGate.protects(activity,action,args)){
        final String reason="call".equals(action)?"Call "+limit(args.optString("recipient"),60,"this contact"):"Send "+limit(args.optString("app"),20,"the")+" message to "+limit(args.optString("recipient"),60,"this contact");
        SecureGate.ask(activity,reason,new SecureGate.Done(){
          public void allowed(){gateOpen=true;try{execute(id,name,raw);}finally{gateOpen=false;}}
          public void denied(String message){finish(id,"auth_failed",message);}
        });
        return;
      }
      if(ProActions.supports(action)){pro().handle(id,action,args);return;}
      if("open_app".equals(action)){openApp(id,args.optString("app"));return;}
      if("search_youtube".equals(action)||"search_web".equals(action)){
        boolean youtube=action.equals("search_youtube");Intent intent=search(youtube?"youtube":"web",args.optString("query"));String pkg=youtube?"com.google.android.youtube":"com.android.chrome";
        if(launcher.installed(pkg))intent.setPackage(pkg);else if(youtube&&launcher.installed("com.android.chrome"))intent.setPackage("com.android.chrome");
        boolean opened=launcher.open(intent);if(!opened&&intent.getPackage()!=null)opened=launcher.open(new Intent(intent).setPackage(null));
        finish(id,opened?"opened":"unavailable",opened?(youtube?"YouTube":"Browser")+" search opened.":"No app can open this search on this device.");return;
      }
      if("open_url".equals(action)){openUrl(id,args.optString("url"));return;}
      if("play_media".equals(action)){playMedia(id,args);return;}
      if("call".equals(action)){call(id,args.optString("recipient"),args.optString("sim"));return;}
      if("send_message".equals(action)){sendMessage(id,args);return;}
      if("cancel_send".equals(action)){cancelSend(id);return;}
      if("sim_info".equals(action)){simInfo(id);return;}
      if("set_flashlight".equals(action)){setFlashlight(id,args.optBoolean("enabled",false));return;}
      if("open_wifi_settings".equals(action)){openWifiSettings(id);return;}
      if("open_settings_panel".equals(action)){openPanel(id,args.optString("panel"));return;}
      if("set_alarm".equals(action)){setAlarm(id,args.optInt("hour",-1),args.optInt("minute",-1),args.optString("label"));return;}
      if("set_timer".equals(action)){setTimer(id,args.optInt("seconds",-1),args.optString("label"));return;}
      if("create_event".equals(action)){createEvent(id,args);return;}
      if("navigate_to".equals(action)){navigate(id,args.optString("destination"));return;}
      if("share_text".equals(action)){share(id,args.optString("text"));return;}
      if("copy_text".equals(action)){copy(id,args.optString("text"));return;}
      if("media_control".equals(action)){media(id,args.optString("command"));return;}
      if("set_volume".equals(action)){volume(id,args);return;}
      if("device_status".equals(action)){deviceStatus(id);return;}
      if("list_apps".equals(action)){listApps(id);return;}
      if("open_camera".equals(action)){openCamera(id);return;}
      if("lock_screen".equals(action)){lockScreen(id);return;}
      if("install_app".equals(action)){installApp(id,args);return;}
      finish(id,"unsupported","Supported actions: open apps, install/download apps from Play Store, open a web page, search YouTube/web, play a song or video in Spotify, YouTube Music, YouTube, Prime Music, Gaana or JioSaavn, call a number or saved contact (direct call, optional SIM), send WhatsApp/Telegram/Instagram/Messenger/SMS messages after confirmation, flashlight, Wi-Fi and system panels, alarms, timers, calendar events, navigation, share, copy, media and volume control, device status, SIM info, installed apps, lock screen, reminders, notes, notifications, calendar, weather, daily briefing and find-my-phone.");
    }catch(IllegalArgumentException e){finish(id,"invalid",e.getMessage());}catch(Exception e){finish(id,"failed","Android could not complete this action. Nothing was sent.");}
  }

  // ---------------------------------------------------------------- direct calls

  private void call(String id,String recipient,String sim){
    String value=recipient==null?"":recipient.trim();
    if(value.isEmpty()||value.length()>100){finish(id,"invalid","Whom should I call? Give a saved name or a phone number.");return;}
    String digits=numberDigits(value,activity);
    if(digits!=null){placeCall(id,digits,value,sim);return;}
    if(contacts.needsPermission()&&!granted(Manifest.permission.READ_CONTACTS)){
      if(pending!=null||pendingTorchId!=null){finish(id,"busy","Finish the current permission request first.");return;}
      pendingId=id;pending=()->call(id,recipient,sim);
      activity.requestPermissions(new String[]{Manifest.permission.READ_CONTACTS},CONTACTS_REQUEST);return;
    }
    String spoken=NameMatcher.extractSpokenName(value);
    matchPerson(id,spoken.isEmpty()?value:spoken,true,(person)->{
      if(matcher!=null)matcher.rememberAlias(spoken,person.name);
      placeCall(id,person.phone,person.name,sim);
    });
  }

  private void placeCall(String id,String digits,String label,String sim){
    if(!granted(Manifest.permission.CALL_PHONE)){requestCallPermission(id,()->placeCall(id,digits,label,sim));return;}
    List<PhoneAccountHandle> accounts=callAccounts();
    PhoneAccountHandle handle=null;
    int choice=simIndex(sim);
    if(choice>0 && (accounts.isEmpty() || choice>accounts.size())){
      finish(id,"unavailable","I cannot select that SIM. Phone-state access or that account is unavailable. Use the phone’s default call account or choose it in the system dialer.");return;
    }
    if(choice>0){
      handle=accounts.get(Math.min(choice,accounts.size())-1);
    }else if(accounts.size()>1){
      // Always use Android's default SIM automatically unless the user explicitly asked for SIM 1 or SIM 2.
      try{
        TelecomManager telecom=(TelecomManager)activity.getSystemService(Context.TELECOM_SERVICE);
        if(telecom!=null)handle=telecom.getDefaultOutgoingPhoneAccount(PhoneAccount.SCHEME_TEL);
      }catch(RuntimeException ignored){}
    }else if(accounts.size()==1){
      handle=accounts.get(0);
    }
    try{
      Intent intent=new Intent(Intent.ACTION_CALL,Uri.fromParts("tel","+"+digits,null));
      if(handle!=null)intent.putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE,handle);
      // Hand audio over BEFORE dialling: end Live silently, release the
      // mic/focus/mode, disconnect VJ's own Telecom call and pause the wake
      // recognizer, or the carrier call gets no audio either way.
      PhoneCallGuard.prepareOutgoingCall(activity);
      boolean placed=launcher.open(intent);
      if(placed){
        String simNote=accounts.size()>1&&choice>0?" on SIM "+choice:"";
        finish(id,"call_started","Calling "+label+simNote+". The call is being placed now.");
      }else{
        PhoneCallGuard.outgoingCallFailed(activity);
        finish(id,"failed","Android did not start the call. Check the Phone permission and that a dialer app exists.");
      }
    }catch(SecurityException e){
      PhoneCallGuard.outgoingCallFailed(activity);
      finish(id,"permission_required","Allow the Phone permission for Vishal Jarvis so it can place calls directly.");
    }catch(RuntimeException e){
      PhoneCallGuard.outgoingCallFailed(activity);
      finish(id,"failed","Android did not start the call. Nothing was dialled.");
    }
  }

  private int simIndex(String sim){
    String value=normalize(sim);
    if(value.isEmpty()||value.equals("default")||value.equals("any")||value.equals("auto"))return -1;
    String digits=value.replaceAll("[^0-9]","");
    if(digits.isEmpty())return -1;
    try{return Integer.parseInt(digits);}catch(NumberFormatException e){return -1;}
  }

  private List<PhoneAccountHandle> callAccounts(){
    List<PhoneAccountHandle> accounts=new ArrayList<>();
    if(!hasPermission(Manifest.permission.READ_PHONE_STATE))return accounts;
    try{
      TelecomManager telecom=(TelecomManager)activity.getSystemService(Context.TELECOM_SERVICE);
      if(telecom==null)return accounts;
      List<PhoneAccountHandle> found=telecom.getCallCapablePhoneAccounts();
      if(found!=null)accounts.addAll(found);
    }catch(RuntimeException ignored){}
    return accounts;
  }

  private String simLabels(List<PhoneAccountHandle> accounts){
    StringBuilder text=new StringBuilder();
    for(int i=0;i<accounts.size();i++){
      if(i>0)text.append(", ");
      text.append(i+1).append(") ").append(simLabel(accounts.get(i)));
    }
    return text.toString();
  }

  private String simLabel(PhoneAccountHandle handle){
    try{
      TelecomManager telecom=(TelecomManager)activity.getSystemService(Context.TELECOM_SERVICE);
      PhoneAccount account=telecom.getPhoneAccount(handle);
      if(account!=null){
        CharSequence label=account.getLabel();
        if(label!=null&&label.length()>0)return label.toString();
      }
    }catch(RuntimeException ignored){}
    return "SIM "+(handle.getId()==null?"":handle.getId());
  }

  private JSONArray simArray(List<PhoneAccountHandle> accounts){
    JSONArray array=new JSONArray();
    for(int i=0;i<accounts.size();i++)array.put(json("sim",i+1,"label",simLabel(accounts.get(i))));
    return array;
  }

  private void simInfo(String id){
    if(!hasPermission(Manifest.permission.READ_PHONE_STATE)){
      finish(id,"unavailable","SIM details are unavailable without phone-state access. No SIM access request was made.");return;
    }
    List<PhoneAccountHandle> accounts=callAccounts();
    if(accounts.isEmpty()){finish(id,"info","This phone reports no SIM accounts.",json("sims",new JSONArray()));return;}
    finish(id,"info","This phone has "+accounts.size()+" SIM"+(accounts.size()==1?"":"s")+": "+simLabels(accounts)+".",json("sims",simArray(accounts)));
  }

  // ---------------------------------------------------------------- sending

  private void sendMessage(String id,JSONObject args){
    String recipient=args.optString("recipient","").trim();
    String text=args.optString("text","").trim();
    // If confirm=true was sent without repeating recipient/text, dispatch the previously prepared draft.
    if(args.optBoolean("confirm",false)&&(recipient.isEmpty()||text.isEmpty())){confirmSend(id);return;}
    String app=normalize(args.optString("app","whatsapp"));
    if(app.isEmpty())app="whatsapp";
    if(text.isEmpty()||text.length()>16000){finish(id,"invalid","Tell me the complete message to send (up to 16000 characters).");return;}
    if(recipient.isEmpty()||recipient.length()>100){finish(id,"invalid","Whom should I message? Give a saved name, a phone number or the app username.");return;}
    // Direct send by default whenever recipient & text are clear; only draft if confirm was explicitly false.
    boolean direct=!args.has("confirm")||args.optBoolean("confirm",true);
    prepareMessage(id,app,recipient,text,args.optString("sim"),direct);
  }

  private void prepareMessage(String id,String app,String recipient,String text,String sim,boolean direct){
    if(app.equals("sms")){
      resolveTarget(id,recipient,new Target(){
        public void use(String label,String key,String digits){
          if(digits==null){finish(id,"not_found","That contact has no usable phone number.");return;}
          if(direct){sendSms(id,digits,label,text,sim);return;}
          storePending(id,app,label,key,digits,text,sim);
        }
      });
      return;
    }
    if(app.equals("whatsapp")){
      resolveTarget(id,recipient,new Target(){
        public void use(String label,String key,String digits){
          if(digits==null){finish(id,"not_found","That contact has no usable phone number. Give the full number with country code.");return;}
          if(direct){
            pendingSend=json("app",app,"label",label,"key","+"+digits,"digits",digits,"text",text,"sim",sim==null?"":sim,"at",System.currentTimeMillis());
            String pkg=whatsapp();
            if(pkg==null){pendingSend=null;finish(id,"not_installed","WhatsApp is not installed on this phone.");return;}
            dispatchChat(id,app,pkg,label,"whatsapp://send?phone="+digits,text);
            return;
          }
          storePending(id,app,label,"+"+digits,digits,text,sim);
        }
      });
      return;
    }
    String handle=recipient.replaceAll("^@","").trim();
    if(!handle.matches("[A-Za-z0-9._]{2,32}")){
      finish(id,"invalid","For "+appLabel(app)+" I need the exact username (for example @name), not a phone number.");
      return;
    }
    if(direct){
      pendingSend=json("app",app,"label","@"+handle,"key",handle,"digits","","text",text,"sim",sim==null?"":sim,"at",System.currentTimeMillis());
      dispatchChat(id,app,chatPackage(app),"@"+handle,chatDeepLink(app,handle),text);
      return;
    }
    storePending(id,app,"@"+handle,handle,null,text,sim);
  }

  private interface Target { void use(String label,String key,String digits); }

  /** Accepts a phone number or resolves a saved contact name, asking by voice only when truly tied. */
  private void resolveTarget(String id,String recipient,Target target){
    String digits=numberDigits(recipient,activity);
    if(digits!=null){target.use(recipient,recipient,digits);return;}
    if(contacts.needsPermission()&&!granted(Manifest.permission.READ_CONTACTS)){
      if(pending!=null||pendingTorchId!=null){finish(id,"busy","Finish the current permission request first.");return;}
      pendingId=id;pending=()->resolveTarget(id,recipient,target);
      activity.requestPermissions(new String[]{Manifest.permission.READ_CONTACTS},CONTACTS_REQUEST);return;
    }
    String spoken=NameMatcher.extractSpokenName(recipient);
    matchPerson(id,spoken.isEmpty()?recipient:spoken,false,(person)->{
      if(matcher!=null)matcher.rememberAlias(spoken,person.name);
      target.use(person.name,person.name,person.phone);
    });
  }

  private interface PersonUser { void use(Recipient person); }

  /** Phonetic/fuzzy match against the address book. Exact/confident executes directly; ties ask by voice without giant popups. */
  private void matchPerson(String id,String spoken,boolean calling,PersonUser user){
    if(matcher!=null){
      NameMatcher.Decision decision=matcher.match(spoken);
      if("none".equals(decision.verdict)||decision.best==null){
        finish(id,"not_found",calling
          ?"No contact with a phone number matches “"+spoken+"” closely enough. Say the full saved name, a nickname, or the number itself. Nobody was called."
          :"No contact with a phone number matches “"+spoken+"”. Give the full saved name or phone number.");
        return;
      }
      List<Recipient> ranked=new ArrayList<>();
      for(NameMatcher.Candidate c:decision.ranked)ranked.add(new Recipient(c.name,c.phone,c.score));
      Recipient best=new Recipient(decision.best.name,decision.best.phone,decision.best.score);
      if("choose".equals(decision.verdict)){askByVoiceDisambiguation(id,spoken,ranked,calling);return;}
      if("confirm".equals(decision.verdict)){askByVoiceDisambiguation(id,spoken,Collections.singletonList(best),calling);return;}
      announcePerson(best,calling);
      user.use(best);
      return;
    }
    List<Recipient> matches=contacts.find(spoken);
    if(matches.isEmpty()){
      finish(id,"not_found",calling
        ?"No contact with a phone number matches “"+spoken+"”. Say the full saved name or the number itself."
        :"No contact with a phone number matches “"+spoken+"”. Give the full number with country code.");
      return;
    }
    if(matches.size()==1){
      Recipient person=matches.get(0);
      if(person.score>=NameMatcher.AUTO_SCORE){announcePerson(person,calling);user.use(person);}
      else askByVoiceDisambiguation(id,spoken,Collections.singletonList(person),calling);
      return;
    }
    askByVoiceDisambiguation(id,spoken,matches,calling);
  }

  private void announcePerson(Recipient person,boolean calling){
    if(speech==null)return;
    try{speech.speak(calling?"Calling "+person.name:"Message for "+person.name);}catch(RuntimeException ignored){}
  }

  /** Returns top 1–4 genuine matches so Jarvis asks concisely by voice instead of blocking with a 12-item popup dialog. */
  private void askByVoiceDisambiguation(String id,String spoken,List<Recipient> matches,boolean calling){
    int limit=Math.min(4,matches.size());
    JSONArray candidates=new JSONArray();
    StringBuilder names=new StringBuilder();
    for(int i=0;i<limit;i++){
      Recipient r=matches.get(i);
      candidates.put(json("name",r.name,"phone","+"+r.phone));
      if(i>0)names.append(i==limit-1?" or ":", ");
      names.append(r.name);
    }
    String message=limit==1
      ?"Did you mean "+names+" for “"+spoken+"”? Ask the user briefly by voice before "+(calling?"calling. Nobody was called yet.":"sending. Nothing was sent yet.")
      :"Multiple close contacts match “"+spoken+"”: "+names+". Ask the user briefly by voice which exact saved name they want, then retry with that exact name. "+(calling?"Nobody was called yet.":"Nothing was sent yet.");
    finish(id,"needs_disambiguation",message,json("spoken",spoken,"candidates",candidates));
  }

  private void storePending(String id,String app,String label,String key,String digits,String text,String sim){
    pendingSend=json("app",app,"label",label,"key",key,"digits",digits==null?"":digits,"text",text,"sim",sim==null?"":sim,"at",System.currentTimeMillis());
    String preview=text.length()>120?text.substring(0,120)+"…":text;
    finish(id,"needs_confirmation","Ready to send to "+label+" on "+appLabel(app)+": “"+preview+"”. Say “send” to confirm, or “cancel”.",
      json("pending",json("app",app,"label",label,"text",text)));
  }

  private void confirmSend(String id){
    JSONObject pendingMessage=pendingSend;
    if(pendingMessage==null){finish(id,"nothing_pending","There is no prepared message. Tell me whom to message and what to say first.");return;}
    if(System.currentTimeMillis()-pendingMessage.optLong("at",0)>PENDING_TTL){
      pendingSend=null;finish(id,"expired","That prepared message expired. Tell me the message again.");return;
    }
    String app=pendingMessage.optString("app"),label=pendingMessage.optString("label");
    String text=pendingMessage.optString("text"),sim=pendingMessage.optString("sim");
    String digits=pendingMessage.optString("digits"),key=pendingMessage.optString("key");
    if(app.equals("sms")){pendingSend=null;sendSms(id,digits,label,text,sim);return;}
    if(app.equals("whatsapp")){
      String pkg=whatsapp();
      if(pkg==null){finish(id,"not_installed","WhatsApp is not installed on this phone.");return;}
      dispatchChat(id,app,pkg,label,"whatsapp://send?phone="+digits,text);return;
    }
    dispatchChat(id,app,chatPackage(app),label,chatDeepLink(app,key),text);
  }

  private String appLabel(String app){
    if(app.equals("sms"))return "SMS";
    if(app.equals("whatsapp"))return "WhatsApp";
    if(app.equals("telegram"))return "Telegram";
    if(app.equals("instagram"))return "Instagram";
    if(app.equals("messenger"))return "Messenger";
    return appLabelStatic(app);
  }

  private String chatPackage(String app){
    if(app.equals("telegram"))return launcher.installed("org.telegram.messenger")?"org.telegram.messenger":"org.telegram.plus";
    if(app.equals("instagram"))return "com.instagram.android";
    if(app.equals("messenger"))return "com.facebook.orca";
    return "";
  }

  private String chatDeepLink(String app,String handle){
    if(app.equals("telegram"))return "tg://resolve?domain="+Uri.encode(handle);
    if(app.equals("instagram"))return "https://ig.me/m/"+Uri.encode(handle);
    if(app.equals("messenger"))return "https://m.me/"+Uri.encode(handle);
    return null;
  }

  private void dispatchChat(String id,String app,String pkg,String label,String deepLink,String text){
    if(pkg==null||pkg.isEmpty()||!launcher.installed(pkg)){finish(id,"not_installed",appLabel(app)+" is not installed on this phone.");return;}
    MessageAutomationService service=MessageAutomationService.get();
    if(service==null){
      finish(id,"permission_required","To send directly in "+appLabel(app)+" I need the “Vishal Jarvis message sender” accessibility service. Enable it in Android Settings → Accessibility (Android may ask you to allow restricted settings first), then say “send” again.",json("needsAccessibility",true));
      return;
    }
    final String appName=appLabel(app);
    service.send(pkg,deepLink,label,text,(status,message)->{
      if("sent".equals(status)){
        pendingSend=null;
        finish(id,"sent","Sent to "+label+" on "+appName+".");
      }else if("sent_unverified".equals(status)){
        pendingSend=null;
        finish(id,"sent_unverified",message);
      }else if("cancelled".equals(status)||"timeout".equals(status)||"busy".equals(status)){
        finish(id,status,message);
      }else{
        finish(id,"failed",message);
      }
    });
  }

  private void sendSms(String id,String digits,String label,String text,String sim){
    if(!granted(Manifest.permission.SEND_SMS)){requestSmsPermission(id,()->sendSms(id,digits,label,text,sim));return;}
    try{
      SmsManager manager=SmsManager.getDefault();
      int subscription=subscriptionForSim(sim);
      if(simIndex(sim)>0 && subscription<0){
        finish(id,"unavailable","Cannot select that SIM for SMS without phone-state access. Nothing was sent.");return;
      }
      if(subscription>=0){
        SmsManager picked=activity.getSystemService(SmsManager.class);
        if(picked!=null&&Build.VERSION.SDK_INT>=31)manager=picked.createForSubscriptionId(subscription);
        else if(Build.VERSION.SDK_INT>=22)manager=SmsManager.getSmsManagerForSubscriptionId(subscription);
      }
      Intent receipt=new Intent(SMS_RECEIPT).setPackage(activity.getPackageName())
        .putExtra("token",smsToken).putExtra("id",id).putExtra("to",digits);
      PendingIntent sent=PendingIntent.getBroadcast(activity,Math.abs((id+"sms").hashCode()),receipt,
        PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
      ArrayList<String> parts=manager.divideMessage(text);
      if(parts.size()>1){
        ArrayList<PendingIntent> receipts=new ArrayList<>();
        for(int i=0;i<parts.size();i++)receipts.add(sent);
        manager.sendMultipartTextMessage("+"+digits,null,parts,receipts,null);
      }else{
        manager.sendTextMessage("+"+digits,null,text,sent,null);
      }
      String simNote=simIndex(sim)>0?" on SIM "+simIndex(sim):"";
      finish(id,"sms_queued","SMS to "+label+simNote+" handed to Android to send.");
    }catch(SecurityException e){
      finish(id,"permission_required","Allow the SMS permission for Vishal Jarvis so it can send messages.");
    }catch(RuntimeException e){
      finish(id,"failed","Android refused the SMS. Nothing was sent.");
    }
  }

  private int subscriptionForSim(String sim){
    int index=simIndex(sim);
    if(index<1||!hasPermission(Manifest.permission.READ_PHONE_STATE))return -1;
    try{
      SubscriptionManager manager=(SubscriptionManager)activity.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
      if(manager==null)return -1;
      List<SubscriptionInfo> active=manager.getActiveSubscriptionInfoList();
      if(active==null||active.size()<index)return -1;
      return active.get(index-1).getSubscriptionId();
    }catch(RuntimeException ignored){return -1;}
  }

  private void cancelSend(String id){
    boolean had=pendingSend!=null;
    pendingSend=null;
    if(MessageAutomationService.get()!=null)MessageAutomationService.get().cancel("Sending cancelled.");
    finish(id,had?"cancelled":"nothing_pending",had?"Cancelled. Nothing was sent.":"There was nothing waiting to send.");
  }
  public void cancelPendingSend(){pendingSend=null;}

  // ---------------------------------------------------------------- other actions

  private void openUrl(String id,String url){
    Intent intent=web(url);boolean opened=launcher.open(intent);
    finish(id,opened?"opened":"unavailable",opened?"Opened the link in your browser.":"No browser could open that link.");
  }
  static String resolvePlayerKey(String raw){
    String v=normalize(raw);
    if(v.isEmpty())return "";
    if(PLAYERS.containsKey(v))return v;
    if(v.equals("youtube music")||v.equals("yt music")||v.equals("youtubemusic")||v.contains("ইউটিউব মিউজিক")||v.contains("ইউ টিউব মিউজিক")||v.contains("यूट्यूब म्यूजिक"))return "youtube_music";
    if(v.equals("spotify")||v.contains("স্পটিফাই")||v.contains("स्पॉटिफ़ाई"))return "spotify";
    if(v.equals("youtube")||v.equals("you tube")||v.contains("ইউটিউব")||v.contains("यूट्यूब"))return "youtube";
    if(v.equals("prime music")||v.equals("amazon music")||v.equals("amazon prime music"))return "prime_music";
    if(v.equals("gaana")||v.contains("গানা")||v.contains("गाना"))return "gaana";
    if(v.equals("jiosaavn")||v.equals("jio saavn")||v.equals("saavn")||v.contains("জিওসাভন"))return "jiosaavn";
    return v;
  }

  static String resolvePlayPackage(String rawName){
    if(rawName==null)return null;
    String key=appQuery(rawName);
    if(KNOWN_PLAY_PACKAGES.containsKey(key))return KNOWN_PLAY_PACKAGES.get(key);
    return null;
  }

  private void installApp(String id,JSONObject args){
    String raw=limit(args.optString("app",args.optString("query","")),100,"").trim();
    if(raw.isEmpty()){finish(id,"invalid","কোন অ্যাপটা প্লে স্টোর থেকে ডাউনলোড করতে হবে বলো।");return;}
    String displayName=appQuery(raw);
    if(displayName.isEmpty())displayName=raw;
    final String targetApp=displayName;
    String knownPkg=resolvePlayPackage(targetApp);
    if((knownPkg!=null&&launcher.installed(knownPkg))||launcher.app(targetApp)!=null){
      finish(id,"already_installed",targetApp+" আগে থেকেই তোমার ফোনে ইনস্টল করা আছে।",json("app",targetApp,"package",knownPkg==null?"":knownPkg));
      return;
    }
    boolean playStoreInstalled=launcher.installed("com.android.vending");
    MessageAutomationService svc=MessageAutomationService.get();
    if(svc!=null&&playStoreInstalled){
      svc.installFromPlayStore(targetApp,knownPkg,(st,msg)->finish(id,st,msg,json("app",targetApp,"package",knownPkg==null?"":knownPkg)));
      return;
    }
    String marketUri=knownPkg!=null
      ?"market://details?id="+Uri.encode(knownPkg)
      :"market://search?q="+Uri.encode(displayName)+"&c=apps";
    Intent market=new Intent(Intent.ACTION_VIEW,Uri.parse(marketUri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
    if(playStoreInstalled)market.setPackage("com.android.vending");
    boolean opened=launcher.open(market);
    if(!opened){
      String webUri=knownPkg!=null
        ?"https://play.google.com/store/apps/details?id="+Uri.encode(knownPkg)
        :"https://play.google.com/store/search?q="+Uri.encode(displayName)+"&c=apps";
      opened=launcher.open(new Intent(Intent.ACTION_VIEW,Uri.parse(webUri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
    if(opened){
      String hint=svc==null?" অটোমেটিক Install ক্লিক করার জন্য Settings → Permissions থেকে Accessibility অন করে রাখো।":"";
      finish(id,"opened","প্লে স্টোরে "+displayName+" খুলে দিয়েছি।"+hint,json("app",displayName,"package",knownPkg==null?"":knownPkg));
    }else{
      finish(id,"unavailable","Google Play Store খোলা যায়নি।");
    }
  }

  private void playMedia(String id,JSONObject args){
    String query=limit(args.optString("query"),200,""),app=resolvePlayerKey(args.optString("app"));
    if(query.isEmpty()){finish(id,"invalid","Say the song, video or channel to play, for example “play Millionaire on Spotify”.");return;}
    if(!app.isEmpty()&&!PLAYERS.containsKey(app)){
      finish(id,"invalid","Music apps I can start: "+playerNames()+". Say one of them, or just name a song and I will use the best match.");return;
    }
    if(app.isEmpty()){
      for(String candidate:PLAYER_ORDER){
        if(!launcher.installed(PLAYERS.get(candidate)))continue;
        if(play(id,candidate,query))return;
      }
      Intent webSearch=search("youtube",query);
      if(launcher.installed("com.google.android.youtube"))webSearch.setPackage("com.google.android.youtube");
      boolean opened=launcher.open(webSearch);
      finish(id,opened?"search_opened":"unavailable",opened
        ?"No music app could start directly, so I opened a YouTube search for “"+query+"”. Install Spotify, YouTube Music, Prime Music or Gaana for direct playback."
        :"No music app is installed and no browser could open a search.",json("guidance","install_music_app"));
      return;
    }
    if(!launcher.installed(PLAYERS.get(app))){
      finish(id,"not_installed",appLabel(app)+" is not installed on this phone. Ask me to download it from Play Store if you want.",json("guidance","install_music_app"));
      return;
    }
    play(id,app,query);
  }
  /** True when a player accepted the query. Reports a direct start and a search-screen open differently. */
  private boolean play(String id,String app,String query){
    String pkg=PLAYERS.get(app);
    Intent browse=browseIntent(app,query);
    if(browse!=null&&launcher.open(browse)){
      if(MessageAutomationService.get()!=null&&("spotify".equals(app)||"youtube_music".equals(app))){
        MessageAutomationService.get().assistMediaPlayback(pkg,query);
      }
      finish(id,"play_started",appLabel(app)+"-এ “"+query+"” বাজানো শুরু করছি।"+playHint(app),json("player",appLabel(app),"query",query,"mode","direct"));
      return true;
    }
    Intent fallback=searchScreen(app,query);
    if(fallback!=null&&launcher.open(fallback)){
      if(MessageAutomationService.get()!=null&&("spotify".equals(app)||"youtube_music".equals(app))){
        MessageAutomationService.get().assistMediaPlayback(pkg,query);
      }
      finish(id,"play_started",appLabel(app)+"-এ “"+query+"” খুলে বাজানোর চেষ্টা করছি।",json("player",appLabel(app),"query",query,"mode","search"));
      return true;
    }
    return false;
  }
  private static String playHint(String app){
    if(app.equals("gaana")||app.equals("jiosaavn"))return " If nothing starts, open the app once and try again.";
    return "";
  }
  /** Android's standard media-browse intent, pinned to one player for direct auto-playback. */
  private Intent browseIntent(String app,String query){
    String pkg=PLAYERS.get(app);
    Intent universal=new Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
      .putExtra(MediaStore.EXTRA_MEDIA_FOCUS,"vnd.android.cursor.item/*")
      .putExtra(MediaStore.EXTRA_MEDIA_TITLE,query)
      .putExtra(SearchManager.QUERY,query)
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
    if(pkg!=null&&!pkg.isEmpty())universal.setPackage(pkg);
    if(universal.resolveActivity(activity.getPackageManager())!=null)return universal;

    Intent audio=new Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
      .putExtra(MediaStore.EXTRA_MEDIA_FOCUS,MediaStore.Audio.Media.ENTRY_CONTENT_TYPE)
      .putExtra(MediaStore.EXTRA_MEDIA_TITLE,query)
      .putExtra(SearchManager.QUERY,query)
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
    if(pkg!=null&&!pkg.isEmpty())audio.setPackage(pkg);
    return audio.resolveActivity(activity.getPackageManager())==null?null:audio;
  }
  /** The player's own search screen, used only when it cannot start playback directly. */
  private Intent searchScreen(String app,String query){
    String encoded=Uri.encode(query);
    if(app.equals("spotify"))return new Intent(Intent.ACTION_VIEW,Uri.parse("https://open.spotify.com/search/"+encoded)).setPackage(PLAYERS.get(app)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
    if(app.equals("youtube_music"))return new Intent(Intent.ACTION_VIEW,Uri.parse("https://music.youtube.com/search?q="+encoded)).setPackage(PLAYERS.get(app)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
    if(app.equals("youtube"))return new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.youtube.com/results").buildUpon().appendQueryParameter("search_query",query).build()).setPackage(PLAYERS.get(app)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
    if(app.equals("gaana"))return new Intent(Intent.ACTION_VIEW,Uri.parse("https://gaana.com/search/"+encoded)).setPackage(PLAYERS.get(app)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
    if(app.equals("jiosaavn"))return new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.jiosaavn.com/search/"+encoded)).setPackage(PLAYERS.get(app)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
    return null;
  }
  private static String playerNames(){
    StringBuilder names=new StringBuilder();
    for(String key:PLAYER_ORDER){if(names.length()>0)names.append(", ");names.append(appLabelStatic(key));}
    return names.toString();
  }
  private static String appLabelStatic(String app){
    if(app.equals("youtube"))return "YouTube";
    if(app.equals("youtube_music"))return "YouTube Music";
    if(app.equals("spotify"))return "Spotify";
    if(app.equals("prime_music"))return "Amazon Prime Music";
    if(app.equals("gaana"))return "Gaana";
    if(app.equals("jiosaavn"))return "JioSaavn";
    return app;
  }
  private void openCamera(String id){
    boolean opened=launcher.open(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA));
    finish(id,opened?"opened":"unavailable",opened?"Camera opened.":"This device has no camera app available.");
  }
  private void setFlashlight(String id,boolean enabled){
    if(!granted(Manifest.permission.CAMERA)){
      if(pending!=null||pendingTorchId!=null){finish(id,"busy","Finish the current permission request first.");return;}
      pendingTorchId=id;pendingTorchState=enabled;activity.requestPermissions(new String[]{Manifest.permission.CAMERA},TORCH_REQUEST);return;
    }
    applyFlashlight(id,enabled);
  }
  private void applyFlashlight(String id,boolean enabled){
    try{
      CameraManager manager=(CameraManager)activity.getSystemService(Context.CAMERA_SERVICE);String cameraId=null;
      for(String candidate:manager.getCameraIdList())if(manager.getCameraCharacteristics(candidate).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE)==Boolean.TRUE){cameraId=candidate;break;}
      if(cameraId==null){finish(id,"unavailable","এই ফোনে Flashlight হার্ডওয়্যার পাওয়া যায়নি।");return;}
      manager.setTorchMode(cameraId,enabled);finish(id,"torch_changed",enabled?"Flashlight অন করেছি।":"Flashlight বন্ধ করেছি।");
    }catch(SecurityException e){finish(id,"permission_required","Flashlight ব্যবহারের জন্য Camera permission দিতে হবে।");}
    catch(Exception e){finish(id,"failed","Flashlight পরিবর্তন করা যায়নি। অন্য কোনো অ্যাপ ক্যামেরা ব্যবহার করছে কি না দেখো।");}
  }
  private void openWifiSettings(String id){
    Intent intent=Build.VERSION.SDK_INT>=29?new Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY):new Intent(Settings.ACTION_WIFI_SETTINGS);
    boolean opened=launcher.open(intent);if(!opened&&Build.VERSION.SDK_INT>=29)opened=launcher.open(new Intent(Settings.ACTION_WIFI_SETTINGS));finish(id,opened?"settings_opened":"unavailable",opened?"Wi-Fi ও Internet প্যানেল খুলেছি। Android-এর নিয়মে এখানে Wi-Fi সুইচটি তোমাকেই অন করতে হবে।":"এই ফোনে Wi-Fi সেটিংস খোলা যায়নি।");
  }
  private void lockScreen(String id){
    if(Build.VERSION.SDK_INT<28){
      finish(id,"unavailable","এই Android ভার্সনে স্ক্রিন লক সাপোর্ট করে না।");
      return;
    }
    MessageAutomationService svc=MessageAutomationService.get();
    if(svc==null){
      finish(id,"permission_required","ফোন লক করার জন্য Settings → Permissions থেকে Accessibility (Vishal Jarvis message sender) অন করুন।");
      return;
    }
    boolean ok=false;
    try{
      ok=svc.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN);
    }catch(RuntimeException ignored){}
    finish(id,ok?"locked":"failed",ok?"ফোন লক করে দিয়েছি।":"ফোন লক করা যায়নি।");
  }
  private void goHomeScreen(String id){
    boolean ok=false;
    MessageAutomationService svc=MessageAutomationService.get();
    if(svc!=null){
      try{ok=svc.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME);}catch(RuntimeException ignored){}
    }
    Intent home=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
      .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
    boolean launched=launcher.open(home);
    ok=ok||launched;
    finish(id,ok?"opened":"unavailable",ok?"হোম স্ক্রিনে নিয়ে এসেছি।":"হোম স্ক্রিনে যাওয়া যায়নি।",json("panel","home"));
  }
  private void openPanel(String id,String raw){
    String panel=normalize(raw);
    Intent intent;
    if(panel.equals("bluetooth"))intent=new Intent(Settings.ACTION_BLUETOOTH_SETTINGS);
    else if(panel.equals("sound"))intent=new Intent(Settings.ACTION_SOUND_SETTINGS);
    else if(panel.equals("display"))intent=new Intent(Settings.ACTION_DISPLAY_SETTINGS);
    else if(panel.equals("battery"))intent=new Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS);
    else if(panel.equals("location"))intent=new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS);
    else if(panel.equals("apps"))intent=new Intent(Settings.ACTION_APPLICATION_SETTINGS);
    else if(panel.equals("notifications"))intent=new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,activity.getPackageName());
    else if(panel.equals("data"))intent=new Intent(Settings.ACTION_DATA_USAGE_SETTINGS);
    else if(panel.equals("airplane"))intent=new Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS);
    else if(panel.equals("accessibility"))intent=new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
    else if(panel.equals("nfc"))intent=new Intent(Settings.ACTION_NFC_SETTINGS);
    else if(panel.equals("wifi")){openWifiSettings(id);return;}
    else if(panel.equals("home")||panel.equals("homescreen")||panel.equals("home_screen")||panel.equals("home screen")||panel.equals("launcher")){goHomeScreen(id);return;}
    else intent=new Intent(Settings.ACTION_SETTINGS);
    boolean opened=launcher.open(intent);
    finish(id,opened?"settings_opened":"unavailable",opened?"Opened the "+panel+" settings. Android does not let this app change that switch silently, so tap the control yourself.":"This device could not open those settings.");
  }
  private void setAlarm(String id,int hour,int minute,String label){
    if(hour<0||hour>23||minute<0||minute>59){finish(id,"invalid","Say the alarm time on a 24-hour clock, for example 07:30.");return;}
    Intent intent=new Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR,hour).putExtra(AlarmClock.EXTRA_MINUTES,minute)
      .putExtra(AlarmClock.EXTRA_SKIP_UI,false).putExtra(AlarmClock.EXTRA_MESSAGE,limit(label,80,"Vishal Jarvis"));
    boolean opened=launcher.open(intent);
    finish(id,opened?"alarm_opened":"unavailable",opened?String.format(Locale.US,"Alarm editor opened for %02d:%02d. Confirm it in your clock app.",hour,minute):"This device has no alarm app that accepts new alarms.");
  }
  private void setTimer(String id,int seconds,String label){
    if(seconds<1||seconds>86400){finish(id,"invalid","Say a timer between 1 second and 24 hours.");return;}
    Intent intent=new Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH,seconds)
      .putExtra(AlarmClock.EXTRA_SKIP_UI,false).putExtra(AlarmClock.EXTRA_MESSAGE,limit(label,80,"Vishal Jarvis"));
    boolean opened=launcher.open(intent);
    finish(id,opened?"timer_opened":"unavailable",opened?"Timer editor opened for "+seconds+" seconds. Confirm it in your clock app.":"This device has no timer app that accepts new timers.");
  }
  private void createEvent(String id,JSONObject args){
    String title=limit(args.optString("title"),200,"");
    if(title.isEmpty()){finish(id,"invalid","Say the event title.");return;}
    long begin=args.optLong("beginTime",0),end=args.optLong("endTime",0);
    long now=System.currentTimeMillis();
    if(begin<=0){finish(id,"invalid","Give the event start as a Unix timestamp in milliseconds.");return;}
    if(begin<now-366L*24*3600*1000||begin>now+5L*366*24*3600*1000){finish(id,"invalid","That event date is outside the supported range.");return;}
    if(end<=begin)end=begin+3600000L;
    if(end-begin>7L*24*3600*1000){finish(id,"invalid","Events longer than seven days are not supported.");return;}
    Intent intent=new Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
      .putExtra(CalendarContract.Events.TITLE,title).putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME,begin)
      .putExtra(CalendarContract.EXTRA_EVENT_END_TIME,end).putExtra(CalendarContract.Events.EVENT_LOCATION,limit(args.optString("location"),200,""))
      .putExtra(CalendarContract.Events.DESCRIPTION,limit(args.optString("description"),1000,""));
    boolean opened=launcher.open(intent);
    finish(id,opened?"event_opened":"unavailable",opened?"Calendar editor opened. Review the event and tap Save; nothing was added yet.":"This device has no calendar app that accepts new events.");
  }
  private void navigate(String id,String destination){
    String target=limit(destination,300,"");
    if(target.isEmpty()){finish(id,"invalid","Say where you want to go.");return;}
    Intent intent=new Intent(Intent.ACTION_VIEW,Uri.parse("geo:0,0?q="+Uri.encode(target)));
    boolean opened=launcher.open(intent);
    if(!opened){opened=launcher.open(web("https://www.google.com/maps/search/?api=1&query="+Uri.encode(target)));}
    finish(id,opened?"navigated":"unavailable",opened?"Maps opened for "+target+". Start navigation when you are ready.":"No maps app or browser could handle that destination.");
  }
  private void share(String id,String text){
    String body=limit(text,16000,"");
    if(body.isEmpty()){finish(id,"invalid","There is nothing to share.");return;}
    Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,body);
    boolean opened=launcher.open(Intent.createChooser(send,"Share with"));
    finish(id,opened?"shared":"unavailable",opened?"Android share sheet opened. Choose the app yourself.":"No app can share text on this device.");
  }
  private void copy(String id,String text){
    String body=limit(text,16000,"");
    if(body.isEmpty()){finish(id,"invalid","There is nothing to copy.");return;}
    try{
      ClipboardManager clipboard=(ClipboardManager)activity.getSystemService(Context.CLIPBOARD_SERVICE);
      clipboard.setPrimaryClip(ClipData.newPlainText("Vishal Jarvis",body));
      finish(id,"copied","Copied to the clipboard.");
    }catch(RuntimeException e){finish(id,"failed","Android blocked clipboard access.");}
  }
  private void media(String id,String command){
    String value=normalize(command);int key;
    if(value.equals("play_pause")||value.equals("play")||value.equals("pause")||value.equals("toggle"))key=KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
    else if(value.equals("next"))key=KeyEvent.KEYCODE_MEDIA_NEXT;
    else if(value.equals("previous")||value.equals("prev"))key=KeyEvent.KEYCODE_MEDIA_PREVIOUS;
    else {finish(id,"invalid","Media command must be play_pause, next or previous.");return;}
    try{
      AudioManager audio=(AudioManager)activity.getSystemService(Context.AUDIO_SERVICE);
      long now=SystemClock.uptimeMillis();
      audio.dispatchMediaKeyEvent(new KeyEvent(now,now,KeyEvent.ACTION_DOWN,key,0));
      audio.dispatchMediaKeyEvent(new KeyEvent(now,now,KeyEvent.ACTION_UP,key,0));
      finish(id,"media_sent","Sent the media "+value.replace('_',' ')+" key. If nothing changes, start playback in your music app first.");
    }catch(RuntimeException e){finish(id,"failed","Android blocked the media key. Nothing was changed.");}
  }
  private void volume(String id,JSONObject args){
    try{
      AudioManager audio=(AudioManager)activity.getSystemService(Context.AUDIO_SERVICE);
      int max=audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC),current=audio.getStreamVolume(AudioManager.STREAM_MUSIC);
      int target=current;
      if(args.has("level")){
        double percent=args.optDouble("level",-1);if(percent<0||percent>100){finish(id,"invalid","Volume level must be between 0 and 100.");return;}
        target=(int)Math.round(max*percent/100.0);
      }else if(args.has("direction")){
        String direction=normalize(args.optString("direction"));
        int step=Math.max(1,max/10);target=current+(direction.equals("down")||direction.equals("lower")?-step:step);
      }else{finish(id,"invalid","Say the volume level or whether to raise or lower it.");return;}
      target=Math.max(0,Math.min(max,target));
      audio.setStreamVolume(AudioManager.STREAM_MUSIC,target,0);
      int percent=max==0?0:(int)Math.round(target*100.0/max);
      finish(id,"volume_changed","Media volume is now "+percent+"%.",json("level",percent));
    }catch(RuntimeException e){finish(id,"failed","Android blocked the volume change. Do Not Disturb may be limiting it.");}
  }
  private void deviceStatus(String id){
    JSONObject data=new JSONObject();
    try{
      long nowMs=System.currentTimeMillis();
      java.util.TimeZone tz=java.util.TimeZone.getDefault();
      String time12h=MobileTools.formatTime12h(nowMs,tz);
      String time24h=MobileTools.formatTime24h(nowMs,tz);
      String timeBn=MobileTools.formatTimeBn(nowMs,tz);
      String dateFull=MobileTools.formatDateFull(nowMs,tz);
      data.put("time12h",time12h);
      data.put("time24h",time24h);
      data.put("timeBn",timeBn);
      data.put("date",dateFull);
      data.put("timezone",tz.getID());
      data.put("epochMs",nowMs);
      Intent battery=activity.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
      int level=battery==null?-1:battery.getIntExtra(BatteryManager.EXTRA_LEVEL,-1);
      int scale=battery==null?-1:battery.getIntExtra(BatteryManager.EXTRA_SCALE,-1);
      int state=battery==null?0:battery.getIntExtra(BatteryManager.EXTRA_STATUS,BatteryManager.BATTERY_STATUS_UNKNOWN);
      int percent=level>=0&&scale>0?(int)Math.round(level*100.0/scale):-1;
      data.put("batteryPercent",percent);
      data.put("charging",state==BatteryManager.BATTERY_STATUS_CHARGING||state==BatteryManager.BATTERY_STATUS_FULL);
      ConnectivityManager cm=(ConnectivityManager)activity.getSystemService(Context.CONNECTIVITY_SERVICE);
      Network active=cm==null?null:cm.getActiveNetwork();NetworkCapabilities capabilities=active==null?null:cm.getNetworkCapabilities(active);
      String network="offline";
      if(capabilities!=null){
        if(capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))network="wifi";
        else if(capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR))network="mobile data";
        else if(capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))network="ethernet";
        else if(capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN))network="vpn";
        else network="connected";
      }
      data.put("network",network);
      StatFs storage=new StatFs(activity.getFilesDir().getAbsolutePath());
      data.put("freeStorageMb",storage.getAvailableBytes()/(1024*1024));
      AudioManager audio=(AudioManager)activity.getSystemService(Context.AUDIO_SERVICE);
      int max=audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
      data.put("mediaVolumePercent",max==0?0:(int)Math.round(audio.getStreamVolume(AudioManager.STREAM_MUSIC)*100.0/max));
      data.put("sims",callAccounts().size());
      data.put("device",Build.MANUFACTURER+" "+Build.MODEL);
      data.put("android",Build.VERSION.RELEASE);
      data.put("sdk",Build.VERSION.SDK_INT);
      data.put("appVersion",BuildInfo.VERSION);
      StringBuilder summary=new StringBuilder();
      summary.append("Current local time: ").append(time12h).append(" (").append(time24h).append(", ").append(timeBn).append("), ").append(dateFull).append(". ");
      summary.append("Battery ").append(percent<0?"unknown":percent+"%").append(data.optBoolean("charging")?", charging":"").append(". ");
      summary.append("Network: ").append(network).append(". ");
      summary.append("Free storage: ").append(data.opt("freeStorageMb")).append(" MB. ");
      summary.append("Media volume: ").append(data.opt("mediaVolumePercent")).append("%. ");
      summary.append("SIMs: ").append(callAccounts().size()).append(". ");
      summary.append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append(", Android ").append(Build.VERSION.RELEASE).append('.');
      finish(id,"info",summary.toString(),data);
    }catch(Exception e){finish(id,"failed","Android did not return device status.");}
  }
  private void listApps(String id){
    try{
      PackageManager pm=activity.getPackageManager();
      Intent main=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
      Set<String> seen=new TreeSet<>();
      for(ResolveInfo info:pm.queryIntentActivities(main,0)){
        if(!info.activityInfo.exported)continue;
        String label=normalize(info.loadLabel(pm).toString());
        if(!label.isEmpty())seen.add(label);
        if(seen.size()>=MAX_APPS)break;
      }
      JSONArray apps=new JSONArray();
      for(String label:seen)apps.put(label);
      int count=apps.length();
      finish(id,"apps","Found "+count+" launchable apps on this device.",json("apps",apps));
    }catch(Exception e){finish(id,"failed","Android did not return the installed app list.");}
  }
  private static String limit(String value,int max,String fallback){
    String trimmed=value==null?"":value.trim();
    if(trimmed.isEmpty())return fallback;
    return trimmed.length()>max?trimmed.substring(0,max):trimmed;
  }
  /** "ইউটিউব খোলো", "ফিজিক্সওয়ালা অ্যাপটি", "the YouTube app" and "my calculator" all become the clean app query. */
  static String appQuery(String raw){
    String name=normalize(raw).replaceAll("^[\"'“”]|[\"'“”]$","").replaceAll("\\s+"," ").trim();
    for(String[] alias:APP_ALIASES)if(normalize(alias[0]).equals(name))return alias[1];
    name=name
      .replaceAll("^(?:the|a|an|my|আমার|এই|ওই)\\s+","")
      .replaceAll("\\s+(?:app|application)$","")
      .replaceAll("\\s*(?:অ্যাপটি|অ্যাপটা|অ্যাপ|এপটি|এপটা|এপ|ऐप|एप)$","")
      .replaceAll("(?:টি|টা)$","")
      .replaceAll("\\s+"," ").trim();
    for(String[] alias:APP_ALIASES)if(normalize(alias[0]).equals(name))return alias[1];
    return name;
  }

  /**
   * Scores how strongly a user's spoken app query matches an installed Android app across:
   * exact label (including 1-2 char labels like "PW", "X", "Vi"), space-stripped label,
   * acronyms/initials ("Physics Wallah" <-> "PW"), applicationInfo label, package-name segments
   * ("xyz.penpencil.physicswala"), Bengali->English transliteration, phonetic keys, and fuzzy edit similarity.
   */
  static double scoreAppCandidate(String rawQuery,String activityLabel,String applicationLabel,String packageName){
    String q=appQuery(rawQuery);
    if(q.isEmpty())return 0.0;
    String qCompact=q.replaceAll("[^\\p{L}\\p{N}]","");
    String qInitials=initialsOf(q);
    Set<String> qVariants=new LinkedHashSet<>();
    qVariants.add(q);
    if(!qCompact.isEmpty())qVariants.add(qCompact);
    for(String v:BengaliPhonetics.latinVariants(q)){
      String n=normalize(v);
      if(!n.isEmpty()){
        qVariants.add(n);
        String vc=n.replaceAll("[^a-z0-9]","");
        if(!vc.isEmpty())qVariants.add(vc);
      }
    }
    String qPhonetic=BengaliPhonetics.phoneticKey(q);
    String qCons=BengaliPhonetics.consonantKey(qPhonetic);

    double best=0.0;
    String[] labels={activityLabel==null?"":activityLabel,applicationLabel==null?"":applicationLabel};
    for(String lbl:labels){
      String cand=normalize(lbl);
      if(cand.isEmpty())continue;
      String candCompact=cand.replaceAll("[^\\p{L}\\p{N}]","");
      String candInitials=initialsOf(cand);
      String candPhonetic=BengaliPhonetics.phoneticKey(cand);
      String candCons=BengaliPhonetics.consonantKey(candPhonetic);

      if(cand.equals(q))return 1.0;
      if(!qCompact.isEmpty()&&candCompact.equals(qCompact))best=Math.max(best,0.97);
      // Acronym / initials match: e.g. "Physics Wallah" (initials "pw") <-> "PW", or query "pw" <-> "Physics Wallah"
      if(qInitials.length()>=2&&candCompact.equals(qInitials))best=Math.max(best,0.94);
      if(candInitials.length()>=2&&qCompact.equals(candInitials))best=Math.max(best,0.94);
      if(q.length()<=2&&candCompact.equals(qCompact))best=Math.max(best,0.98);

      for(String v:qVariants){
        if(v.length()<3)continue;
        if(cand.equals(v)||candCompact.equals(v))best=Math.max(best,0.96);
        else if(cand.startsWith(v)||candCompact.startsWith(v))best=Math.max(best,0.89);
        else if(v.length()>=4&&(cand.contains(v)||candCompact.contains(v)))best=Math.max(best,0.85);
        else if(candCompact.length()>=4&&v.contains(candCompact)&&candCompact.length()*2>=v.length())best=Math.max(best,0.82);
        if(v.length()>=4&&candCompact.length()>=4){
          double sim=editSimilarity(v.replaceAll("[^a-z0-9]",""),candCompact.replaceAll("[^a-z0-9]",""));
          if(sim>=0.78)best=Math.max(best,sim);
        }
      }
      if(qPhonetic.length()>=4&&!candPhonetic.isEmpty()){
        if(candPhonetic.equals(qPhonetic))best=Math.max(best,0.90);
        else if(qCons.length()>=3&&qCons.equals(candCons)&&qPhonetic.charAt(0)==candPhonetic.charAt(0))best=Math.max(best,0.88);
        else if(candPhonetic.startsWith(qPhonetic)||qPhonetic.startsWith(candPhonetic)){
          if(Math.min(candPhonetic.length(),qPhonetic.length())>=4)best=Math.max(best,0.84);
        } else {
          double pSim=editSimilarity(qPhonetic,candPhonetic);
          if(pSim>=0.82)best=Math.max(best,pSim*0.95);
        }
      }
    }

    // Check package name segments (e.g. "xyz.penpencil.physicswala" -> "physicswala")
    if(packageName!=null&&!packageName.isEmpty()){
      String pkgLow=packageName.toLowerCase(Locale.ROOT);
      String[] segments=pkgLow.split("\\.");
      for(String seg:segments){
        if(seg.length()<4)continue;
        if(seg.equals("com")||seg.equals("org")||seg.equals("net")||seg.equals("android")||seg.equals("google")||seg.equals("apps")||seg.equals("app")||seg.equals("mobile")||seg.equals("client"))continue;
        String segPhonetic=BengaliPhonetics.compactKey(seg);
        for(String v:qVariants){
          String vc=v.replaceAll("[^a-z0-9]","");
          if(vc.length()<4)continue;
          if(seg.equals(vc))best=Math.max(best,0.93);
          else if(seg.contains(vc)||vc.contains(seg)){
            if(Math.min(seg.length(),vc.length())>=5)best=Math.max(best,0.86);
          } else {
            double sim=editSimilarity(vc,seg);
            if(sim>=0.80)best=Math.max(best,sim*0.96);
          }
        }
        if(qPhonetic.length()>=4&&segPhonetic.length()>=4){
          if(segPhonetic.equals(qPhonetic))best=Math.max(best,0.91);
          else {
            double pSim=editSimilarity(qPhonetic,segPhonetic);
            if(pSim>=0.82)best=Math.max(best,pSim*0.94);
          }
        }
      }
    }
    return best;
  }

  private static String initialsOf(String phrase){
    if(phrase==null||phrase.isEmpty())return "";
    String[] parts=phrase.trim().split("[\\s\\-_]+");
    if(parts.length<2)return "";
    StringBuilder out=new StringBuilder();
    for(String p:parts){
      if(!p.isEmpty()&&Character.isLetterOrDigit(p.charAt(0)))out.append(Character.toLowerCase(p.charAt(0)));
    }
    return out.toString();
  }

  private static double editSimilarity(String a,String b){
    if(a==null||b==null||a.isEmpty()||b.isEmpty())return 0.0;
    if(a.equals(b))return 1.0;
    int maxLen=Math.max(a.length(),b.length());
    if(Math.abs(a.length()-b.length())>maxLen*0.4)return 0.0;
    int[] prev=new int[b.length()+1];
    int[] curr=new int[b.length()+1];
    for(int j=0;j<=b.length();j++)prev[j]=j;
    for(int i=1;i<=a.length();i++){
      curr[0]=i;
      char ca=a.charAt(i-1);
      for(int j=1;j<=b.length();j++){
        int cost=ca==b.charAt(j-1)?0:1;
        curr[j]=Math.min(Math.min(curr[j-1]+1,prev[j]+1),prev[j-1]+cost);
      }
      int[] tmp=prev;prev=curr;curr=tmp;
    }
    return 1.0-((double)prev[b.length()]/maxLen);
  }

  private void openApp(String id,String input){
    String raw=limit(input,100,"");
    if(raw.isEmpty()){finish(id,"invalid","Say which app to open, for example “open YouTube”.");return;}
    String app=appQuery(raw);
    if(app.isEmpty()||app.matches("(?iu)it|that|this|app|the app")){finish(id,"invalid","Say the app's name as it appears on your home screen, for example YouTube, WhatsApp or Calculator.");return;}
    if(Arrays.asList("home","home screen","homescreen","home page","হোম","হোম স্ক্রিন","হোমস্ক্রিন","হোম পেজ").contains(app)){
      goHomeScreen(id);
      return;
    }
    if(Arrays.asList("jarvis","vishal jarvis","জারভিস","বিশাল জারভিস").contains(app)){
      boolean opened=launcher.open(new Intent(activity,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP));
      finish(id,opened?"opened":"unavailable",opened?"Vishal Jarvis খোলা হয়েছে।":"Vishal Jarvis খোলা যায়নি।",json("app","vishal jarvis"));
      return;
    }
    Intent intent=null;
    if(Arrays.asList("wp","wa","whats app","whatsapp","व्हाट्सएप").contains(app)){
      String pkg=whatsapp();if(pkg==null){finish(id,"not_installed","WhatsApp is not installed on this Android device.");return;}
      intent=activity.getPackageManager().getLaunchIntentForPackage(pkg);
      if(intent==null)intent=new Intent(Intent.ACTION_VIEW,Uri.parse("https://wa.me/")).setPackage(pkg);
    }else if(Arrays.asList("youtube","you tube","यूट्यूब").contains(app)){
      intent=youtubeHome();
    }else if(Arrays.asList("chrome","google chrome","browser","क्रोम").contains(app)){
      intent=new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.google.com")).setPackage(launcher.installed("com.android.chrome")?"com.android.chrome":null);
    }else if(app.equals("camera")||app.equals("कैमरा")){
      intent=new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);
    }else{
      intent=launcher.app(app);
      if(intent==null&&!app.equals(normalize(raw)))intent=launcher.app(raw);
      if(intent==null)intent=launcher.app(app+"s");
      if(intent==null)intent=systemApp(app);
      if(intent==null)intent=webApp(app);
      if(intent==null){
        String suggestions=closestApps(app);
        finish(id,"not_installed",suggestions.isEmpty()
          ?"No installed app matches “"+raw+"”. Say the exact name shown under its icon."
          :"No installed app matches “"+raw+"”. Did you mean "+suggestions+"?",json("suggestions",suggestions));
        return;
      }
    }
    boolean opened=launcher.open(intent);
    // Some devices have no STILL_IMAGE_CAMERA handler; the capture intent usually still opens.
    if(!opened&&"camera".equals(app))opened=launcher.open(new Intent(MediaStore.ACTION_IMAGE_CAPTURE));
    finish(id,opened?"opened":"unavailable",opened?"Opened "+raw+".":"Android refused to open “"+raw+"”. Try again, or open it from your home screen.",json("app",app));
  }

  /** YouTube home that still works when the app is missing (browser fallback). */
  private Intent youtubeHome(){
    if(launcher.installed("com.google.android.youtube")){
      Intent app=activity.getPackageManager().getLaunchIntentForPackage("com.google.android.youtube");
      if(app!=null)return app;
      return new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.youtube.com")).setPackage("com.google.android.youtube");
    }
    if(launcher.installed("com.android.chrome"))return new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.youtube.com")).setPackage("com.android.chrome");
    return new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.youtube.com"));
  }

  /** Popular services that can still open in the browser when their app is absent. */
  private Intent webApp(String app){
    String site=null;
    if(app.equals("facebook"))site="https://www.facebook.com";
    else if(app.equals("instagram"))site="https://www.instagram.com";
    else if(app.equals("spotify"))site="https://open.spotify.com";
    else if(app.equals("twitter")||app.equals("x"))site="https://x.com";
    else if(app.equals("threads"))site="https://www.threads.net";
    else if(app.equals("snapchat"))site="https://www.snapchat.com";
    else if(app.equals("netflix"))site="https://www.netflix.com";
    else if(app.equals("amazon"))site="https://www.amazon.in";
    else if(app.equals("flipkart"))site="https://www.flipkart.com";
    else if(app.equals("reddit"))site="https://www.reddit.com";
    else if(app.equals("linkedin"))site="https://www.linkedin.com";
    else return null;
    Intent intent=new Intent(Intent.ACTION_VIEW,Uri.parse(site));
    if(launcher.installed("com.android.chrome"))intent.setPackage("com.android.chrome");
    return intent;
  }

  /** Up to three installed labels close to what the user said, for an honest "did you mean". */
  private String closestApps(String app){
    try{
      PackageManager pm=activity.getPackageManager();
      Intent main=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
      String wanted=appQuery(app);
      List<String> scored=new ArrayList<>();
      for(ResolveInfo info:pm.queryIntentActivities(main,0)){
        if(!info.activityInfo.exported)continue;
        String label=info.loadLabel(pm)==null?"":info.loadLabel(pm).toString();
        String appLabel=info.activityInfo.applicationInfo==null?"":String.valueOf(info.activityInfo.applicationInfo.loadLabel(pm));
        String low=normalize(label);
        if(low.isEmpty())continue;
        if(low.startsWith(wanted)||low.contains(wanted)||wanted.contains(low)
            ||scoreAppCandidate(wanted,label,appLabel,info.activityInfo.packageName)>=0.55){
          if(!scored.contains(label))scored.add(label);
        }
        if(scored.size()>=3)break;
      }
      StringBuilder out=new StringBuilder();
      for(String label:scored){if(out.length()>0)out.append(", ");out.append(label);}
      return out.toString();
    }catch(RuntimeException ignored){return "";}
  }

  private Intent systemApp(String app){
    if(app.equals("phone")||app.equals("dialer")||app.equals("calls"))return new Intent(Intent.ACTION_DIAL);
    if(app.equals("settings")||app.equals("system settings"))return new Intent(Settings.ACTION_SETTINGS);
    if(app.equals("camera"))return new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);
    if(app.equals("clock")||app.equals("alarm")||app.equals("alarms"))return new Intent(AlarmClock.ACTION_SHOW_ALARMS);
    String category=null;
    if(app.contains("calendar"))category=Intent.CATEGORY_APP_CALENDAR;
    else if(app.contains("calculator"))category=Intent.CATEGORY_APP_CALCULATOR;
    else if(app.contains("contact"))category=Intent.CATEGORY_APP_CONTACTS;
    else if(app.contains("email")||app.contains("gmail")||app.contains("mail"))category=Intent.CATEGORY_APP_EMAIL;
    else if(app.contains("gallery")||app.contains("photos"))category=Intent.CATEGORY_APP_GALLERY;
    else if(app.contains("map"))category=Intent.CATEGORY_APP_MAPS;
    else if(app.contains("message")||app.contains("sms"))category=Intent.CATEGORY_APP_MESSAGING;
    else if(app.contains("music")||app.contains("song"))category=Intent.CATEGORY_APP_MUSIC;
    else if(app.contains("store")||app.contains("play store"))category=Intent.CATEGORY_APP_MARKET;
    else if(app.contains("file"))category=Intent.CATEGORY_APP_FILES;
    else if(app.contains("browser"))category=Intent.CATEGORY_APP_BROWSER;
    else return null;
    Intent intent=new Intent(Intent.ACTION_MAIN).addCategory(category);
    return activity.getPackageManager().resolveActivity(intent,0)==null?null:intent;
  }
  private String whatsapp(){return launcher.installed("com.whatsapp")?"com.whatsapp":launcher.installed("com.whatsapp.w4b")?"com.whatsapp.w4b":null;}

  // ---------------------------------------------------------------- permissions / lifecycle

  public void permissionResult(){
    Runnable retry=pending;String id=pendingId;pending=null;pendingId=null;if(retry==null)return;
    if(granted(Manifest.permission.READ_CONTACTS))retry.run();
    else finish(id,"permission_required","Contacts access was denied. Allow Contacts permission in Android app settings, then try again.");
  }
  public void phonePermissionResult(){
    Runnable retry=pending;String id=pendingId;String permission=pendingPhonePermission;pending=null;pendingId=null;pendingPhonePermission=null;if(retry==null)return;
    if(permission!=null && granted(permission))retry.run();
    else finish(id,"permission_required","The requested Phone or SMS permission was not granted. Nothing was sent or called.");
  }
  public void torchPermissionResult(){
    String id=pendingTorchId;Boolean enabled=pendingTorchState;pendingTorchId=null;pendingTorchState=null;
    if(id==null||enabled==null)return;
    if(granted(Manifest.permission.CAMERA))applyFlashlight(id,enabled);
    else finish(id,"permission_required","Flashlight ব্যবহারের জন্য Camera permission অনুমতি দাও।");
  }
  public void cancel(String id){
    if(id==null||!id.matches("[A-Za-z0-9-]{1,80}"))return;
    if(completed.containsKey(id))return;
    if(id.equals(pendingId)){pending=null;pendingId=null;pendingPhonePermission=null;}
    if(id.equals(pendingTorchId)){pendingTorchId=null;pendingTorchState=null;}
    if(id.equals(chooserId)&&chooser!=null){chooser.dismiss();chooser=null;chooserId=null;}
    finish(id,"cancelled","Action cancelled. Nothing was sent.");
  }
  public void close(){
    if(proActions!=null)proActions.close();
    pending=null;pendingId=null;pendingPhonePermission=null;pendingTorchId=null;pendingTorchState=null;
    if(chooser!=null){chooser.dismiss();chooser=null;}
    if(MessageAutomationService.get()!=null)MessageAutomationService.get().cancel("App closed. Nothing was sent.");
    if(smsReceiverRegistered){try{activity.unregisterReceiver(smsReceiver);}catch(RuntimeException ignored){}smsReceiverRegistered=false;}
  }
}
