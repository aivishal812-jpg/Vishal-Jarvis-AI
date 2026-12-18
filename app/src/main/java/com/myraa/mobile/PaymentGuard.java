package com.myraa.mobile;
import android.content.Context;
import java.util.*;
/** Legitimate UPI/banking safety: when a payment app is foreground, VJ fully
 *  stands down (no screen snapshot, no autopilot, no overlay, no wake mic)
 *  and resumes when the user leaves it. This does not hide VJ from Android's
 *  accessibility list; if a bank still objects, settings guidance tells the
 *  user to turn the accessibility service off for payments. */
public final class PaymentGuard {
  static final Set<String> PAYMENT_PACKAGES = new HashSet<>(Arrays.asList(
    "net.one97.paytm","com.phonepe.app","com.google.android.apps.nbu.paisa.user",
    "in.org.npci.upiapp","com.bhimupi","com.amazon.mShop.android.shopping",
    "com.freecharge.android","in.amazon.mShop.android.shopping","com.mobikwik_new",
    "com.sbi.lotusintouch","com.sbi.SBIFreedomPlus","com.csam.icici.bank.imobile",
    "com.hdfcbank.payzapp","com.hdfc.retail","com.axis.mobile","com.msf.kbank.mobile",
    "com.kotak811mobilebankingapp.instantsaving","com.yesbank","com.pnb.pnbone",
    "com.bankofbaroda.mconnect","com.canarabank.mobility","com.unionbank.ecommerce.mobile.android",
    "com.idbibank.passbook","com.fedmobile","com.rblbank.mobank","com.indusind.mobilebanking",
    "com.dbs.in.digitalbank","com.hsbc.hsbcindia","com.sc.breeze","com.citi.citimobile.in",
    "com.jupiter.money","com.slice.app","com.cred.android","com.groww","com.zerodha.kite3"));
  private static volatile boolean active;
  private static volatile String foreground = "";
  public static boolean isPaymentPackage(String pkg){ return pkg!=null && PAYMENT_PACKAGES.contains(pkg); }
  public static boolean active(){ return active; }
  public static String foreground(){ return foreground; }
  static void onForeground(Context ctx,String pkg){
    if(pkg==null||pkg.isEmpty()||pkg.equals("com.myraa.mobile")) return;
    boolean pay=isPaymentPackage(pkg);
    if(pay && !active){
      active=true; foreground=pkg;
      WakeWordService.pauseForPayment();
      VoiceCommandActivity.finishIfOpen();
    } else if(!pay && active){
      active=false; foreground="";
      WakeWordService.resumeAfterPayment(ctx);
    } else if(pay){ foreground=pkg; }
  }
}
