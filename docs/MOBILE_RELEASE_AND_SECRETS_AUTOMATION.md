# راهنمای امن و ساده ساخت APK / AAB و مدیریت Secretها (ویژه کار با موبایل)

اگر لپ‌تاپ یا سیستم دسکتاپ ندارید، **نیازی به ساخت فایل‌های Gradle یا امضای دستی روی گوشی نیست**. تمام مراحل بیلد، تست، اسکن امنیتی، امضای Release APK و AAB، و محاسبه SHA-256 به‌صورت خودکار روی **GitHub Actions** انجام می‌شود.

---

## ۱. چه فایل‌هایی آماده و خودکار شده‌اند؟

| فایل | کاربرد |
|---|---|
| `build.gradle.kts` | دو تسک امن جدید: `:verifyNoHardcodedSecrets` (اسکن نشت کلیدها) و `:verifyReleaseReadiness` (بررسی آماده بودن امضا بدون چاپ رمز) |
| `.github/workflows/android-release.yml` | بیلد خودکار **Debug APK**، **Signed Release APK**، **Signed Release AAB**، تست‌های بک‌اند و اندروید، امضاسنجی (`apksigner` / `jarsigner`)، `SHA256SUMS.txt` و پاک‌سازی امن کلید پس از اتمام |
| `.github/workflows/backend-ci.yml` | تست و بسته‌بندی خودکار سرور بک‌اند (`backend-dist.zip`) |
| `backend/.env.example` | الگوی کامل تمام متغیرهای محیطی سرور (بدون هیچ کلید واقعی) |
| `scripts/setup_afrina_secrets.sh` | اسکریپت یک‌دستوری برای ساخت کلید امضای ۴۰۹۶ بیتی، تولید Secretهای تصادفی بک‌اند، بکاپ رمزگذاری‌شده AES-256 و آپلود مستقیم به GitHub Secrets |
| `.gitignore` | مسدودسازی کامل کامیت شدن `*.jks`، `*.keystore`، `.env`، `backend/.env`، دیتابیس‌ها و فایل‌های موقت CI |

---

## ۲. ساده ترین روش امن از روی موبایل (۱۵ دقیقه، بدون کپی‌پیست Base64!)

1. در مرورگر موبایل وارد **GitHub** شوید و پروژه آفرینا را به یک ریپازیتوری **Private** منتقل/سینک کنید.
2. از مرورگر موبایل وارد **Google Cloud Shell** (رایگان) شوید:
   ```bash
   git clone https://github.com/<USER>/<REPO>.git
   cd <REPO>
   gh auth login
   bash scripts/setup_afrina_secrets.sh
   ```
3. این اسکریپت به‌طور خودکار:
   - کلید امضای رسمی `my-upload-key.jks` (۴۰۹۶ بیتی) می‌سازد؛
   - رمزهای قوی تصادفی تولید می‌کند (بدون نمایش روی صفحه)؛
   - فایل `backend/.env` را با رمزهای امن پر می‌کند؛
   - یک بکاپ رمزگذاری‌شده (`*.tar.gz.enc`) می‌سازد تا در Google Drive یا Password Manager نگه دارید؛
   - هر ۴ Secret امضای اندروید را مستقیم در **GitHub Actions Secrets** ثبت می‌کند:
     - `ANDROID_KEYSTORE_BASE64`
     - `ANDROID_KEYSTORE_PASSWORD`
     - `ANDROID_KEY_ALIAS`
     - `ANDROID_KEY_PASSWORD`
4. (اختیاری برای App Check در نسخه Play Store) مقدار `RECAPTCHA_SITE_KEY` را نیز در بخش GitHub Secrets اضافه کنید.
5. حالا هر زمان از **اپ موبایل GitHub**:
   - وارد تب **Actions** شوید؛
   - `AFRINA Android CI/CD` را انتخاب و **Run workflow** را بزنید؛
   - اگر می‌خواهید پیش‌نویس خصوصی (Draft) ساخته شود، گزینه `create_draft_release` را روشن و `release_tag` را مثلاً `v1.0.0` بگذارید؛
   - فایل‌های **APK امضاشده**، **AAB امضاشده** و **SHA256SUMS.txt** را مستقیم دانلود کنید!

---

## ۳. هشدارهای امنیتی حیاتی (حتماً رعایت کنید)

- **هرگز** کلیدهای هوش مصنوعی (`AFRINA_GEMINI_API_KEY`, `AFRINA_OPENROUTER_API_KEY`, `AFRINA_HF_TOKEN`, `AFRINA_TELEGRAM_BOT_TOKEN`) را داخل فایل APK اندروید یا در کد نگذارید — جای آن‌ها فقط روی سرور (`backend/.env` یا Secrets Manager سرور) است.
- اگر در پروتوتایپ از کلید مستقیم `GEMINI_API_KEY` در پنل **Secrets** محیط AI Studio استفاده می‌کنید، **APK تولیدشده را به‌صورت عمومی منتشر نکنید** چون فایل‌های APK به‌سادگی دیکامپایل می‌شوند.
- **هرگز** فایل `my-upload-key.jks` یا رمز آن را در چت، تلگرام یا Git ارسال نکنید. فقط نسخه رمزگذاری‌شده `.enc` را در جای امن بکاپ بگیرید.
- بدون تست روی **گوشی اندرویدی واقعی**، نسخه را به‌صورت عمومی در Google Play یا فروشگاه‌های دیگر منتشر نکنید.
