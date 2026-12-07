package com.myraa.mobile;

import android.animation.ValueAnimator;
import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.provider.Settings;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;

/**
 * Keeps an explicitly started Live voice session active across the Home screen and other apps.
 * Displays a ChatGPT-style Dynamic Island floating pill ("V Jarvis Voice") when Vishal Jarvis is
 * in the background, expanding on tap into a sleek dark glass card ("V Jarvis Voice · Jarvis")
 * with working Hang up and Mute/Unmute controls—and automatically hides while inside Vishal Jarvis.
 */
public final class LiveVoiceService extends Service {
  public static final String STOP = "com.myraa.mobile.STOP_LIVE";
  public static final String PAUSE = "com.myraa.mobile.PAUSE_LIVE";
  public static final String ACTION_FOREGROUND = "com.myraa.mobile.LIVE_FOREGROUND";
  public static final String ACTION_SET_MUTED = "com.myraa.mobile.LIVE_SET_MUTED";
  public static final String EXTRA_FOREGROUND = "foreground";
  public static final String EXTRA_MUTED = "muted";

  static final String PILL_TITLE = "V Jarvis Voice";
  static final String BRAND_SUBTITLE = "Jarvis";

  public static volatile boolean running, overlayVisible, paused;
  public static volatile boolean appInForeground = true;

  private WindowManager windows;
  private WindowManager.LayoutParams overlayParams;
  private FrameLayout overlayHost;
  private LinearLayout pillView;
  private LinearLayout cardView;
  private TextView pillLabel;
  private View pillMuteDot;
  private JarvisOrbView orbView;
  private TextView cardStatus;
  private LinearLayout muteBtn;
  private MicIconView muteIcon;
  private TextView muteLabel;
  private boolean expanded;
  private ValueAnimator orbPulse;

  /** Notifies the running LiveVoiceService whether Vishal Jarvis is currently on screen. */
  public static void setAppForeground(Context context, boolean inForeground) {
    appInForeground = inForeground;
    if (!running || context == null) return;
    try {
      Intent intent = new Intent(context, LiveVoiceService.class)
        .setAction(ACTION_FOREGROUND)
        .putExtra(EXTRA_FOREGROUND, inForeground);
      context.startService(intent);
    } catch (RuntimeException ignored) { }
  }

  /** Sets Live microphone mute state directly (e.g. from voice command "mute" / "মিউট করো"). */
  public static void setMuted(Context context, boolean muted) {
    paused = muted;
    if (!running || context == null) return;
    try {
      Intent intent = new Intent(context, LiveVoiceService.class)
        .setAction(ACTION_SET_MUTED)
        .putExtra(EXTRA_MUTED, muted);
      context.startService(intent);
    } catch (RuntimeException ignored) { }
  }

  @Override public IBinder onBind(Intent intent) { return null; }

  @Override public int onStartCommand(Intent intent, int flags, int id) {
    String action = intent == null ? null : intent.getAction();
    if (STOP.equals(action)) { end(); return START_NOT_STICKY; }
    if (PAUSE.equals(action)) {
      toggleMute();
      return START_NOT_STICKY;
    }
    if (ACTION_SET_MUTED.equals(action)) {
      boolean nextMuted = intent.getBooleanExtra(EXTRA_MUTED, true);
      applyMuted(nextMuted, true);
      return START_NOT_STICKY;
    }
    if (ACTION_FOREGROUND.equals(action)) {
      appInForeground = intent.getBooleanExtra(EXTRA_FOREGROUND, false);
      if (appInForeground) expanded = false;
      syncOverlayVisibility();
      return START_NOT_STICKY;
    }

    if (intent != null && intent.hasExtra(EXTRA_FOREGROUND)) {
      appInForeground = intent.getBooleanExtra(EXTRA_FOREGROUND, true);
    }
    if (intent != null && intent.hasExtra(EXTRA_MUTED)) {
      paused = intent.getBooleanExtra(EXTRA_MUTED, false);
    } else if (!running) {
      paused = false;
    }
    updateNotification();
    running = true;
    BeepMuter.unmuteNow();
    ensureOverlayAttached();
    syncOverlayVisibility();
    refreshUi();
    return START_NOT_STICKY;
  }

  private void updateNotification() {
    NotificationManager manager = getSystemService(NotificationManager.class);
    manager.createNotificationChannel(new NotificationChannel("live_voice", "V Jarvis Voice", NotificationManager.IMPORTANCE_LOW));
    PendingIntent open = PendingIntent.getActivity(
      this, 0,
      new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
      PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
    );
    PendingIntent muteIntent = PendingIntent.getService(
      this, 2,
      new Intent(this, LiveVoiceService.class).setAction(PAUSE),
      PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
    );
    PendingIntent hangUpIntent = PendingIntent.getService(
      this, 1,
      new Intent(this, LiveVoiceService.class).setAction(STOP),
      PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
    );

    Notification.Builder builder = new Notification.Builder(this, "live_voice")
      .setSmallIcon(android.R.drawable.ic_btn_speak_now)
      .setContentTitle(PILL_TITLE)
      .setContentText(paused ? (BRAND_SUBTITLE + " · Muted") : (BRAND_SUBTITLE + " · Listening"))
      .setSubText(BRAND_SUBTITLE)
      .setContentIntent(open)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setCategory(Notification.CATEGORY_CALL)
      .setVisibility(Notification.VISIBILITY_PUBLIC)
      .addAction(new Notification.Action.Builder(null, "Hang up", hangUpIntent).build())
      .addAction(new Notification.Action.Builder(null, paused ? "Unmute" : "Mute", muteIntent).build());

    try {
      Bitmap logo = BitmapFactory.decodeResource(getResources(), R.drawable.jarvis_launcher_logo);
      if (logo != null) builder.setLargeIcon(logo);
    } catch (Throwable ignored) { }

    Notification notification = builder.build();
    if (Build.VERSION.SDK_INT >= 30) {
      startForeground(42, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE | ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
    } else {
      startForeground(42, notification);
    }
  }

  private void ensureOverlayAttached() {
    if (!Settings.canDrawOverlays(this)) {
      overlayVisible = false;
      return;
    }
    if (overlayHost != null) return;
    try {
      windows = getSystemService(WindowManager.class);
      overlayHost = buildDynamicIslandHost();
      overlayParams = new WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
          | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
          | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
        PixelFormat.TRANSLUCENT
      );
      if (Build.VERSION.SDK_INT >= 28) {
        overlayParams.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
      }
      overlayParams.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
      overlayParams.x = 0;
      overlayParams.y = dp(4);
      windows.addView(overlayHost, overlayParams);
      startOrbAnimation();
    } catch (RuntimeException ignored) {
      overlayHost = null;
      overlayVisible = false;
    }
  }

  private void syncOverlayVisibility() {
    if (overlayHost == null || windows == null || overlayParams == null) {
      overlayVisible = false;
      return;
    }
    boolean shouldShow = running && !appInForeground;
    overlayVisible = shouldShow;
    overlayHost.setVisibility(shouldShow ? View.VISIBLE : View.GONE);
    if (!shouldShow) {
      if (orbPulse != null && orbPulse.isRunning()) orbPulse.pause();
      return;
    }
    if (orbPulse != null && orbPulse.isPaused()) orbPulse.resume();
    applyExpansionState(false);
  }

  private FrameLayout buildDynamicIslandHost() {
    FrameLayout host = new FrameLayout(this);
    host.setClipChildren(false);
    host.setClipToPadding(false);
    host.setOnTouchListener((v, event) -> {
      if (event.getAction() == MotionEvent.ACTION_OUTSIDE && expanded) {
        expanded = false;
        applyExpansionState(true);
        return true;
      }
      return false;
    });

    pillView = buildCollapsedPill();
    cardView = buildExpandedCard();
    cardView.setVisibility(View.GONE);

    host.addView(pillView, new FrameLayout.LayoutParams(
      ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
    host.addView(cardView, new FrameLayout.LayoutParams(
      ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
    return host;
  }

  /** State 1 (Collapsed): Sleek black Dynamic Island capsule at the top bar ("V Jarvis Voice"). */
  private LinearLayout buildCollapsedPill() {
    LinearLayout pill = new LinearLayout(this);
    pill.setOrientation(LinearLayout.HORIZONTAL);
    pill.setGravity(Gravity.CENTER_VERTICAL);
    pill.setMinimumWidth(dp(226));
    pill.setMinimumHeight(dp(34));
    pill.setPadding(dp(11), dp(6), dp(14), dp(6));

    GradientDrawable bg = new GradientDrawable();
    bg.setColor(Color.rgb(8, 9, 12));
    bg.setCornerRadius(dp(999));
    bg.setStroke(dp(1), Color.argb(38, 255, 255, 255));
    pill.setBackground(bg);
    pill.setElevation(dp(10));

    // Left: circular Vishal Jarvis emblem + mute dot overlay
    FrameLayout logoWrap = new FrameLayout(this);
    ImageView logoImg = createCircularLogoView(dp(22));
    logoWrap.addView(logoImg, new FrameLayout.LayoutParams(dp(22), dp(22)));

    pillMuteDot = new View(this);
    GradientDrawable dotBg = new GradientDrawable();
    dotBg.setShape(GradientDrawable.OVAL);
    dotBg.setColor(Color.rgb(239, 68, 68));
    dotBg.setStroke(dp(1), Color.rgb(8, 9, 12));
    pillMuteDot.setBackground(dotBg);
    FrameLayout.LayoutParams dotLp = new FrameLayout.LayoutParams(dp(8), dp(8), Gravity.BOTTOM | Gravity.END);
    pillMuteDot.setLayoutParams(dotLp);
    pillMuteDot.setVisibility(View.GONE);
    logoWrap.addView(pillMuteDot);

    pill.addView(logoWrap, new LinearLayout.LayoutParams(dp(22), dp(22)));

    // Flexible center spacer keeps text clear of center punch-hole cameras
    View spacer = new View(this);
    LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(dp(28), 1, 1f);
    pill.addView(spacer, spLp);

    // Right: "V Jarvis Voice"
    pillLabel = new TextView(this);
    pillLabel.setText(PILL_TITLE);
    pillLabel.setTextColor(Color.rgb(248, 250, 252));
    pillLabel.setTextSize(12.5f);
    pillLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    pillLabel.setSingleLine(true);
    pill.addView(pillLabel);

    pill.setContentDescription("V Jarvis Voice controls");
    pill.setOnClickListener(v -> {
      expanded = true;
      applyExpansionState(true);
    });
    return pill;
  }

  /** State 2 (Expanded): Dark rounded card with live Orb, "V Jarvis Voice · Jarvis", Hang up & Mute pills. */
  private LinearLayout buildExpandedCard() {
    LinearLayout card = new LinearLayout(this);
    card.setOrientation(LinearLayout.VERTICAL);
    card.setPadding(dp(16), dp(14), dp(16), dp(14));

    GradientDrawable bg = new GradientDrawable();
    bg.setColor(Color.argb(244, 22, 18, 20));
    bg.setCornerRadius(dp(28));
    bg.setStroke(dp(1), Color.argb(34, 255, 255, 255));
    card.setBackground(bg);
    card.setElevation(dp(18));

    // Top Header Row: Animated Orb + tiny emblem badge + "V Jarvis Voice · Jarvis"
    LinearLayout header = new LinearLayout(this);
    header.setOrientation(LinearLayout.HORIZONTAL);
    header.setGravity(Gravity.CENTER_VERTICAL);
    header.setOnClickListener(v -> openJarvisApp());

    FrameLayout orbBadgeWrap = new FrameLayout(this);
    orbView = new JarvisOrbView(this);
    FrameLayout.LayoutParams orbLp = new FrameLayout.LayoutParams(dp(44), dp(44), Gravity.TOP | Gravity.START);
    orbBadgeWrap.addView(orbView, orbLp);

    // Tiny circular Vishal Jarvis badge pinned at bottom-right of orb
    FrameLayout miniBadge = new FrameLayout(this);
    GradientDrawable badgeRing = new GradientDrawable();
    badgeRing.setShape(GradientDrawable.OVAL);
    badgeRing.setColor(Color.rgb(18, 16, 18));
    badgeRing.setStroke(dp(1), Color.argb(90, 255, 255, 255));
    miniBadge.setBackground(badgeRing);
    miniBadge.setPadding(dp(2), dp(2), dp(2), dp(2));
    miniBadge.addView(createCircularLogoView(dp(14)), new FrameLayout.LayoutParams(dp(14), dp(14), Gravity.CENTER));
    FrameLayout.LayoutParams badgeLp = new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.BOTTOM | Gravity.END);
    orbBadgeWrap.addView(miniBadge, badgeLp);

    LinearLayout.LayoutParams orbWrapLp = new LinearLayout.LayoutParams(dp(48), dp(48));
    orbWrapLp.setMargins(0, 0, dp(12), 0);
    header.addView(orbBadgeWrap, orbWrapLp);

    LinearLayout titleCol = new LinearLayout(this);
    titleCol.setOrientation(LinearLayout.VERTICAL);
    TextView titleTv = new TextView(this);
    SpannableStringBuilder titleText = new SpannableStringBuilder(PILL_TITLE + "  ·  " + BRAND_SUBTITLE);
    titleText.setSpan(new StyleSpan(Typeface.BOLD), 0, PILL_TITLE.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    titleText.setSpan(new ForegroundColorSpan(Color.rgb(255, 255, 255)), 0, PILL_TITLE.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    titleText.setSpan(new ForegroundColorSpan(Color.argb(185, 224, 218, 222)), PILL_TITLE.length(), titleText.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    titleTv.setText(titleText);
    titleTv.setTextSize(15f);
    titleTv.setSingleLine(true);
    titleCol.addView(titleTv);

    cardStatus = new TextView(this);
    cardStatus.setTextSize(11.5f);
    cardStatus.setTextColor(Color.rgb(252, 165, 165));
    cardStatus.setVisibility(View.GONE);
    titleCol.addView(cardStatus);

    header.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

    // Subtle collapse pill button on top-right
    TextView collapseBtn = new TextView(this);
    collapseBtn.setText("▴");
    collapseBtn.setTextColor(Color.argb(170, 255, 255, 255));
    collapseBtn.setTextSize(16f);
    collapseBtn.setGravity(Gravity.CENTER);
    collapseBtn.setMinimumWidth(dp(36));
    collapseBtn.setMinimumHeight(dp(36));
    collapseBtn.setContentDescription("Minimize V Jarvis Voice");
    collapseBtn.setOnClickListener(v -> {
      expanded = false;
      applyExpansionState(true);
    });
    header.addView(collapseBtn);

    card.addView(header, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

    // Bottom Row: Two equal pill buttons -> [ Hang up ]  [ Mute / Unmute ]
    LinearLayout actions = new LinearLayout(this);
    actions.setOrientation(LinearLayout.HORIZONTAL);
    LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(
      ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    actionsLp.topMargin = dp(14);

    // 1. Coral-red "Hang up" button
    LinearLayout hangUpBtn = new LinearLayout(this);
    hangUpBtn.setOrientation(LinearLayout.HORIZONTAL);
    hangUpBtn.setGravity(Gravity.CENTER);
    hangUpBtn.setMinimumHeight(dp(44));
    hangUpBtn.setPadding(dp(12), dp(10), dp(12), dp(10));
    GradientDrawable hangBg = new GradientDrawable();
    hangBg.setColor(Color.rgb(242, 100, 100));
    hangBg.setCornerRadius(dp(999));
    hangUpBtn.setBackground(hangBg);
    hangUpBtn.setContentDescription("Hang up");

    HangUpIconView hangIcon = new HangUpIconView(this);
    LinearLayout.LayoutParams hiLp = new LinearLayout.LayoutParams(dp(20), dp(16));
    hiLp.setMargins(0, 0, dp(8), 0);
    hangUpBtn.addView(hangIcon, hiLp);

    TextView hangLabel = new TextView(this);
    hangLabel.setText("Hang up");
    hangLabel.setTextColor(Color.rgb(28, 12, 12));
    hangLabel.setTextSize(14f);
    hangLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
    hangUpBtn.addView(hangLabel);
    hangUpBtn.setOnClickListener(v -> end());

    LinearLayout.LayoutParams hangLp = new LinearLayout.LayoutParams(0, dp(44), 1f);
    hangLp.setMargins(0, 0, dp(5), 0);
    actions.addView(hangUpBtn, hangLp);

    // 2. Warm blush-cream "Mute / Unmute" button
    muteBtn = new LinearLayout(this);
    muteBtn.setOrientation(LinearLayout.HORIZONTAL);
    muteBtn.setGravity(Gravity.CENTER);
    muteBtn.setMinimumHeight(dp(44));
    muteBtn.setPadding(dp(12), dp(10), dp(12), dp(10));

    muteIcon = new MicIconView(this);
    LinearLayout.LayoutParams miLp = new LinearLayout.LayoutParams(dp(18), dp(18));
    miLp.setMargins(0, 0, dp(8), 0);
    muteBtn.addView(muteIcon, miLp);

    muteLabel = new TextView(this);
    muteLabel.setText("Mute");
    muteLabel.setTextSize(14f);
    muteLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
    muteBtn.addView(muteLabel);
    muteBtn.setOnClickListener(v -> toggleMute());

    LinearLayout.LayoutParams muteLp = new LinearLayout.LayoutParams(0, dp(44), 1f);
    muteLp.setMargins(dp(5), 0, 0, 0);
    actions.addView(muteBtn, muteLp);

    card.addView(actions, actionsLp);
    return card;
  }

  private ImageView createCircularLogoView(int sizePx) {
    ImageView iv = new ImageView(this);
    iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
    try { iv.setImageResource(R.drawable.jarvis_launcher_logo); } catch (Throwable ignored) { }
    iv.setClipToOutline(true);
    iv.setOutlineProvider(new ViewOutlineProvider() {
      @Override public void getOutline(View view, Outline outline) {
        outline.setOval(0, 0, view.getWidth(), view.getHeight());
      }
    });
    return iv;
  }

  private void applyExpansionState(boolean animate) {
    if (overlayHost == null || windows == null || overlayParams == null || pillView == null || cardView == null) return;
    int screenW = getResources().getDisplayMetrics().widthPixels;
    if (expanded) {
      pillView.setVisibility(View.GONE);
      cardView.setVisibility(View.VISIBLE);
      overlayParams.width = Math.min(screenW - dp(24), dp(376));
      overlayParams.y = statusBarTopInset() + dp(6);
      if (animate) {
        cardView.setAlpha(0f);
        cardView.setScaleX(0.92f);
        cardView.setScaleY(0.90f);
        cardView.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(200).setInterpolator(new DecelerateInterpolator()).start();
      }
    } else {
      cardView.setVisibility(View.GONE);
      pillView.setVisibility(View.VISIBLE);
      overlayParams.width = WindowManager.LayoutParams.WRAP_CONTENT;
      overlayParams.y = dp(4);
      if (animate) {
        pillView.setAlpha(0f);
        pillView.setScaleX(0.92f);
        pillView.setScaleY(0.92f);
        pillView.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180).setInterpolator(new DecelerateInterpolator()).start();
      }
    }
    try { windows.updateViewLayout(overlayHost, overlayParams); } catch (RuntimeException ignored) { }
    refreshUi();
  }

  private int statusBarTopInset() {
    int resId = getResources().getIdentifier("status_bar_height", "dimen", "android");
    return resId > 0 ? getResources().getDimensionPixelSize(resId) : dp(28);
  }

  private void refreshUi() {
    if (pillLabel != null) {
      pillLabel.setText(paused ? "V Jarvis · Muted" : PILL_TITLE);
      pillLabel.setTextColor(paused ? Color.rgb(252, 165, 165) : Color.rgb(248, 250, 252));
    }
    if (pillMuteDot != null) {
      pillMuteDot.setVisibility(paused ? View.VISIBLE : View.GONE);
    }
    if (cardStatus != null) {
      cardStatus.setText("Microphone muted");
      cardStatus.setVisibility(paused ? View.VISIBLE : View.GONE);
    }
    if (muteBtn != null && muteLabel != null && muteIcon != null) {
      GradientDrawable bg = new GradientDrawable();
      bg.setCornerRadius(dp(999));
      if (paused) {
        bg.setColor(Color.rgb(255, 245, 245));
        bg.setStroke(dp(1), Color.rgb(220, 38, 38));
        muteLabel.setText("Unmute");
        muteLabel.setTextColor(Color.rgb(185, 28, 28));
        muteBtn.setContentDescription("Unmute microphone");
        muteIcon.setState(true, Color.rgb(185, 28, 28));
      } else {
        bg.setColor(Color.rgb(242, 214, 209));
        muteLabel.setText("Mute");
        muteLabel.setTextColor(Color.rgb(34, 20, 20));
        muteBtn.setContentDescription("Mute microphone");
        muteIcon.setState(false, Color.rgb(34, 20, 20));
      }
      muteBtn.setBackground(bg);
    }
    if (orbView != null) {
      orbView.setMuted(paused);
    }
  }

  private void startOrbAnimation() {
    if (orbPulse != null) orbPulse.cancel();
    orbPulse = ValueAnimator.ofFloat(0f, 1f);
    orbPulse.setDuration(2400);
    orbPulse.setRepeatMode(ValueAnimator.REVERSE);
    orbPulse.setRepeatCount(ValueAnimator.INFINITE);
    orbPulse.addUpdateListener(anim -> {
      if (orbView != null && overlayVisible) {
        orbView.setPhase((float) anim.getAnimatedValue());
      }
    });
    orbPulse.start();
  }

  private void openJarvisApp() {
    expanded = false;
    try {
      startActivity(new Intent(this, MainActivity.class)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP));
    } catch (RuntimeException ignored) { }
  }

  private void toggleMute() {
    applyMuted(!paused, true);
  }

  private void applyMuted(boolean nextMuted, boolean notifyActivity) {
    paused = nextMuted;
    refreshUi();
    updateNotification();
    if (notifyActivity) {
      sendBroadcast(new Intent(PAUSE).setPackage(getPackageName()).putExtra("paused", paused));
    }
  }

  private int dp(int v) {
    return Math.round(v * getResources().getDisplayMetrics().density);
  }

  private void end() {
    running = false;
    paused = false;
    expanded = false;
    sendBroadcast(new Intent(STOP).setPackage(getPackageName()));
    stopForeground(true);
    stopSelf();
  }

  @Override public void onTaskRemoved(Intent root) { end(); }

  @Override public void onDestroy() {
    if (orbPulse != null) { orbPulse.cancel(); orbPulse = null; }
    if (overlayHost != null && windows != null) {
      try { windows.removeView(overlayHost); } catch (RuntimeException ignored) { }
    }
    overlayHost = null;
    pillView = null;
    cardView = null;
    pillLabel = null;
    pillMuteDot = null;
    orbView = null;
    cardStatus = null;
    muteBtn = null;
    muteIcon = null;
    muteLabel = null;
    overlayVisible = false;
    running = false;
    paused = false;
    expanded = false;
    super.onDestroy();
  }

  /** Animated blue-white spherical Jarvis Orb matching the expanded Dynamic Island card. */
  private static final class JarvisOrbView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float phase = 0f;
    private boolean muted = false;

    JarvisOrbView(Context c) { super(c); }

    void setPhase(float p) { this.phase = p; invalidate(); }
    void setMuted(boolean m) { this.muted = m; invalidate(); }

    @Override protected void onDraw(Canvas canvas) {
      float w = getWidth(), h = getHeight();
      if (w <= 0 || h <= 0) return;
      float cx = w / 2f, cy = h / 2f, r = Math.min(cx, cy);

      // Soft blue sky + white cloud radial orb
      int topCol = muted ? Color.rgb(75, 85, 102) : Color.rgb(32, 112, 245);
      int midCol = muted ? Color.rgb(118, 128, 145) : Color.rgb(112, 186, 255);
      int cloudCol = muted ? Color.rgb(196, 202, 212) : Color.rgb(240, 248, 255);

      float driftY = cy + r * (0.28f - 0.14f * phase);
      RadialGradient grad = new RadialGradient(
        cx - r * (0.12f - 0.16f * phase), driftY, r * 1.18f,
        new int[] { cloudCol, midCol, topCol },
        new float[] { 0.08f, 0.56f, 1.0f },
        Shader.TileMode.CLAMP
      );
      paint.setShader(grad);
      canvas.drawCircle(cx, cy, r, paint);
      paint.setShader(null);

      // Subtle glossy highlight rim
      paint.setStyle(Paint.Style.STROKE);
      paint.setStrokeWidth(Math.max(1f, r * 0.05f));
      paint.setColor(Color.argb(65, 255, 255, 255));
      canvas.drawCircle(cx, cy, r - paint.getStrokeWidth(), paint);
      paint.setStyle(Paint.Style.FILL);
    }
  }

  /** Crisp downward telephone handset icon for the "Hang up" button. */
  private static final class HangUpIconView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    HangUpIconView(Context c) {
      super(c);
      paint.setColor(Color.rgb(28, 12, 12));
      paint.setStyle(Paint.Style.STROKE);
      paint.setStrokeCap(Paint.Cap.ROUND);
      paint.setStrokeJoin(Paint.Join.ROUND);
    }

    @Override protected void onDraw(Canvas canvas) {
      float w = getWidth(), h = getHeight();
      if (w <= 0 || h <= 0) return;
      paint.setStrokeWidth(Math.max(2f, h * 0.14f));
      Path arc = new Path();
      arc.moveTo(w * 0.14f, h * 0.64f);
      arc.quadTo(w * 0.50f, h * 0.12f, w * 0.86f, h * 0.64f);
      canvas.drawPath(arc, paint);

      paint.setStyle(Paint.Style.FILL);
      canvas.drawCircle(w * 0.18f, h * 0.68f, h * 0.16f, paint);
      canvas.drawCircle(w * 0.82f, h * 0.68f, h * 0.16f, paint);
      paint.setStyle(Paint.Style.STROKE);
    }
  }

  /** Crisp microphone icon with slash (Mute) or active mic (Unmute). */
  private static final class MicIconView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean isMuted = false;

    MicIconView(Context c) {
      super(c);
      paint.setColor(Color.rgb(34, 20, 20));
      paint.setStyle(Paint.Style.STROKE);
      paint.setStrokeCap(Paint.Cap.ROUND);
      paint.setStrokeJoin(Paint.Join.ROUND);
    }

    void setState(boolean muted, int color) {
      this.isMuted = muted;
      paint.setColor(color);
      invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
      float w = getWidth(), h = getHeight();
      if (w <= 0 || h <= 0) return;
      float sw = Math.max(1.8f, w * 0.105f);
      paint.setStrokeWidth(sw);

      // Mic capsule
      RectF capsule = new RectF(w * 0.34f, h * 0.12f, w * 0.66f, h * 0.58f);
      canvas.drawRoundRect(capsule, w * 0.16f, w * 0.16f, paint);

      // U-cradle
      RectF arc = new RectF(w * 0.21f, h * 0.28f, w * 0.79f, h * 0.72f);
      canvas.drawArc(arc, 10, 160, false, paint);

      // Stand + base
      canvas.drawLine(w * 0.50f, h * 0.72f, w * 0.50f, h * 0.88f, paint);
      canvas.drawLine(w * 0.34f, h * 0.88f, w * 0.66f, h * 0.88f, paint);

      // Slash across mic when showing "Mute" action (matching IMG_1607)
      if (!isMuted) {
        canvas.drawLine(w * 0.18f, h * 0.18f, w * 0.82f, h * 0.82f, paint);
      }
    }
  }
}
