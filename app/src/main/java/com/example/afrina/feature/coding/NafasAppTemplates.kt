package com.example.afrina.feature.coding

/**
 * Ready-made starter multi-file app templates inside Nafas Coding Studio
 * so users never start from a blank workspace.
 */
data class NafasAppTemplate(
    val id: String,
    val titleFa: String,
    val titleEn: String,
    val descriptionFa: String,
    val files: Map<String, String>,
)

object NafasAppTemplates {

    val all: List<NafasAppTemplate> = listOf(
        NafasAppTemplate(
            id = "landing_shop",
            titleFa = "لندینگ‌پیج فروشگاهی",
            titleEn = "Shop Landing Page",
            descriptionFa = "صفحه فرود واکنش‌گرای فارسی (HTML/CSS/JS) آماده انتشار",
            files = mapOf(
                "index.html" to """
                    <!DOCTYPE html>
                    <html lang="fa" dir="rtl">
                    <head>
                      <meta charset="UTF-8" />
                      <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                      <title>فروشگاه اختصاصی من</title>
                      <link rel="stylesheet" href="styles.css" />
                    </head>
                    <body>
                      <header class="hero">
                        <h1>کالکشن جدید و پرفروش فصل</h1>
                        <p>ارسال سریع به سراسر کشور با ضمانت اصالت کالا</p>
                        <button id="orderBtn" type="button">ثبت سفارش فوری</button>
                      </header>
                      <main class="grid">
                        <article class="card"><h2>محصول ویژه ۱</h2><p>توضیح کوتاه و مزیت اصلی محصول</p><strong>۴۹۰,۰۰۰ تومان</strong></article>
                        <article class="card"><h2>محصول ویژه ۲</h2><p>پرفروش‌ترین انتخاب مشتریان</p><strong>۶۹۰,۰۰۰ تومان</strong></article>
                      </main>
                      <script src="app.js"></script>
                    </body>
                    </html>
                """.trimIndent(),
                "styles.css" to """
                    body { font-family: Tahoma, sans-serif; margin: 0; background: #f8f5f0; color: #1f2421; }
                    .hero { padding: 48px 20px; text-align: center; background: #1e352f; color: #fff; }
                    button { margin-top: 16px; padding: 12px 24px; border: 0; border-radius: 10px; background: #d4a373; color: #111; font-weight: bold; cursor: pointer; }
                    .grid { display: grid; gap: 16px; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); padding: 24px; max-width: 960px; margin: auto; }
                    .card { background: #fff; padding: 20px; border-radius: 14px; box-shadow: 0 4px 18px rgba(0,0,0,0.06); }
                """.trimIndent(),
                "app.js" to """
                    document.getElementById('orderBtn')?.addEventListener('click', () => {
                      alert('سفارش شما ثبت شد؛ لینک پرداخت یا تلگرام را در این بخش قرار دهید.');
                    });
                """.trimIndent(),
            ),
        ),
        NafasAppTemplate(
            id = "telegram_bot",
            titleFa = "بات تلگرام پایتون",
            titleEn = "Python Telegram Bot",
            descriptionFa = "ربات سفارش‌گیری ساده با منوی دکمه‌ای و امنیت توکن از env",
            files = mapOf(
                "bot.py" to """
                    import os
                    from telegram import Update, ReplyKeyboardMarkup
                    from telegram.ext import Application, CommandHandler, ContextTypes

                    TOKEN = os.environ["TELEGRAM_BOT_TOKEN"]

                    async def start(update: Update, context: ContextTypes.DEFAULT_TYPE) -> None:
                        keyboard = [["پکیج‌ها و قیمت", "ثبت سفارش"], ["پشتیبانی"]]
                        await update.message.reply_text(
                            "خوش آمدید! گزینه مورد نظر را انتخاب کنید:",
                            reply_markup=ReplyKeyboardMarkup(keyboard, resize_keyboard=True),
                        )

                    def main() -> None:
                        app = Application.builder().token(TOKEN).build()
                        app.add_handler(CommandHandler("start", start))
                        app.run_polling()

                    if __name__ == "__main__":
                        main()
                """.trimIndent(),
                "requirements.txt" to "python-telegram-bot>=21.0\n",
                ".env.example" to "TELEGRAM_BOT_TOKEN=replace_with_botfather_token\n",
            ),
        ),
        NafasAppTemplate(
            id = "automation_script",
            titleFa = "اسکریپت اتوماسیون",
            titleEn = "Automation Script",
            descriptionFa = "اسکریپت پایتون برای تولید گزارش روزانه JSON/CSV",
            files = mapOf(
                "daily_report.py" to """
                    import csv
                    from datetime import date
                    from pathlib import Path

                    def generate_report(rows: list[dict], out_path: Path) -> None:
                        out_path.parent.mkdir(parents=True, exist_ok=True)
                        with out_path.open("w", newline="", encoding="utf-8") as fp:
                            writer = csv.DictWriter(fp, fieldnames=["date", "title", "value"])
                            writer.writeheader()
                            for row in rows:
                                writer.writerow(row)

                    if __name__ == "__main__":
                        sample = [{"date": str(date.today()), "title": "فروش روزانه", "value": "12"}]
                        generate_report(sample, Path("output/report.csv"))
                        print("Report generated at output/report.csv")
                """.trimIndent(),
            ),
        ),
        NafasAppTemplate(
            id = "digital_card",
            titleFa = "کارت ویزیت دیجیتال",
            titleEn = "Digital Business Card",
            descriptionFa = "پروفایل حرفه‌ای لینک‌دار برای بیو اینستاگرام و تلگرام",
            files = mapOf(
                "card.html" to """
                    <!DOCTYPE html>
                    <html lang="fa" dir="rtl">
                    <head>
                      <meta charset="UTF-8" />
                      <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                      <title>کارت ویزیت دیجیتال</title>
                      <style>
                        body { font-family: Tahoma, sans-serif; display: flex; min-height: 100vh; align-items: center; justify-content: center; margin: 0; background: #14181f; color: #f4f4f6; }
                        .box { width: 90%; max-width: 380px; padding: 28px; border-radius: 18px; background: #1e2530; text-align: center; }
                        a { display: block; margin: 10px 0; padding: 12px; border-radius: 10px; background: #2f6f5e; color: #fff; text-decoration: none; font-weight: bold; }
                      </style>
                    </head>
                    <body>
                      <section class="box">
                        <h1>نام و برند شما</h1>
                        <p>معرفی کوتاه تخصص یا خدمات</p>
                        <a href="https://t.me/your_channel">کانال تلگرام</a>
                        <a href="https://instagram.com/your_page">صفحه اینستاگرام</a>
                        <a href="tel:+989120000000">تماس مستقیم</a>
                      </section>
                    </body>
                    </html>
                """.trimIndent(),
            ),
        ),
    )
}
