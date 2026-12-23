package com.example.afrina.feature.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.afrina.core.designsystem.AfrinaPalette
import com.example.afrina.core.designsystem.AfrinaSurfaceCard
import com.example.afrina.core.designsystem.StatusPill

@Composable
fun WorkingFeaturesGamifiedGuideCard(
    onNavigateContentFactory: () -> Unit,
    onNavigateAvatar3D: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    AfrinaSurfaceCard(
        modifier = modifier
            .widthIn(max = 760.dp)
            .testTag("gamified_guide_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SportsEsports,
                        contentDescription = null,
                        tint = AfrinaPalette.ChampagneGold
                    )
                    Column {
                        Text(
                            text = "🎮 راهنمای ماموریت‌ها و قابلیت‌های فعال (Game Guide)",
                            style = MaterialTheme.typography.titleMedium,
                            color = AfrinaPalette.ChampagneGold
                        )
                        Text(
                            text = "وضعیت اجرایی: ۳ ماموریت کامل و تست‌شده • کلیک برای راهنمای گام‌به‌گام",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Spacer(Modifier.height(4.dp))

                    // Mission 1: Content Factory & Social Hub
                    MissionStepItem(
                        stepNumber = "مرحله ۱",
                        title = "کارخانه محتوا و انتشار استوری اینستاگرام/تلگرام",
                        description = "متن یا صوت خود را وارد کنید تا هوش مصنوعی کاروسل آموزشی ۵ اسلایدی یا ریلز ۶۰ ثانیه‌ای بسازد. خروجی PNG/MP4 آماده اشتراک‌گذاری در اینستاگرام و تلگرام است.",
                        statusText = "۱۰۰٪ عملیاتی و تست‌شده ✅",
                        onClick = onNavigateContentFactory
                    )

                    // Mission 2: Engagement Predictor & Trending Templates
                    MissionStepItem(
                        stepNumber = "مرحله ۲",
                        title = "پیش‌بینی‌کننده نرخ تعامل و قالب‌های ترند",
                        description = "پیش از انتشار، امتیاز وایرال شدن، پیش‌بینی بازدید و بهترین زمان انتشار را با هوش مصنوعی دریافت کنید.",
                        statusText = "۱۰۰٪ عملیاتی و تست‌شده ✅",
                        onClick = onNavigateContentFactory
                    )

                    // Mission 3: 3D Avatar & Wardrobe Studio
                    MissionStepItem(
                        stepNumber = "مرحله ۳",
                        title = "استودیوی پرتره و آواتار سه‌بعدی پوشاک",
                        description = "آواتار سه‌بعدی را سفارشی‌سازی کنید و استایل‌های پوشاک (عبایه، برقع، مانتو و حجاب، مایو) را اعمال نمایید.",
                        statusText = "۱۰۰٪ عملیاتی و تست‌شده ✅",
                        onClick = onNavigateAvatar3D
                    )

                    // Future Features Section
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "🚀 قابلیت‌های آینده و در حال توسعه (Future Roadmap):",
                            style = MaterialTheme.typography.labelMedium,
                            color = AfrinaPalette.OchreWarning
                        )
                        Text(
                            text = "• اتصال به رندر ابری ۲۴ گیگابایتی ComfyUI و Vertex AI Veo (در حال توسعه در منوی پیشرفته)\n• اتوماسیون کامل انتشار مستقیم در بله، روبیکا و آپارات (برنامه نسخه بعدی)",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MissionStepItem(
    stepNumber: String,
    title: String,
    description: String,
    statusText: String,
    onClick: () -> Unit
) {
    AfrinaSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(
                    label = stepNumber,
                    color = AfrinaPalette.ChampagneGold
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = AfrinaPalette.SageHealthy
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
