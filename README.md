# VJ (Android) — v3.1.0

বাংলা-প্রথম Android AI অ্যাসিস্ট্যান্ট: Gemini টেক্সট চ্যাট, Gemini Live ভয়েস কল, 3D রোবট ক্যারেক্টার এবং ফোন কন্ট্রোল।

> **সরাসরি ডাউনলোড লিংক (সবসময় সর্বশেষ APK):**
> https://github.com/aivishal812-jpg/Vishal-Jarvis-AI/releases/latest/download/Vishal-Jarvis-2.9.1.apk

## APK ডাউনলোড

1. উপরের লিংকে ট্যাপ করুন — সরাসরি `.apk` নামবে। অথবা **Releases** অংশে গিয়ে সর্বশেষ `Vishal-Jarvis-<ভার্সন>.apk` নিন।
2. ফোনে "Unknown apps install" (Install unknown apps) অনুমতি দিয়ে ইনস্টল করুন।
3. এই ভার্সন থেকে প্রতিটি বিল্ড একই কী-তে সাইন হয়, তাই নতুন APK পুরনোটার **উপরেই আপডেট** হিসেবে বসবে; ডেটা মুছবে না।
   আগের অন্য-কী-তে সাইন করা কোনো ভার্সন থাকলে শুধু সেই একবারই আনইনস্টল করতে হবে।
4. Actions → **Artifacts** (zip) পথটি এখনো আছে, কিন্তু দৈনন্দিন ব্যবহারে উপরের সরাসরি লিংকই সহজ।

## v2.7.2-এ নতুন
- **নাম বদল: VJ** — app-এর নাম এখন VJ (launcher, notification/island-এ "VJ Voice"); "Hey Jarvis"-এর পাশাপাশি "Hey VJ" বললেও জাগবে। Package একই, তাই update install-এ data থাকবে।

## v2.7.1-এ নতুন
- **নতুন app logo:** গাঢ় teal বর্গ, amber frame, সাদা voice-waveform — home screen icon, notification/island avatar, widget, tile আর splash, সব জায়গায় একই logo।

## v2.7.0-এ নতুন
- **Start chime পুরোটা বাজবে:** Live চালুর chime মাঝপথে কেটে যেত (Telecom call/mic চালু হয়ে audio mode বদলে দিত); এখন chime শেষ হওয়ার পরেই call/mic চালু হবে।
- **iPhone-এর মতো smooth UI:** drawer, Settings, chat sheet, button press — সব জায়গায় একই spring transition, GPU-only animation।
- **Karaoke transcript:** Jarvis যে শব্দটা বলছে ঠিক তখনই সেটা উপরে দেখা যাবে; শেষ লাইনও বলার সময়ই আসবে, পরে নয়।

## v2.6.1-এ নতুন
- **Recents swipe-এ call-cut sound fix:** Live বন্ধ করার পর Recents থেকে swipe করলে আর কোনো শব্দ হবে না; hangup-এর সময়ই Telecom call পুরোপুরি disconnect হবে, chime শুধু hangup-এ একবার বাজবে।

## v2.6.0-এ নতুন
- **Side drawer = আগের chat:** ChatGPT/Gemini-র মতো drawer-এ Previous chats তালিকা (ট্যাপে খুলবে, 🗑 দিয়ে ডিলিট), উপরে New chat; আগের history নিজে থেকেই প্রথম chat হিসেবে migrate হবে। Voice Live কথাও chat-এ save হবে।
- **Duplicate button সরানো:** home-এর উপরে ডানদিকের chat/gear button নেই; শুধু বাঁদিকে drawer button, সমান margin-এ।
- **My Info + Settings:** drawer-এর নিচে বাঁদিকে গোল My Info (নাম, Gmail, জন্মতারিখ, ফোন, ঠিকানা — শুধু ফোনেই save), ডানদিকে Settings।

## v2.4.0-এ নতুন
- **Home alignment fix:** menu / chat / gear একই baseline, একই 48px size; নিচে composer / camera / mic একই line-এ; drawer row গুলোও সমান grid-এ।
- **Settings নতুন Claude-style:** পুরো screen জুড়ে Settings page, মাঝখানে title, grouped rounded card list (Connection, Voice and sound, Appearance, Memory, Permissions, Conversation & device, Jarvis Pro, Advanced, About) — row ট্যাপ করলে subpage-এ আগের সব control।
- **3D Cloud Studio Keys ডিলিট:** ওই section, key field আর stored key সব সরানো হয়েছে; ফ্রি 3D studio/Sketchfab search আগের মতোই চলবে, কোনো key লাগবে না।

## v2.3.4-এ নতুন
- **Chime fix:** Live চালু/hangup chime BeepMuter-এর mute-এ আটকে নীরব ছিল; এখন exempt, media stream-এ স্পষ্ট বাজবে।

## v2.3.3-এ নতুন
- **Live call chime:** Live চালু আর hangup — দুই সময়ই একই smooth two-note sound (ChatGPT-স্টাইল), island থেকে hangup করলেও বাজবে।

## v2.3.2-এ নতুন
- **HyperIsland expanded card ChatGPT layout:** উপরে ring avatar + "Jarvis Voice • Jarvis" + timer, নিচে পুরো চওড়া দুটো pill button — গোলাপি/লাল **Hang up** আর হালকা **Mute/Unmute** (icon + লেখা)।

## v2.3.1-এ নতুন
- **HyperIsland pill layout (ChatGPT-স্টাইল):** pill-এ শুধু Jarvis-এর dotted ring + timer (কোনো লেখা/কালো বৃত্ত নয়); ট্যাপ করলে লাল **Hang up** আর ধূসর **Mute/Unmute** লেখাসহ button।

## v2.3.0-এ নতুন
- **Background voice call (ChatGPT-স্টাইল):** Live চলার সময় Home/Back করলে সিস্টেমের ongoing-call pill/island আসবে — Xiaomi HyperOS-এ HyperIsland pill, ট্যাপ করলে Hang up + Mute সহ কার্ড; অন্য ফোনে সিস্টেম call notification/dock। Self-managed Telecom call + CallStyle notification, কোনো fake overlay নয়।

## v2.2.1-এ নতুন

- **Orb অর্ধেক কাটা bug fix:** quality tier কমলে particle buffer-এর প্রথম অংশই আঁকা হত, আর সেগুলো ছিল শুধু নিচের অর্ধেক — তাই orb-এর উপরের অর্ধেক সমানভাবে কাটা দেখাত। এখন particle order shuffle করা, যেকোনো tier-এই পুরো গোল orb।
- **Live camera সর্বোচ্চ quality:** প্রতিটি ফোনে তার camera-র maximum অনুযায়ী চলবে — 4K60 থাকলে 4K60, 1080p60 থাকলে 1080p60। Camera চালু হলে উপরে badge-এ আসল quality দেখাবে (যেমন `4K · 60fps`)।

## v2.2.0-এ নতুন

- **Orb renderer নতুন করে লেখা:** গোল (round) উজ্জ্বল particle sphere, reference video-র মতোই — Connecting-এ পাতলা dotted ring, শুনলে বড় sphere, বললে ছোট sphere নিচে মাঝখানে। আগের crescent ring, বিশাল brown glow আর dim particles-এর bug গেছে।
- **Smoothness:** একটাই WebGL draw (glow এখন shader-এ), কম particles, কোনো CSS blur/gradient repaint নয় — 60–120Hz-এ মসৃণ চলার জন্য।
- **পরিষ্কার stage:** model pill সরিয়ে drawer-এ নেওয়া হয়েছে; অ্যাপ খুললেই charcoal orb screen, কালো screen নয়।

## v2.1.8-এ নতুন

- **ক্যামেরা বনাম স্ক্রিন আলাদা:** Live camera চালু থাকলে “এটা কী জিনিস” জাতীয় প্রশ্নের উত্তর আসবে শুধু ক্যামেরার ভিডিও থেকে — Jarvis আর ফোনের স্ক্রিন পড়তে যাবে না বা accessibility-র কথা বলবে না। স্ক্রিন পড়া হবে শুধু ক্যামেরা বন্ধ অবস্থায়, যখন স্পষ্ট করে স্ক্রিনের কথা জিজ্ঞাসা করা হবে।
- **Orb আর কাটবে না:** গোল orb-এর উপরের অংশ যাতে কখনো স্ক্রিনের বাইরে না যায়, তার জন্য geometry clamp যোগ হয়েছে।
- **60–120Hz smoothness:** display-এর refresh rate বুঝে frame budget ধরে অ্যানিমেশন নিজে মানিয়ে নেবে; ক্যামেরা ফ্রেম encode এখন background-এ হবে যাতে orb আটকে না যায়।

## v2.1.7-এ নতুন

- **Live Camera:** Voice Live-এ ভিডিও বোতাম টিপলে লাইভ ক্যামেরা প্রিভিউ পুরো স্ক্রিনে আসবে, Jarvis ফ্রেম দেখে প্রশ্নের উত্তর দিতে পারবে (“এটা কী দেখছ?”)। সামনে/পিছনে ক্যামেরা বদলানোও যাবে।
- **✕ বোতাম ঠিক করা:** Live-এ ✕ চাপলে আর ক্যামেরা খুলবে না — সেশন শেষ হয়ে home orb-এ ফিরবে।
- **কম ল্যাগ, বেশি স্টাইলিশ orb:** কথা বলার সময় orb এখন গলার তালে ঢেউ খেলবে ও হালকা ঘুরে বেড়াবে; অ্যানিমেশন আরও হালকা করা হয়েছে যাতে আটকে না যায়।

## v2.1.6-এ নতুন

- অ্যাপ খুললেই এখন particle-orb হোম স্ক্রিন: গাঢ় charcoal পটভূমিতে amber আভার বিন্দু-গোলক, “Say something...” — mic বা orb-এ ট্যাপ করলেই একই স্ক্রিনে Voice Live শুরু, Jarvis বললে orb ছোট হয়ে নিচে নামে আর teal আভা আসে, উপরে বাঁয়ে শব্দে শব্দে transcript।

## v2.1.5-এ নতুন

- Voice Live-এ নতুন particle orb ইন্টারফেস: শুনলে উষ্ণ amber আভা, Jarvis বললে teal আভা, sphere ছোট হয়ে নিচে নামে, উপরে শব্দে-শব্দে transcript; 120Hz পর্যন্ত মসৃণ animation।
- অ্যাপ এখন শুধু Gemini API key দিয়েই চলে (অন্য provider সরানো হয়েছে); Voice Live beep/connect-disconnect loop ফিক্স।

## v2.1.2-এ নতুন

- APK-এর আকার প্রায় **১৩ MB কমেছে**: অ্যাপের কোথাও ব্যবহার হয় না এমন কিছু ছবি/স্ক্রিন-রেকর্ডিং বান্ডল থেকে সরানো হয়েছে (অ্যাপের কোনো ফিচার বাদ যায়নি)।
- নতুন বিল্ড আর পুরনো রিলিজের সঙ্গে সংঘর্ষে ব্যর্থ হবে না, এবং সাইনিং কী Actions cache-এ সংরক্ষিত থাকে — ফলে ইন-প্লেস আপডেট সবসময় কাজ করবে।
- সরাসরি ডাউনলোড লিংক README-তে যোগ করা হয়েছে।

## v2.1.1-এ নতুন

- মাইক্রোফোন বারবার চালু হওয়ার "টিং" আওয়াজ আর আসবে না (অ্যাপ খোলা, বন্ধ বা ফোন লক — সব অবস্থায়)। Jarvis Pro → "Silence the microphone beep" দিয়ে বন্ধ/চালু করা যায়।

## v2.1.0-এ নতুন

- স্ক্রিন লক থাকলেও ব্যাকগ্রাউন্ডে "Hey Jarvis" / "জার্ভিস" / "Hey service" শোনে।
- একবারে বলুন: "Hey Jarvis, টর্চ জ্বালাও" — অ্যাপ না খুলে নিচে ছোট কার্ডে উত্তর দিয়ে নিজে বন্ধ হয়ে যায়।
- লক অবস্থায় টর্চ, ভলিউম, গান, রিমাইন্ডার, আবহাওয়া সরাসরি হয়; অ্যাপ খোলা/কল/মেসেজের আগে ফিঙ্গারপ্রিন্ট চায়।
- কম কথা বলে: এক-দুই লাইনের ছোট উত্তর।
- কিবোর্ডের (Gboard) ভয়েস টাইপিং বা অন্য অ্যাপ মাইক ব্যবহার করলে Jarvis নিজে থেকে থেমে যায়, পরে আবার শোনে।

## v2.0.0-এ নতুন

| ফিচার | কীভাবে ব্যবহার করবেন |
|---|---|
| "Hey Jarvis" ওয়েক ওয়ার্ড | Settings → Jarvis Pro → চালু করুন। বললেই ভয়েস কল খুলবে |
| রিমাইন্ডার (অ্যাপ বন্ধ থাকলেও) | "remind me in 10 minutes to drink water" / "কাল সকাল ৮টায় মনে করিয়ে দিও…" |
| কুইক নোট | "এটা নোট করে রাখো…", "show my notes" |
| নোটিফিকেশন পড়া | "read my notifications" / "নোটিফিকেশন পড়ো" (Pro settings-এ অনুমতি দিন) |
| ক্যালেন্ডার পড়া | "আজ আমার কী কী কাজ আছে?" |
| আবহাওয়া | "weather in Kolkata" (হোম সিটি সেট করা যায়) |
| ডেইলি ব্রিফিং | "good morning" — সময়, আবহাওয়া, ক্যালেন্ডার, রিমাইন্ডার, নোটিফিকেশন |
| ফোন খোঁজা | "find my phone" — জোরে রিং বাজবে |
| ছবি দেখে উত্তর | চ্যাট বক্সের ক্যামেরা বাটনে ছবি তুলুন/বাছুন, তারপর প্রশ্ন করুন |
| ফিঙ্গারপ্রিন্ট লক | কল ও মেসেজ পাঠানোর আগে ফিঙ্গারপ্রিন্ট/স্ক্রিন লক চাইবে (ঐচ্ছিক) |
| Quick Settings টাইল ও হোম উইজেট | এক ট্যাপে Jarvis ভয়েস |
| ডিফল্ট অ্যাসিস্ট্যান্ট | হোম বাটন চেপে ধরলে Jarvis খুলতে পারে |
| ব্যাকআপ/রিস্টোর | মেমরি, নোট, রিমাইন্ডার, সেটিংস (API key বাদে) |
| ক্র্যাশ লগ | ক্র্যাশ হলে লগ দেখা/শেয়ার করা যায় |
| ব্যাকআপ মডেল | মূল Gemini মডেল ব্যস্ত থাকলে অন্য মডেলে স্বয়ংক্রিয়ভাবে চেষ্টা |

## নিজে বিল্ড করা

- GitHub Actions: `main`-এ push করলেই `.github/workflows/build-apk.yml` APK বানায়।
- Linux/macOS: `ANDROID_HOME=... JAVA_HOME=... bash scripts/build-android.sh`
- Windows: `npm run build:android`
- Android Studio: `android/` ফোল্ডার খুলুন (Gradle wrapper যুক্ত আছে)।

APK সাইনিং: রিপোর `ANDROID_KEYSTORE_BASE64` ও `ANDROID_KEYSTORE_PASSWORD` সিক্রেট থাকলে প্রতিটি বিল্ড একই কী-তে সাইন হয়, ফলে নতুন APK পুরনোটার উপর আপডেট হিসেবে ইনস্টল হবে।

## দরকার

- Android 8.0+ ফোন, নিজের Gemini API key (অ্যাপের Settings-এ দিন)।
- ওয়েক ওয়ার্ডের জন্য Google অ্যাপের স্পিচ রিকগনাইজার।

বিস্তারিত: `README-BN.md`, `android/README.md`, `ANDROID-SOURCE-NOTES.md`।


<!-- audio pipeline v2.9.1 -->
