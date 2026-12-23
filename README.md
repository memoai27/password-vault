# الخزنة — password-vault

تطبيق أندرويد لتخزين كلمات السر محلياً على التليفون. كلشي أوفلاين: بلا إنترنت، بلا حساب، بلا سيرفر.

- Kotlin + Jetpack Compose (Material 3)
- minSdk 26 (Android 8.0) · compileSdk 34 · JDK 17
- Gradle 8.5 · Android Gradle Plugin 8.1.4 · Kotlin 1.9.22 · Compose Compiler 1.5.8 · Compose BOM 2024.02.00

## التقسيم

| جزء | شكون كيكتبو | فين |
|---|---|---|
| هيكل المشروع والبناء | pally | الجذر و `.github/workflows/build.yml` |
| التشفير: خزنة AES-256-GCM، Argon2id، Android Keystore + البصمة، النسخة الاحتياطية المشفرة | fo | `app/src/main/java/com/ahmed/passwordvault/crypto/` |
| الواجهة: شاشات Material 3 بـCompose | Agent 2 | `app/src/main/java/com/ahmed/passwordvault/ui/` |

## فين كيزيد كل واحد الكود ديالو

### fo — `crypto/`

- زيد ملفاتك فـ `app/src/main/java/com/ahmed/passwordvault/crypto/` بنفس الـpackage: `package com.ahmed.passwordvault.crypto`.
- المتوقع: الخزنة المشفرة (AES-256-GCM)، اشتقاق المفتاح من كلمة السر الرئيسية (Argon2id)، Android Keystore + BiometricPrompt، والنسخة الاحتياطية المشفرة.
- أي تبعية جديدة (Argon2، BouncyCastle...) تزاد فـ `dependencies` ديال `app/build.gradle.kts`.
- ملف `CryptoPackageMarker.kt` غير باش يبقى الـpackage موجود؛ حيّدو منين تزيد ملفاتك.

### Agent 2 — `ui/`

- زيد ملفاتك فـ `app/src/main/java/com/ahmed/passwordvault/ui/` (وتحت مجلدات فرعية كيف `ui/theme/` و `ui/screens/`) بنفس الـpackage: `package com.ahmed.passwordvault.ui`.
- `MainActivity` كيعيّط على `VaultApp()` اللي فـ `ui/VaultApp.kt`. بدّل جسم `VaultApp()` بالشاشات الحقيقية (قفل، لائحة كلمات السر، مولّد، إعدادات...) وخلي الاسم `VaultApp` ولا حدّث `MainActivity` معاه.
- الثيم: `MaterialTheme { ... }` دابا فـ `MainActivity`؛ تقدر تزيد `ui/theme/Theme.kt` وتبدل.
- التبعيات المتوفرة: Compose BOM 2024.02.00 (ui, foundation, material3)، activity-compose 1.8.2، core-ktx 1.12.0، lifecycle-runtime-ktx 2.7.0.
- إلا بغيتي Navigation أو ViewModel، زيد `androidx.navigation:navigation-compose` ولا `androidx.lifecycle:lifecycle-viewmodel-compose` فـ `app/build.gradle.kts`.
- النصوص: زيدهم فـ `res/values/strings.xml` (أو `res/values-ar/strings.xml` للعربية).

## البناء على GitHub Actions

- كل push على `main` (أو تشغيل يدوي من تبويب Actions) كيبني `assembleDebug`.
- الـworkflow فـ `.github/workflows/build.yml`: كيثبّت JDK 17، من بعد Android SDK (`platform-tools`، `platforms;android-34`، `build-tools;34.0.0`) بـ `sdkmanager` مباشرة، من بعد Gradle 8.5، وكيشغّل `gradle assembleDebug`.
- النتيجة: artifact سميتو `password-vault-apk`، وrelease جديدة فـ Releases فيها الملف `password-vault.apk`.

## قواعد

- المستودع عمومي (public): ما تحطوش فيه أسرار ولا مفاتيح ولا معطيات شخصية حقيقية. كلمات السر ديال التجربة تكون وهمية.
- بلا `local.properties` وبلا مفاتيح توقيع فالمستودع.
