package com.myraa.mobile;
import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
/** Orange ring + caption over the element VJ is about to tap/read. */
final class AutopilotVision {
  static final String PREF="pro.autopilotVision";
  private static LinearLayout view; private static TextView caption;
  private static final Handler main=new Handler(Looper.getMainLooper());
  private static Runnable hideTask;
  static boolean enabled(Context c){ return JarvisPrefs.get(c).getBoolean(PREF,true); }
  static void show(Context ctx,Rect bounds,String label){
    if(ctx==null||bounds==null||bounds.isEmpty()||!enabled(ctx)||PaymentGuard.active())return;
    if(Build.VERSION.SDK_INT>=23&&!Settings.canDrawOverlays(ctx))return;
    main.post(()->{
      try{
        hideNow(ctx);
        WindowManager wm=(WindowManager)ctx.getSystemService(Context.WINDOW_SERVICE); if(wm==null)return;
        float d=ctx.getResources().getDisplayMetrics().density;
        view=new LinearLayout(ctx); view.setOrientation(LinearLayout.VERTICAL); view.setGravity(Gravity.CENTER_HORIZONTAL);
        GradientDrawable ring=new GradientDrawable(); ring.setColor(Color.argb(28,255,140,0));
        ring.setCornerRadius(18*d); ring.setStroke(Math.max(2,(int)(3*d)),Color.rgb(255,140,0));
        view.setBackground(ring);
        caption=new TextView(ctx); caption.setText("◉ "+label); caption.setTextColor(Color.rgb(255,180,84));
        caption.setTextSize(13); caption.setGravity(Gravity.CENTER);
        GradientDrawable cap=new GradientDrawable(); cap.setColor(Color.argb(225,10,8,6)); cap.setCornerRadius(999*d);
        caption.setBackground(cap); caption.setPadding((int)(12*d),(int)(4*d),(int)(12*d),(int)(4*d));
        view.addView(caption);
        int pad=(int)(10*d);
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(
          bounds.width()+pad*2,bounds.height()+pad*2+(int)(34*d),
          Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:WindowManager.LayoutParams.TYPE_PHONE,
          WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
          PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.START; p.x=bounds.left-pad; p.y=bounds.top-pad-(int)(34*d);
        wm.addView(view,p);
        if(hideTask!=null)main.removeCallbacks(hideTask);
        hideTask=()->hideNow(ctx); main.postDelayed(hideTask,1600);
      }catch(RuntimeException ignored){}
    });
  }
  static void hide(Context ctx){ main.post(()->hideNow(ctx)); }
  private static void hideNow(Context ctx){
    if(view==null)return;
    try{ WindowManager wm=(WindowManager)ctx.getSystemService(Context.WINDOW_SERVICE); if(wm!=null)wm.removeView(view);}catch(RuntimeException ignored){}
    view=null; caption=null;
  }
  private AutopilotVision(){}
}
