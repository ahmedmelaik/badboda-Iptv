# Badboda IPTV

مشغّل IPTV لأندرويد، بيشتغل على الجوال والتابلت وAndroid TV بنفس الـ APK.
التطبيق مشغّل بس، ومش بيوفّر أي قنوات أو محتوى. المستخدم هو اللي بيضيف الاشتراك بتاعه.

## المميزات (النسخة 1.0)
- حسابات **Xtream Codes**، وقوائم **M3U** من رابط أو ملف على الجهاز
- قنوات مباشرة وأفلام ومسلسلات، والمسلسلات مقسّمة مواسم وحلقات
- الأقسام: عمود جانبي على التلفزيون والتابلت، وشرايح أفقية على الجوال
- البحث والمفضلة (اضغط مطوّلًا على أي عنصر)
- المشغّل مبني على Media3/ExoPlayer ويدعم HLS وTS وMP4 وMKV، واختيار الصوت والترجمة والسرعة
- على التلفزيون: أسهم الريموت فوق وتحت بتقلّب بين القنوات، وزرار CH+/CH- كمان
- الفيلم بيكمّل من المكان اللي وقفت عنده، والحلقة اللي بعدها بتشتغل لوحدها
- إعادة الاتصال تلقائيًا لما البث المباشر يقطع
- الواجهة عربي وإنجليزي، والاتجاه من اليمين للشمال
- الخطوط: **Ubuntu** للحروف اللاتينية و**Noto Kufi Arabic** للعربي، والاتنين متجمّعين في نفس النص (Android 10 وأحدث)
- بانر للتلفزيون وأيقونة adaptive

## التقنيات
Kotlin و Jetpack Compose (Material 3) و Media3 و OkHttp و kotlinx.serialization و DataStore و Coil.
أقل إصدار أندرويد 8.0 (API 26)، والـ target هو API 35.

## البناء
**من Android Studio:** افتح المجلد واستنّى الـ Sync، وبعدين Run.

**من GitHub من غير كمبيوتر قوي:** ارفع المشروع على repo عندك. ملف `.github/workflows/build.yml` هيبني:
- `app-debug.apk`: تثبّته على الجوال أو التلفزيون للتجربة
- `app-release.aab`: للرفع على Google Play

هتلاقي الملفات في Actions ← آخر build ← Artifacts.

### التوقيع للنشر على Google Play
1. اعمل مفتاح upload مرة واحدة واحتفظ بيه في مكان آمن:
   `keytool -genkey -v -keystore upload.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload`
2. ضيف الـ Secrets دي في GitHub (Settings ← Secrets ← Actions):
   `KEYSTORE_BASE64` (الناتج من `base64 -w0 upload.jks`)، و`KEYSTORE_PASSWORD`، و`KEY_ALIAS`، و`KEY_PASSWORD`

## ملاحظات لـ Google Play
- في وصف التطبيق وصوره، ما تعرضش قنوات أو أفلام أو شعارات ليها حقوق، وما تكتبش إن التطبيق "فيه قنوات".
  اكتب إنه مشغّل والمستخدم بيضيف قايمته. الرسالة دي موجودة كمان جوّه التطبيق في شاشة الترحيب.
- فعّل Android TV في Play Console (Release ← Setup ← Advanced settings ← Form factors) وارفع صور ليها.
- صور المتجر موجودة في `store/`: أيقونة 512 وصورة Feature Graphic بمقاس 1024×500.

## تراخيص الخطوط
- Ubuntu Font: تحت Ubuntu Font Licence 1.0، النص في `licenses/Ubuntu-UFL.txt`
- Noto Kufi Arabic: تحت SIL Open Font License 1.1، النص في `licenses/NotoKufiArabic-OFL.txt`
  (اتعمل منه نسخ ثابتة بأوزان 400 و500 و700 من الخط المتغيّر)

## اللي ممكن يتضاف بعد كده
دليل البرامج EPG/XMLTV، والرقابة الأبوية بـ PIN، والتسجيل، وعرض أكتر من قناة في نفس الوقت، وPicture-in-Picture على الجوال، وفك صوت AC3/EAC3 بـ FFmpeg، وCatch-up.
