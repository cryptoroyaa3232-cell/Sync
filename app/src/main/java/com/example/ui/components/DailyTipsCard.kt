package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.LocalReduceMotion
import java.util.Calendar

private data class DailyTip(
    val titleFa: String,
    val bodyFa: String,
    val titleEn: String,
    val bodyEn: String
)

private val curatedTips = listOf(
    DailyTip(
        "قانون ۲۵ دقیقه",
        "شروع همیشه سخت‌ترین بخش کار است. فقط یک جلسه ۲۵ دقیقه‌ای بزن و اجازه بده تمرکز خودش ادامه پیدا کند.",
        "The 25-Minute Rule",
        "Starting is the hardest part. Commit to one 25-minute block and let momentum carry you."
    ),
    DailyTip(
        "صبح بدون گوشی",
        "۱۵ دقیقه اول بیداری را بدون شبکه‌های اجتماعی شروع کن تا ذهنت تا ظهر آرام‌تر و متمرکزتر بماند.",
        "Phone-Free Morning",
        "Skip social feeds for the first 15 minutes awake to keep your mind calm and focused longer."
    ),
    DailyTip(
        "اعلان‌های بی‌ضرورت",
        "هر اعلان کوتاه می‌تواند تمرکزت را تا ۲۰ دقیقه قطع کند. اعلان برنامه‌های سرگرمی را بی‌صدا کن.",
        "Silent Distractions",
        "One quick ping can break deep focus for 20 minutes. Silence non-essential app alerts today."
    ),
    DailyTip(
        "استراحت واقعی چشم",
        "بعد از هر ۵۰ دقیقه کار روی صفحه، ۲ دقیقه به یک نقطه دور نگاه کن و چند نفس عمیق بکش.",
        "Real Eye Break",
        "After 50 minutes on screen, look at a distant point for 2 minutes and take slow breaths."
    ),
    DailyTip(
        "محدودیت هوشمند، نه سختی بی‌دلیل",
        "به‌جای حذف یک‌باره عادت‌ها، زمان شبکه‌های اجتماعی را هر هفته ۱۵ دقیقه کمتر کن تا پایدار بماند.",
        "Gentle Progression",
        "Trim social apps by 15 minutes each week instead of going cold turkey so the habit sticks."
    ),
    DailyTip(
        "شب آرام، فردای پرانرژی",
        "فعال کردن حالت خواب یک ساعت قبل از استراحت باعث خواب عمیق‌تر و تمرکز بهتر روز بعد می‌شود.",
        "Calm Nights",
        "Turn on Bedtime mode an hour before sleep for deeper rest and sharper morning focus."
    ),
    DailyTip(
        "قانون ۲۰ ثانیه",
        "اگر باز کردن یک برنامه وسوسه‌انگیز کمی زمان‌بر شود، معمولاً مغزت از باز کردن بی‌هدف آن صرف‌نظر می‌کند.",
        "20-Second Friction",
        "Adding a small barrier before opening tempting apps cuts mindless launches dramatically."
    ),
    DailyTip(
        "استریک را نشکن",
        "حتی یک جلسه کوتاه ۱۵ دقیقه‌ای در روزهای شلوغ، زنجیره موفقیتت را زنده نگه می‌دارد.",
        "Protect Your Streak",
        "Even a single 15-minute focus session on busy days keeps your daily streak alive."
    ),
    DailyTip(
        "تک‌کاری واقعی",
        "وقتی هم‌زمان چند کار را انجام می‌دهی، فقط سریع‌تر خسته می‌شوی. یکی را انتخاب کن و تمامش کن.",
        "One Thing at a Time",
        "Multitasking drains energy without adding output. Pick one priority and finish it."
    ),
    DailyTip(
        "موفقیت‌های کوچک",
        "هر بار که یک جلسه را تا آخر می‌بری، اعتماد به نفست برای مدیریت زمان بیشتر می‌شود.",
        "Small Wins Compound",
        "Every completed focus session trains your brain to trust your own boundaries."
    )
)

/**
 * Compact daily focus tip & rotating Persian/English motivational card with smooth crossfade.
 */
@Composable
fun DailyTipsCard(
    streakDays: Long,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val isFa = LocalAppLanguage.current == AppLanguage.FA
    val reduceMotion = LocalReduceMotion.current
    val haptics = rememberFocusHaptics()

    val daySeed = remember {
        val cal = Calendar.getInstance()
        cal.get(Calendar.DAY_OF_YEAR) + cal.get(Calendar.YEAR)
    }
    var tipIndex by remember(daySeed) {
        mutableIntStateOf(daySeed % curatedTips.size)
    }

    FocusCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("daily_tip_card"),
        cornerRadius = FocusRadius.hero,
        contentPadding = 16.dp,
        accentBorderColor = tokens.primary.copy(alpha = 0.22f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FocusIconBadge(
                icon = if (streakDays >= 3L) Icons.Rounded.AutoAwesome else Icons.Rounded.Lightbulb,
                tint = if (streakDays >= 3L) tokens.warning else tokens.primary,
                size = 42.dp,
                iconSize = 20.dp,
                cornerRadius = 14.dp
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (isFa) "نکته امروز" else "Daily tip",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.primary
                    )
                    if (streakDays > 0L) {
                        Surface(
                            shape = RoundedCornerShape(FocusRadius.pill),
                            color = tokens.warning.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, tokens.warning.copy(alpha = 0.30f))
                        ) {
                            Text(
                                text = if (isFa) "🔥 $streakDays روز پیاپی" else "🔥 ${streakDays}d streak",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = tokens.warning,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                AnimatedContent(
                    targetState = tipIndex,
                    transitionSpec = {
                        if (reduceMotion) {
                            fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        } else {
                            (fadeIn(tween(240)) + slideInVertically(tween(240)) { it / 3 }) togetherWith
                                (fadeOut(tween(160)) + slideOutVertically(tween(160)) { -it / 3 })
                        }
                    },
                    label = "daily_tip_switch"
                ) { idx ->
                    val tip = curatedTips[idx % curatedTips.size]
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (isFa) tip.titleFa else tip.titleEn,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = if (isFa) tip.bodyFa else tip.bodyEn,
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                    }
                }
            }
            IconButton(
                onClick = {
                    haptics.tick()
                    tipIndex = (tipIndex + 1) % curatedTips.size
                },
                modifier = Modifier.testTag("daily_tip_next_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = if (isFa) "نکته بعدی" else "Next tip",
                    tint = tokens.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
