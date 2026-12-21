package com.example.data.remote

import com.example.BuildConfig
import com.example.data.model.AppLanguage
import com.example.data.model.AppPolicy
import com.example.data.model.RecommendationSource
import com.example.data.model.RecommendationStatus
import com.example.data.model.SharedQuota
import com.example.data.model.SmartRecommendation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class RecommendationResult(
    val recommendations: List<SmartRecommendation>,
    val usedGeminiApi: Boolean,
    val notice: String? = null
)

class GeminiRecommenderService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private fun resolveApiKey(overrideApiKey: String?): String {
        val candidate = overrideApiKey?.takeIf { it.isNotBlank() } ?: BuildConfig.GEMINI_API_KEY
        val clean = com.example.ai.GeminiAgentController.sanitizeApiKey(candidate)
        return if (clean.isNotBlank() && !clean.startsWith("MY_GEMINI_API_KEY")) clean else ""
    }

    fun hasConfiguredApiKey(overrideApiKey: String? = null): Boolean {
        return resolveApiKey(overrideApiKey).isNotBlank()
    }

    suspend fun generateRecommendations(
        language: AppLanguage,
        totalDailyMinutes: Long,
        deviceCount: Int,
        policies: List<AppPolicy>,
        quotas: List<SharedQuota>,
        overrideApiKey: String? = null,
        overrideModel: String? = null,
        fallbackApiKeys: List<String> = emptyList()
    ): RecommendationResult = withContext(Dispatchers.IO) {
        val keyPool = buildList {
            resolveApiKey(overrideApiKey).takeIf { it.isNotBlank() }?.let { add(it) }
            fallbackApiKeys.forEach { raw ->
                val clean = com.example.ai.GeminiAgentController.sanitizeApiKey(raw)
                if (clean.isNotBlank() && !clean.startsWith("MY_GEMINI_API_KEY") && clean !in this) {
                    add(clean)
                }
            }
        }
        if (keyPool.isEmpty()) {
            return@withContext RecommendationResult(
                recommendations = buildLocalHeuristicRecommendations(language, totalDailyMinutes, deviceCount, policies, quotas),
                usedGeminiApi = false,
                notice = if (language == AppLanguage.FA) {
                    "کلید API جمینای تنظیم نشده است؛ از تنظیمات کلید را اضافه کنید (پیشنهادهای محلی نمایش داده شدند)."
                } else {
                    "No Gemini API key configured yet; add your key in Settings (showing local recommendations)."
                }
            )
        }

        val summaryLines = quotas.take(8).joinToString("\n") { q ->
            val policy = policies.firstOrNull { it.packageId == q.packageId }
            val limit = policy?.dailyLimitMinutes ?: 0L
            "- ${policy?.appLabel ?: q.packageId} (${q.packageId}): used ${q.consumedMinutes} min, launches ${q.consumedLaunches}, limit ${limit} min"
        }.ifBlank { "No app usage deltas synced yet today." }

        val langLabel = if (language == AppLanguage.FA) "Persian (Farsi)" else "English"
        val prompt = """
You are a concise digital wellbeing analyst inside Focus.
Analyze these anonymized multi-device usage aggregates (never request or assume private content):
- Connected devices: $deviceCount
- Total daily usage across devices: $totalDailyMinutes minutes
$summaryLines

Return ONLY a strict JSON array of 3 actionable, encouraging, non-punitive recommendations in $langLabel.
Each object must have:
{
  "title": "short title max 60 chars",
  "rationale": "1-2 concise sentences max 200 chars explaining why",
  "suggestedPackageId": "packageId or empty string",
  "suggestedAppLabel": "short app name or empty string",
  "suggestedLimitMinutes": integer between 15 and 240
}
""".trimIndent()

        val candidates = com.example.ai.GeminiAgentController.modelCandidates(
            overrideModel ?: com.example.ai.GeminiAgentController.DEFAULT_MODEL
        )
        var lastError: com.example.ai.GeminiApiException? = null

        for (apiKey in keyPool) {
            var rotateToNextKey = false
            for (candidate in candidates) {
                try {
                    val bodyJson = JSONObject().apply {
                        put("contents", JSONArray().apply {
                            put(JSONObject().apply {
                                put("parts", JSONArray().apply {
                                    put(JSONObject().apply { put("text", prompt) })
                                })
                            })
                        })
                        put("generationConfig", JSONObject().apply {
                            put("temperature", 0.4)
                            put("responseMimeType", "application/json")
                            if (candidate.startsWith("gemini-2.5-flash")) {
                                put("thinkingConfig", JSONObject().apply { put("thinkingBudget", 0) })
                            }
                        })
                    }

                    val request = Request.Builder()
                        .url("https://generativelanguage.googleapis.com/v1beta/models/$candidate:generateContent")
                        .header("x-goog-api-key", apiKey)
                        .header("Content-Type", "application/json")
                        .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                        .build()

                    client.newCall(request).execute().use { response ->
                        val rawBody = response.body?.string().orEmpty()
                        if (response.isSuccessful) {
                            val parsed = parseGeminiArray(rawBody)
                            return@withContext if (parsed.isEmpty()) {
                                RecommendationResult(
                                    recommendations = buildLocalHeuristicRecommendations(language, totalDailyMinutes, deviceCount, policies, quotas),
                                    usedGeminiApi = false,
                                    notice = null
                                )
                            } else {
                                RecommendationResult(recommendations = parsed, usedGeminiApi = true)
                            }
                        }
                        val apiErr = com.example.ai.GeminiAgentController.parseApiError(response.code, rawBody)
                        lastError = apiErr
                        if (com.example.ai.shouldRotateApiKey(apiErr.httpCode, apiErr.apiReason)) {
                            rotateToNextKey = true
                            break
                        }
                        val retryable = response.code == 404 || response.code == 503 ||
                            (response.code == 400 && apiErr.apiReason.lowercase().contains("thinking"))
                        if (!retryable) break
                    }
                } catch (_: Exception) {
                    return@withContext RecommendationResult(
                        recommendations = buildLocalHeuristicRecommendations(language, totalDailyMinutes, deviceCount, policies, quotas),
                        usedGeminiApi = false,
                        notice = if (language == AppLanguage.FA) {
                            "اتصال به جمینای ناموفق بود؛ پیشنهادهای محلی نمایش داده شدند."
                        } else {
                            "Could not reach Gemini; showing local recommendations."
                        }
                    )
                }
            }
            if (!rotateToNextKey) break
        }

        val err = lastError
        return@withContext RecommendationResult(
            recommendations = buildLocalHeuristicRecommendations(language, totalDailyMinutes, deviceCount, policies, quotas),
            usedGeminiApi = false,
            notice = if (language == AppLanguage.FA) {
                err?.friendlyFa ?: "خطا در ارتباط با جمینای؛ پیشنهادهای محلی جایگزین شدند."
            } else {
                err?.friendlyEn ?: "Gemini request failed; showing local recommendations."
            }
        )
    }

    private fun parseGeminiArray(rawJson: String): List<SmartRecommendation> {
        return runCatching {
            val extracted = com.example.ai.GeminiAgentController.extractResponseText(rawJson)
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
            val startIdx = extracted.indexOf('[')
            val endIdx = extracted.lastIndexOf(']')
            val jsonArrText = if (startIdx >= 0 && endIdx > startIdx) {
                extracted.substring(startIdx, endIdx + 1)
            } else extracted
            val arr = JSONArray(jsonArrText)
            val list = mutableListOf<SmartRecommendation>()
            for (i in 0 until arr.length().coerceAtMost(4)) {
                val obj = arr.optJSONObject(i) ?: continue
                list.add(
                    SmartRecommendation(
                        title = obj.optString("title", "Focus tip").take(120),
                        rationale = obj.optString("rationale", "").take(500),
                        suggestedPackageId = obj.optString("suggestedPackageId", "").take(150),
                        suggestedAppLabel = obj.optString("suggestedAppLabel", "").take(100),
                        suggestedLimitMinutes = obj.optLong("suggestedLimitMinutes", 30L).coerceIn(15L, 240L),
                        source = RecommendationSource.GEMINI.name,
                        status = RecommendationStatus.NEW.name
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun buildLocalHeuristicRecommendations(
        language: AppLanguage,
        totalDailyMinutes: Long,
        deviceCount: Int,
        policies: List<AppPolicy>,
        quotas: List<SharedQuota>
    ): List<SmartRecommendation> {
        val isFa = language == AppLanguage.FA
        val topQuota = quotas.maxByOrNull { it.consumedMinutes }
        val topPolicy = policies.firstOrNull { it.packageId == topQuota?.packageId }
        val list = mutableListOf<SmartRecommendation>()

        if (topQuota != null && topQuota.consumedMinutes >= 20L) {
            val suggested = (topQuota.consumedMinutes * 0.8).toLong().coerceIn(15L, 120L)
            val appName = topPolicy?.appLabel ?: topQuota.packageId.substringAfterLast('.')
            list.add(
                SmartRecommendation(
                    title = if (isFa) "کاهش ۲۰٪ سهمیه مشترک $appName" else "Trim $appName shared quota by 20%",
                    rationale = if (isFa) {
                        "مصرف امروز شما در $appName به ${topQuota.consumedMinutes} دقیقه رسیده است. سهمیه مشترک $suggested دقیقه‌ای تعادل بهتری می‌سازد."
                    } else {
                        "Today's usage in $appName reached ${topQuota.consumedMinutes} min across devices. A $suggested min shared cap helps maintain focus."
                    },
                    suggestedPackageId = topQuota.packageId,
                    suggestedAppLabel = appName,
                    suggestedLimitMinutes = suggested,
                    source = RecommendationSource.LOCAL.name,
                    status = RecommendationStatus.NEW.name
                )
            )
        }

        list.add(
            SmartRecommendation(
                title = if (isFa) "یادآور استراحت ۵ دقیقه‌ای هر ۴۵ دقیقه" else "Add 5-min breaks every 45 minutes",
                rationale = if (isFa) {
                    if (totalDailyMinutes > 180) "با مصرف بیش از ۳ ساعت در روز، استراحت‌های کوتاه از خستگی چشم و حواس‌پرتی جلوگیری می‌کند."
                    else "حفظ ریتم استراحت کوتاه بین جلسات استفاده، تمرکز پایدار در طول روز را تقویت می‌کند."
                } else {
                    if (totalDailyMinutes > 180) "With over 3h across $deviceCount device(s), short breaks reduce eye strain and doomscrolling."
                    else "Regular short breaks protect sustained focus across all connected phones."
                },
                suggestedPackageId = "",
                suggestedAppLabel = "",
                suggestedLimitMinutes = 45L,
                source = RecommendationSource.LOCAL.name,
                status = RecommendationStatus.NEW.name
            )
        )

        list.add(
            SmartRecommendation(
                title = if (isFa) "زمان‌بندی آرامش شبانه بین ۲۳ تا ۰۷" else "Schedule quiet hours (11 PM – 7 AM)",
                rationale = if (isFa) {
                    "محدود کردن شبکه‌های اجتماعی و ویدئو در ساعات شب، کیفیت خواب و انرژی صبحگاهی را بهبود می‌دهد."
                } else {
                    "Pausing social and video apps overnight protects sleep quality and morning focus."
                },
                suggestedPackageId = "",
                suggestedAppLabel = "",
                suggestedLimitMinutes = 30L,
                source = RecommendationSource.LOCAL.name,
                status = RecommendationStatus.NEW.name
            )
        )
        return list
    }
}
