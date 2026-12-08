# NovaTV

تطبيق Android متكامل (جوال + تابلت + Android TV) بواجهة عربية حديثة.

## ما الموجود
- شاشة Splash مع توجيه تلقائي (TV / Mobile)
- واجهة جوال: Hero + أقسام + تصنيفات + بحث + تفاصيل + مشغل
- واجهة Android TV: قائمة جانبية + Hero + صفوف محتوى + تنقل بالريموت (DPAD/Focus)
- مشغل فيديو مبني على Media3 (ExoPlayer) جاهز لاستقبال روابط HLS/DASH/MP4
- بيانات تجريبية (MockData) فقط للعرض — **لا يوجد ربط مصادر محتوى حالياً**
- نقطة واضحة للربط لاحقاً: `app/src/main/java/com/novatv/app/data/`

## بناء APK
### الخيار 1: Android Studio (الأسهل)
1. افتح المجلد `NovaTV` في Android Studio
2. انتظر Gradle Sync
3. Build > Build Bundle(s) / APK(s) > Build APK(s)

### الخيار 2: سطر الأوامر (يتطلب Android SDK + JDK 17)
```bash
gradle assembleDebug
```
الناتج: `app/build/outputs/apk/debug/app-debug.apk`

### الخيار 3: GitHub Actions
ادفع المشروع إلى GitHub وسيقوم workflow `.github/workflows/build-apk.yml` ببناء APK ورفعه كـ Artifact.

## ربط المحتوى لاحقاً
- عدّل/استبدل `MockData.kt` بمصدر حقيقي (API/JSON/Panel)
- كل عنصر يستخدم `streamUrl` للمشغل
- يدعم HLS/M3U8/DASH عبر Media3

## المتطلبات
- minSdk 21
- targetSdk 35
- Java 17 / Kotlin
