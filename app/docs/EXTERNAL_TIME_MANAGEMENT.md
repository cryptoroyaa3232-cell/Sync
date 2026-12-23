# External Time Management Integration (Sync)

مستندات فنی ماژول اختیاری **اتصال به مدیریت زمان خارجی** در پروژه **Sync**.

## ۱. معماری ماژول

این ماژول به‌صورت کاملاً مستقل و اختیاری (خاموش در نصب اولیه) طراحی شده و روی معماری Adapter-Based قرار دارد:

- **`ExternalTimeModels.kt`**: مدل داده استاندارد داخلی (`ExternalTimeRule`)، وضعیت‌های واقعی اتصال (`ExternalConnectionStatus`)، وضعیت همگام‌سازی هر قانون (`ExternalRuleSyncState`) و مبدل به مدل موجود `AppPolicy` (`ExternalTimeRuleMapper`).
- **`ExternalTimeSyncEngine.kt`**: موتور خالص JVM برای اعتبارسنجی ورودی، هش محتوا (SHA-256)، تشخیص تغییر/تعارض/نسخه قدیمی/حذف، تعیین دستگاه‌های مقصد و زمان‌بندی کم‌مصرف هماهنگ با `PerformanceMode`.
- **`ExternalTimeAdapters.kt`**: قرارداد `ExternalTimeSourceAdapter`، رجیستری `ExternalAdapterRegistry`، پارسر JSON/CSV و پیاده‌سازی چهار Adapter (سه مسیر واقعی + یک افشای صادقانه عدم پشتیبانی).
- **`ExternalTokenCipher.kt`**: رمزنگاری توکن‌های Bearer فید HTTPS با `Android Keystore (AES-256-GCM)` و Base64 امن (API 24+).
- **`ExternalTimeEntities.kt`**: جداول جدید Room نسخه ۵ (`external_time_sources`, `external_time_rules`, `external_sync_logs`) با `MIGRATION_4_5` کاملاً افزایشی و بدون تغییر جداول قبلی.
- **`ExternalTimeCoordinator.kt`**: مدیریت وضعیت، اجرای Adapterها، ثبت لاگ، قطع اتصال بدون حذف قوانین محلی و ارسال قوانین تأییدشده از طریق خط لوله موجود Sync (`syncPolicyToAllTransports`).
- **`ExternalTimeSettingsSection.kt`**: زیرصفحه تنظیمات با عنوان **اتصال به مدیریت زمان خارجی**.

## ۲. نحوه ساخت Adapter جدید

برای اتصال یک برنامه رسمی جدید بدون تغییر هسته سیستم:
1. کلاس جدیدی بسازید که `ExternalTimeSourceAdapter` را پیاده‌سازی کند.
2. `describeCapability()` را با وضعیت دقیق (`SUPPORTED_CONNECTED`، `PERMISSION_REQUIRED` یا `UNSUPPORTED`) و راهنمای دسترسی پر کنید.
3. در متد `fetch(...)` فقط فیلدهایی را که منبع واقعاً ارائه می‌دهد مقداردهی کنید (سایر فیلدها `null` بمانند).
4. Adapter جدید را در `ExternalAdapterRegistry` ثبت کنید.

## ۳. منابع پشتیبانی‌شده و محدودیت واقعی اندروید

| منبع | وضعیت | خودکار / دستی | توضیح |
|---|---|---|---|
| فایل ساختاریافته (SAF JSON/CSV) | پشتیبانی‌شده | دستی | انتخاب فایل از طریق Storage Access Framework بدون مجوز حافظه. |
| اشتراک‌گذاری / باز کردن فایل (`Intent`) | پشتیبانی‌شده | دستی | پشتیبانی از `ACTION_SEND` و `ACTION_VIEW` فقط وقتی ماژول فعال است. |
| فید / API رسمی HTTPS | پشتیبانی‌شده | خودکار / دستی | فقط `https://`، پشتیبانی `Bearer` رمزنگاری‌شده و `ETag` (`304 Not Modified`). |
| Digital Wellbeing اندروید | **منبع پشتیبانی نمی‌شود** | غیرفعال | اندروید API عمومی برای خواندن `App Timer` ارائه نمی‌دهد؛ اتصال جعلی یا استخراج UI ساخته نشده است. |

## ۴. مدل داده استاندارد

هر قانون (`ExternalTimeRule`) شامل این فیلدهاست و فیلدهای غایب **هرگز حدس زده نمی‌شوند**:
- `externalRuleId`, `sourceId`, `sourceType`, `packageId`, `appLabel`
- `dailyLimitMinutes?`, `weeklyLimitMinutes?`
- `scheduleStartMinute?`, `scheduleEndMinute?`, `activeDaysMask?`, `customSchedules`
- `breakIntervalMinutes?`, `breakDurationMinutes?`
- `sourceUpdatedAtEpochMs?`, `sourceTimeZoneId?`, `sourceVersion`, `contentHash`
- `enabledInSource`, `syncState`, `previousDailyLimitMinutes?`, `conflictingManualPolicyId?`, `targetDeviceIds`, `lastSyncedPolicyId?`, `softDisabledAtEpochMs?`

## ۵. روش همگام‌سازی و استفاده مجدد از هسته Sync

1. دریافت داده از Adapter و اعتبارسنجی (حداکثر `512 KB` و `200` قانون، رد کلیدهای حساس مثل `token`/`secret`/`password`/`apiKey`).
2. تطبیق در `ExternalTimeSyncEngine.reconcile(...)` و نمایش پیش‌نمایش در تنظیمات.
3. تأیید کاربر و انتخاب دستگاه‌های مقصد (دستگاه مبدأ به‌صورت پیش‌فرض **مستثنی** است تا دو موتور محدودیت روی یک گوشی تداخل نکنند؛ برای تغییر آن کلید سراسری اختیاری در تنظیمات وجود دارد).
4. تبدیل به `AppPolicy` با پیشوند منشأ `EXT:<sourceType>:<sourceId>` و شناسه قطعی `ext_<hash>`.
5. ارسال از طریق `FocusSyncViewModel.syncPolicyToAllTransports` → `FocusSyncRepository` / `HouseholdSyncService` (Firestore) و `LanSyncEngine` (AES-256-GCM) → اجرا روی مقصد توسط `BackgroundCrossDeviceAgent` / `OfflineEnforcementEngine` / `AppBlockingService`.

**گارد امنیتی مهم:** اگر `effectiveTargets` خالی باشد و کلید «اعمال روی دستگاه مبدأ» خاموش باشد، قانون ارسال نمی‌شود (زیرا `OfflineEnforcementEngine` مقدار خالی `targetDeviceIds` را برای همه دستگاه‌ها از جمله مبدأ اعمال می‌کند).

## ۶. مدیریت تعارض، نسخه و حذف

- **تعارض با قانون دستی**: قانون دستی Sync بدون تأیید صریح کاربر در UI بازنویسی نمی‌شود (`CONFLICT_MANUAL`).
- **محافظت در برابر نسخه قدیمی**: اگر `sourceVersion` کمتر یا زمان به‌روزرسانی در همان نسخه قدیمی‌تر باشد، تغییر نادیده گرفته می‌شود.
- **حذف در منبع خارجی**: در Snapshot کامل، قانون خارجی به‌صورت موقت غیرفعال (`REMOVED_IN_SOURCE`) و علامت‌گذاری می‌شود تا کاربر تصمیم بگیرد (حفظ یا تأیید حذف). در `ShareIntent` ناقص، قوانین قبلی حذف نمی‌شوند.
- **قطع اتصال منبع**: اعتبارنامه‌ها و `autoSync` پاک می‌شوند، اما قوانین محلی تأییدشده Sync حذف نمی‌شوند.

## ۷. مجوزها و امنیت

- هیچ مجوز حافظه جدیدی (`READ_EXTERNAL_STORAGE` / `READ_MEDIA_*`) اضافه نشده است (استفاده از SAF).
- هیچ Foreground Service جدیدی ایجاد نشده است؛ همگام‌سازی خودکار فقط هنگام باز بودن صفحه و اتصال آنلاین روی `ON_RESUME` و با هماهنگی `PerformanceMode` (`ULTRA_BATTERY_SAVER` متوقف، `OPTIMIZED` دو برابر فاصله) اجرا می‌شود.
- URLهای `http://` و آدرس‌های خصوصی/لوپ‌بک در `HttpsFeedAdapter` مسدود هستند (پارامتر تست صرفاً برای تست واحد لوپ‌بک است).
- توکن HTTPS با `Android Keystore (AES-256-GCM)` رمزنگاری می‌شود.

## ۸. نتایج تست‌ها (۱ تا ۱۲)

همه ۱۲ سناریو در `app/src/test/java/com/example/ExternalTimeIntegrationTest.kt` پوشش داده شده‌اند:
1. پیش‌فرض خاموش بودن ماژول و کلید مبدأ + گیت همگام‌سازی
2. پارس JSON و CSV واقعی، حفظ مقادیر `null`، و رد کلید حساس `apiKey`
3. تشخیص دقیق تغییر محدودیت روزانه (۳۰ به ۲۰ دقیقه)
4. انتقال فقط به دستگاه مقصد و عدم اعمال پیش‌فرض روی مبدأ در `OfflineEnforcementEngine`
5. محافظت از قانون دستی Sync تا تأیید صریح کاربر
6. غیرفعال‌سازی موقت قانون حذف‌شده در Snapshot کامل و حفظ در `ShareIntent` ناقص
7. جلوگیری از بازگشت نسخه/زمان قدیمی‌تر روی جدید
8. رمزنگاری/رمزگشایی توکن با `ExternalTokenCipher`
9. مدیریت خطای احراز هویت HTTP 401 (`PERMISSION_REQUIRED`)، رد `http://` غیرامـن و وضعیت `UNSUPPORTED` برای Digital Wellbeing
10. عدم اختلال در قوانین دستی فعلی Sync هنگام غیرفعال بودن ماژول
11. گیت مصرف باتری (صفحه خاموش، `ULTRA_BATTERY_SAVER`، `OPTIMIZED`) و هدر `If-None-Match` / پاسخ HTTP `304 Not Modified`
12. اعتبارسنجی نام پکیج، محدوده دقیقه و منطقه زمانی

## ۹. قابلیت‌هایی که هنوز پیاده‌سازی نشده‌اند

- همگام‌سازی دوره‌ای در پس‌زمینه عمیق (`WorkManager`) — عمداً در نسخه اول از بررسی کم‌مصرف `ON_RESUME` استفاده شد تا بیدارباش باتری ایجاد نشود.
- اتصال مستقیم به برنامه‌های شخص ثالثی که هنوز API رسمی مستند یا OAuth عمومی ارائه نداده‌اند.
- آزمون عملی با دو گوشی فیزیکی واقعی برای بررسی تعامل نهایی Cloud/LAN و رفتار مصرف باتری (در این محیط امولاتور/ADB در دسترس نیست).
