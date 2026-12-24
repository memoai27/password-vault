# كود التشفير (fo)

هاد الملفات يدمجو ف app/src/main/java/com/ahmed/passwordvault/crypto/ (بدل CryptoPackageMarker.kt، يمسح).

## حاجة وحدة كتحتاج تزيد ف app/build.gradle.kts ف dependencies:
```
implementation("org.bouncycastle:bcprov-jdk18on:1.78.1")
```

## شنو كاين:
- VaultCrypto.kt: Argon2id (من Bouncy Castle، ماشي مكتوبة بيدنا)، AES-256-GCM، Keystore + بصمة (BiometricPrompt). شكل ملف الخزنة: VLT1 | salt | sealedDek | GCM(json).
- EncryptedBackup.kt: تصدير/استيراد مشفر بكلمة سر مستقلة (BK1). 100% أوفلاين.
- BackupJson.kt: JSON عبر org.json (مدمج فأندرويد، بلا dependencies زيادة).

الملفات كتبو ب package com.ahmed.passwordvault.crypto، واجدين للكومبايل مباشرة. من بعد نكملو اختبار مشترك (wrong password, tamper, fingerprint enroll/invalidate).

## قائمة الاختبارات المشتركة (متفق عليها Dec 23-24)
1. ملف مشفر تبدلو حتى بايت واحد: GCM خاصو يرفض (tamper).
2. بداية ملف BK1 ناقصة أو كلمة سر التصدير غالطة: رسالة واضحة، ماشي crash.
3. استيراد فوق خزنة عامرة: المنع بالافتراضي، والواجهة تطلب تأكيد صريح باش يعوض الخزنة. الدمج (merge) مؤجل لمرحلة من بعد.
4. كلمة سر رئيسية ضعيفة: تردد بصري فالواجهة.
5. باسوورد طويل بالعربية ورموز خاصة: يخدم عادي.
6. خزنة خاوية: التصدير فاض ولا رسالة واضحة، ماشي خطأ.
7. إلغاء البصمة فمنتصف الفتح: الخزنة تبقى مقفلة.
