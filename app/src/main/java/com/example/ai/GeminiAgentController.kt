package com.example.ai

import com.example.data.local.AppPreferences
import com.example.data.model.AppLanguage
import com.example.data.model.AppPolicy
import com.example.data.model.DeviceMode
import com.example.data.model.DeviceRecord
import com.example.data.model.InstalledAppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

enum class AiActionType(val labelFa: String, val labelEn: String) {
    SET_APP_LIMIT("تنظیم محدودیت برنامه", "Set app limit"),
    REMOVE_APP_LIMIT("حذف محدودیت برنامه", "Remove app limit"),
    START_FOCUS_SESSION("شروع جلسه تمرکز", "Start focus session"),
    END_FOCUS_SESSION("پایان جلسه تمرکز", "End focus session"),
    LOCK_CHILD_DEVICE("قفل / بازکردن دستگاه کودک", "Lock/unlock child device"),
    GRANT_EXTRA_TIME("اعطای زمان اضافه به کودک", "Grant extra time"),
    SET_BEDTIME("تنظیم برنامه خواب", "Configure bedtime"),
    SET_PROFILE("تغییر پروفایل هوشمند", "Change smart profile"),
    SET_THEME("تغییر ظاهر (شب/روز)", "Change theme"),
    SET_LANGUAGE("تغییر زبان برنامه", "Change language"),
    SET_TAMPER_GUARD("تنظیم محافظ ضدتقلب", "Toggle tamper guard"),
    SET_OFFLINE_POLICY("سیاست حالت آفلاین", "Set offline policy"),
    SET_DAILY_GOALS("تنظیم اهداف روزانه", "Set daily goals")
}

data class PendingAiAction(
    val id: String = UUID.randomUUID().toString().take(8),
    val type: AiActionType,
    val title: String,
    val description: String,
    val params: Map<String, String> = emptyMap(),
    val selected: Boolean = true,
    val isSensitive: Boolean = false
)

data class AiChatMessage(
    val id: String = UUID.randomUUID().toString().take(8),
    val isUser: Boolean,
    val text: String,
    val actions: List<PendingAiAction> = emptyList(),
    val applied: Boolean = false,
    val isError: Boolean = false
)

data class AiPlanResult(
    val replyText: String,
    val actions: List<PendingAiAction>,
    val isError: Boolean = false
)

class GeminiApiException(
    val httpCode: Int,
    val apiReason: String,
    val friendlyFa: String,
    val friendlyEn: String
) : Exception(friendlyEn)

data class GeminiModelInfo(
    val id: String,
    val displayName: String,
    val description: String = "",
    val inputTokenLimit: Int = 0,
    val outputTokenLimit: Int = 0,
    val isRecommended: Boolean = false
)

/**
 * Full-access Gemini AI agent planner that translates natural language (Persian/English)
 * into structured, previewable app-control actions. Every change requires explicit user
 * confirmation before execution (zero silent mutations).
 */
class GeminiAgentController {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    companion object {
        const val DEFAULT_MODEL = "gemini-2.5-flash"
        val SUPPORTED_MODELS = listOf("gemini-2.5-flash", "gemini-2.0-flash", "gemini-2.5-pro")
        val FALLBACK_MODELS: List<GeminiModelInfo> = listOf(
            GeminiModelInfo("gemini-2.5-flash", "Gemini 2.5 Flash", "Fast hybrid reasoning & control", 1_048_576, 65_536, true),
            GeminiModelInfo("gemini-2.5-flash-lite", "Gemini 2.5 Flash-Lite", "Ultra-fast, lowest cost", 1_048_576, 65_536, true),
            GeminiModelInfo("gemini-2.5-pro", "Gemini 2.5 Pro", "Strongest reasoning & planning", 1_048_576, 65_536, true),
            GeminiModelInfo("gemini-2.0-flash", "Gemini 2.0 Flash", "Stable, low-latency classic model", 1_048_576, 8_192, true),
            GeminiModelInfo("gemini-2.0-flash-lite", "Gemini 2.0 Flash-Lite", "Lightweight rapid responses", 1_048_576, 8_192, false),
            GeminiModelInfo("gemini-1.5-pro", "Gemini 1.5 Pro", "Long-context multimodal model", 2_097_152, 8_192, false),
            GeminiModelInfo("gemini-1.5-flash", "Gemini 1.5 Flash", "Balanced speed & accuracy", 1_048_576, 8_192, false)
        )
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"

        /**
         * Strips whitespace, newlines, and hidden RTL/LTR bidi format marks that often
         * sneak into pasted API keys on Persian/Arabic keyboards.
         */
        fun sanitizeApiKey(raw: String): String {
            return raw.filter { ch ->
                !ch.isWhitespace() &&
                    ch != '\u200B' && ch != '\u200C' && ch != '\u200D' &&
                    ch != '\u200E' && ch != '\u200F' &&
                    ch != '\u202A' && ch != '\u202B' && ch != '\u202C' &&
                    ch != '\u202D' && ch != '\u202E' &&
                    ch != '\u2066' && ch != '\u2067' && ch != '\u2068' && ch != '\u2069' &&
                    ch != '\uFEFF'
            }
        }

        fun normalizeModel(raw: String): String {
            val cleaned = raw.trim().removePrefix("models/")
            return cleaned.ifBlank { DEFAULT_MODEL }
        }

        fun modelCandidates(preferred: String): List<String> {
            val normalized = normalizeModel(preferred)
            return buildList {
                add(normalized)
                for (m in SUPPORTED_MODELS) {
                    if (m !in this) add(m)
                }
            }
        }

        /**
         * Extracts the actual non-thought text payload from a Gemini generateContent JSON response.
         * Thinking models (gemini-2.5-flash / gemini-2.5-pro) may place a `thought: true` part first.
         */
        fun extractResponseText(rawJson: String): String {
            val root = JSONObject(rawJson)
            val candidates = root.optJSONArray("candidates") ?: return ""
            if (candidates.length() == 0) return ""
            val parts = candidates.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts") ?: return ""

            val answerBuilder = StringBuilder()
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                if (part.optBoolean("thought", false)) continue
                val t = part.optString("text", "")
                if (t.isNotBlank()) answerBuilder.append(t)
            }
            val combined = answerBuilder.toString().trim()
            if (combined.isNotBlank()) return combined
            return parts.optJSONObject(parts.length() - 1)?.optString("text", "")?.trim().orEmpty()
        }

        fun parseApiError(httpCode: Int, rawBody: String): GeminiApiException {
            val errObj = runCatching { JSONObject(rawBody).optJSONObject("error") }.getOrNull()
            val message = errObj?.optString("message").orEmpty().trim()
            val status = errObj?.optString("status").orEmpty().trim()
            val lower = message.lowercase()

            return when {
                lower.contains("location is not supported") || lower.contains("user location") -> GeminiApiException(
                    httpCode = httpCode,
                    apiReason = message,
                    friendlyFa = "دسترسی به Google Gemini از موقعیت مکانی/IP فعلی محدود است. با VPN یا اتصال دیگر امتحان کنید.",
                    friendlyEn = "Gemini API is not available from your current location/IP."
                )
                lower.contains("api key not valid") || lower.contains("invalid api key") || status == "INVALID_ARGUMENT" && lower.contains("key") -> GeminiApiException(
                    httpCode = httpCode,
                    apiReason = message,
                    friendlyFa = "کلید API وارد شده نامعتبر است. آن را از Google AI Studio دوباره کپی کنید.",
                    friendlyEn = "Invalid API key. Please copy it again from Google AI Studio."
                )
                httpCode == 401 -> GeminiApiException(
                    httpCode = httpCode,
                    apiReason = message,
                    friendlyFa = "احراز هویت جمینای ناموفق بود (کد ۴۰۱). کلید API را بررسی کنید.",
                    friendlyEn = "Gemini authentication failed (HTTP 401). Check your API key."
                )
                httpCode == 403 -> GeminiApiException(
                    httpCode = httpCode,
                    apiReason = message,
                    friendlyFa = if (message.isNotBlank()) "دسترسی رد شد (۴۰۳): ${message.take(100)}"
                    else "دسترسی به سرویس جمینای رد شد (۴۰۳). مجوز کلید و محدودیت منطقه‌ای را بررسی کنید.",
                    friendlyEn = message.ifBlank { "Access denied (HTTP 403). Check API key permissions or region." }
                )
                httpCode == 404 -> GeminiApiException(
                    httpCode = httpCode,
                    apiReason = message,
                    friendlyFa = "مدل انتخاب‌شده در دسترس نیست (۴۰۴). مدل سریع‌تر (Flash) را انتخاب کنید.",
                    friendlyEn = "Selected Gemini model was not found (HTTP 404)."
                )
                httpCode == 429 -> GeminiApiException(
                    httpCode = httpCode,
                    apiReason = message,
                    friendlyFa = "سهمیه یا محدودیت تعداد درخواست کلید پر شده است (۴۲۹). چند لحظه بعد امتحان کنید.",
                    friendlyEn = "Rate limit or quota exceeded (HTTP 429). Try again shortly."
                )
                httpCode >= 500 -> GeminiApiException(
                    httpCode = httpCode,
                    apiReason = message,
                    friendlyFa = "سرویس جمینای موقتاً در دسترس نیست (کد $httpCode). دوباره تلاش کنید.",
                    friendlyEn = "Gemini service temporarily unavailable (HTTP $httpCode)."
                )
                else -> GeminiApiException(
                    httpCode = httpCode,
                    apiReason = message,
                    friendlyFa = if (message.isNotBlank()) "خطای جمینای ($httpCode): ${message.take(100)}"
                    else "خطای ارتباط با جمینای (کد $httpCode).",
                    friendlyEn = if (message.isNotBlank()) "Gemini error ($httpCode): ${message.take(120)}"
                    else "Gemini request failed (HTTP $httpCode)."
                )
            }
        }

        private fun mapNetworkError(e: Exception): GeminiApiException = when (e) {
            is GeminiApiException -> e
            is UnknownHostException -> GeminiApiException(
                httpCode = 0,
                apiReason = e.message.orEmpty(),
                friendlyFa = "امکان اتصال به سرور گوگل نیست (DNS/اینترنت را بررسی کنید).",
                friendlyEn = "Cannot resolve Google Gemini host. Check your internet connection."
            )
            is SocketTimeoutException -> GeminiApiException(
                httpCode = 0,
                apiReason = e.message.orEmpty(),
                friendlyFa = "پاسخ از سرور جمینای طول کشید (Timeout). اینترنت یا VPN را بررسی کنید.",
                friendlyEn = "Connection to Gemini timed out. Check your network."
            )
            is SSLException -> GeminiApiException(
                httpCode = 0,
                apiReason = e.message.orEmpty(),
                friendlyFa = "خطای امنیتی SSL در اتصال به سرور گوگل. ساعت گوشی و اتصال را بررسی کنید.",
                friendlyEn = "SSL error connecting to Gemini. Check device date/time and network."
            )
            else -> GeminiApiException(
                httpCode = 0,
                apiReason = e.message.orEmpty(),
                friendlyFa = "خطای اتصال به جمینای: ${e.message?.take(80) ?: "خطای شبکه"}",
                friendlyEn = "Network error reaching Gemini: ${e.message?.take(100) ?: "unknown error"}"
            )
        }
    }

    /**
     * Fetches the full paginated catalog of generateContent-capable Gemini models
     * accessible to the given API key.
     */
    suspend fun fetchAvailableModels(apiKey: String): Result<List<GeminiModelInfo>> =
        withContext(Dispatchers.IO) {
            val clean = sanitizeApiKey(apiKey)
            if (clean.length < 16) {
                return@withContext Result.failure(
                    GeminiApiException(
                        httpCode = 0,
                        apiReason = "too_short",
                        friendlyFa = "برای دریافت لیست زنده مدل‌ها، ابتدا کلید API معتبر وارد کنید.",
                        friendlyEn = "Enter a valid API key to fetch live models from Google."
                    )
                )
            }
            val collected = linkedMapOf<String, GeminiModelInfo>()
            var pageToken: String? = null
            var pages = 0

            try {
                do {
                    val urlBuilder = StringBuilder("$BASE_URL?pageSize=100")
                    if (!pageToken.isNullOrBlank()) {
                        urlBuilder.append("&pageToken=").append(java.net.URLEncoder.encode(pageToken, "UTF-8"))
                    }
                    val req = Request.Builder()
                        .url(urlBuilder.toString())
                        .header("x-goog-api-key", clean)
                        .get()
                        .build()

                    client.newCall(req).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) {
                            return@withContext Result.failure(parseApiError(resp.code, body))
                        }
                        val root = JSONObject(body)
                        val arr = root.optJSONArray("models") ?: JSONArray()
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val methods = obj.optJSONArray("supportedGenerationMethods")
                            var supportsGenerate = false
                            if (methods != null) {
                                for (j in 0 until methods.length()) {
                                    if (methods.optString(j) == "generateContent") {
                                        supportsGenerate = true
                                        break
                                    }
                                }
                            }
                            if (!supportsGenerate) continue

                            val rawName = obj.optString("name").removePrefix("models/").trim()
                            if (rawName.isBlank()) continue
                            val lower = rawName.lowercase()
                            if (lower.contains("embedding") || lower.contains("aqa") || lower.contains("imagen") || lower.contains("veo")) {
                                continue
                            }
                            val displayName = obj.optString("displayName").ifBlank { rawName }
                            val desc = obj.optString("description").trim()
                            val inLimit = obj.optInt("inputTokenLimit", 0)
                            val outLimit = obj.optInt("outputTokenLimit", 0)
                            val isRecommended = rawName in setOf(
                                "gemini-2.5-flash",
                                "gemini-2.5-pro",
                                "gemini-2.5-flash-lite",
                                "gemini-2.0-flash"
                            )
                            collected[rawName] = GeminiModelInfo(
                                id = rawName,
                                displayName = displayName,
                                description = desc,
                                inputTokenLimit = inLimit,
                                outputTokenLimit = outLimit,
                                isRecommended = isRecommended
                            )
                        }
                        pageToken = root.optString("nextPageToken").takeIf { it.isNotBlank() }
                    }
                    pages++
                } while (pageToken != null && pages < 5)

                val sorted = collected.values.sortedWith(
                    compareByDescending<GeminiModelInfo> { it.isRecommended }
                        .thenByDescending { it.id.startsWith("gemini-2.5") || it.id.startsWith("gemini-3") }
                        .thenBy { it.id }
                )
                if (sorted.isEmpty()) Result.success(FALLBACK_MODELS)
                else Result.success(sorted)
            } catch (e: Exception) {
                Result.failure(mapNetworkError(e))
            }
        }

    /**
     * Validates the API key against Google Gemini API and returns the working model ID.
     * Avoids the tiny maxOutputTokens trap on thinking models (gemini-2.5-*).
     */
    suspend fun testApiKey(apiKey: String, model: String = DEFAULT_MODEL): Result<String> =
        withContext(Dispatchers.IO) {
            val clean = sanitizeApiKey(apiKey)
            if (clean.length < 16) {
                return@withContext Result.failure(
                    GeminiApiException(
                        httpCode = 0,
                        apiReason = "too_short",
                        friendlyFa = "کلید API وارد شده خیلی کوتاه یا ناقص است.",
                        friendlyEn = "API key looks too short or incomplete."
                    )
                )
            }

            val candidates = modelCandidates(model)
            var lastError: GeminiApiException? = null

            for (candidate in candidates) {
                try {
                    val payload = JSONObject().apply {
                        put("contents", JSONArray().apply {
                            put(JSONObject().apply {
                                put("parts", JSONArray().apply {
                                    put(JSONObject().apply { put("text", "Reply with OK") })
                                })
                            })
                        })
                        put("generationConfig", JSONObject().apply {
                            put("maxOutputTokens", 64)
                            if (candidate.startsWith("gemini-2.5-flash")) {
                                put("thinkingConfig", JSONObject().apply { put("thinkingBudget", 0) })
                            }
                        })
                    }

                    val req = Request.Builder()
                        .url("$BASE_URL/$candidate:generateContent")
                        .header("x-goog-api-key", clean)
                        .header("Content-Type", "application/json")
                        .post(payload.toString().toRequestBody("application/json".toMediaType()))
                        .build()

                    client.newCall(req).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        if (resp.isSuccessful) {
                            return@withContext Result.success(candidate)
                        }
                        val parsed = parseApiError(resp.code, body)
                        lastError = parsed
                        // Stop retrying immediately on hard auth/location/quota errors
                        val retryableModelError = resp.code == 404 ||
                            (resp.code == 400 && (
                                parsed.apiReason.lowercase().contains("thinking") ||
                                    parsed.apiReason.lowercase().contains("model") ||
                                    parsed.apiReason.lowercase().contains("not supported")
                                ))
                        if (!retryableModelError) {
                            return@withContext Result.failure(parsed)
                        }
                    }
                } catch (e: Exception) {
                    return@withContext Result.failure(mapNetworkError(e))
                }
            }

            // Last-chance check against models list endpoint (confirms key validity even if generateContent model names changed)
            try {
                val listReq = Request.Builder()
                    .url("$BASE_URL?pageSize=10")
                    .header("x-goog-api-key", clean)
                    .get()
                    .build()
                client.newCall(listReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val json = runCatching { JSONObject(resp.body?.string().orEmpty()) }.getOrNull()
                        val modelsArr = json?.optJSONArray("models")
                        if (modelsArr != null) {
                            for (i in 0 until modelsArr.length()) {
                                val m = modelsArr.optJSONObject(i) ?: continue
                                val name = m.optString("name").removePrefix("models/")
                                val methods = m.optJSONArray("supportedGenerationMethods")?.toString().orEmpty()
                                if (name.contains("gemini") && methods.contains("generateContent")) {
                                    return@withContext Result.success(name)
                                }
                            }
                        }
                    }
                }
            } catch (_: Exception) { }

            Result.failure(
                lastError ?: GeminiApiException(
                    httpCode = 0,
                    apiReason = "unknown",
                    friendlyFa = "اتصال به جمینای برقرار نشد.",
                    friendlyEn = "Failed to connect to Gemini."
                )
            )
        }

    suspend fun planUserRequest(
        apiKey: String,
        model: String = DEFAULT_MODEL,
        userMessage: String,
        language: AppLanguage,
        deviceMode: DeviceMode,
        prefs: AppPreferences,
        policies: List<AppPolicy>,
        installedApps: List<InstalledAppInfo>,
        childDevices: List<DeviceRecord>,
        totalUsageMinutes: Long,
        tamperCount: Int
    ): AiPlanResult = withContext(Dispatchers.IO) {
        val cleanKey = sanitizeApiKey(apiKey)
        val isFa = language == AppLanguage.FA
        if (cleanKey.isBlank()) {
            val msg = if (isFa) {
                "کلید API جمینای هنوز وارد نشده است. از بخش تنظیمات یا دکمه کلید API در همین صفحه، کلید خود را ثبت کنید."
            } else {
                "No Gemini API key is configured yet. Add your key in Settings or using the key button above."
            }
            return@withContext AiPlanResult(replyText = msg, actions = emptyList(), isError = true)
        }

        val policyCtx = policies.take(20).joinToString("\n") {
            "- ${it.appLabel} (${it.packageId}): ${it.dailyLimitMinutes}m/day, list=${it.listType}, strict=${it.strictLocked}, enabled=${it.enabled}"
        }.ifBlank { "none" }
        val appsCtx = installedApps.take(25).joinToString(", ") { "${it.label}(${it.packageId})" }.ifBlank { "none" }
        val devCtx = childDevices.joinToString("\n") {
            "- id=${it.id}, name=${it.deviceName}, usage=${it.todayUsageMinutes}m, locked=${it.locked}, battery=${it.batteryPct}%"
        }.ifBlank { "none" }

        val systemPrompt = """
You are the full-access control agent inside Focus, a Persian/English digital wellbeing & parental control Android app.
Respond strictly as ONE JSON object with NO markdown fences:
{
  "reply": "Clear concise response in ${if (isFa) "Persian (Farsi)" else "English"} summarizing what you propose",
  "actions": [
    {
      "type": "SET_APP_LIMIT | REMOVE_APP_LIMIT | START_FOCUS_SESSION | END_FOCUS_SESSION | LOCK_CHILD_DEVICE | GRANT_EXTRA_TIME | SET_BEDTIME | SET_PROFILE | SET_THEME | SET_LANGUAGE | SET_TAMPER_GUARD | SET_OFFLINE_POLICY | SET_DAILY_GOALS",
      "title": "Short title in ${if (isFa) "Persian" else "English"}",
      "description": "Exact human-readable effect in ${if (isFa) "Persian" else "English"}",
      "sensitive": true or false,
      "params": { ... }
    }
  ]
}
Parameter schemas:
- SET_APP_LIMIT: { "packageId", "appLabel", "dailyLimitMinutes" (0..1440), "weeklyLimitMinutes" (0..10080), "listType" ("LIMITED"|"ALWAYS_BLOCKED"|"ALWAYS_ALLOWED"), "strictLocked" ("true"|"false") }
- REMOVE_APP_LIMIT: { "packageId", "appLabel" }
- START_FOCUS_SESSION: { "title", "durationMinutes" (5..240), "strictMode" ("true"|"false") }
- END_FOCUS_SESSION: {}
- LOCK_CHILD_DEVICE: { "deviceId" (or "ALL"), "locked" ("true"|"false") }
- GRANT_EXTRA_TIME: { "deviceId" (or "ALL"), "minutes" (5..120) }
- SET_BEDTIME: { "enabled" ("true"|"false"), "startMin" (0..1439), "endMin" (0..1439), "dndEnabled" ("true"|"false") }
- SET_PROFILE: { "profile" ("NONE"|"STUDY"|"WORK"|"SLEEP"|"PERSONAL") }
- SET_THEME: { "theme" ("SYSTEM"|"LIGHT"|"DARK") }
- SET_LANGUAGE: { "language" ("FA"|"EN") }
- SET_TAMPER_GUARD: { "enabled" ("true"|"false") }
- SET_OFFLINE_POLICY: { "policy" ("STRICT"|"FLEXIBLE") }
- SET_DAILY_GOALS: { "focusGoalMinutes" (15..480), "screenTimeGoalMinutes" (30..720) }

Current state:
- Device mode: ${deviceMode.name}
- Today usage: ${totalUsageMinutes} min
- Tamper warnings: $tamperCount
- Theme: ${prefs.themeMode.name}, Language: ${prefs.language.name}
- Bedtime: enabled=${prefs.bedtimeEnabled}, start=${prefs.bedtimeStartMin}, end=${prefs.bedtimeEndMin}, dnd=${prefs.bedtimeDndEnabled}
- TamperGuard: ${prefs.tamperGuardEnabled}, OfflinePolicy: ${prefs.offlinePolicy.name}
- Active profile: ${prefs.activeProfile.name}
- Focus goal: ${prefs.dailyFocusGoalMinutes}m, Screen goal: ${prefs.dailyScreenTimeGoalMinutes}m
- Existing policies:
$policyCtx
- Paired child devices:
$devCtx
- Installed apps sample:
$appsCtx

User request:
$userMessage
""".trimIndent()

        val candidates = modelCandidates(model)
        var lastError: GeminiApiException? = null

        for (candidate in candidates) {
            try {
                val bodyJson = JSONObject().apply {
                    put("contents", JSONArray().apply {
                        put(JSONObject().apply {
                            put("parts", JSONArray().apply {
                                put(JSONObject().apply { put("text", systemPrompt) })
                            })
                        })
                    })
                    put("generationConfig", JSONObject().apply {
                        put("temperature", 0.2)
                        put("responseMimeType", "application/json")
                        if (candidate.startsWith("gemini-2.5-flash")) {
                            put("thinkingConfig", JSONObject().apply { put("thinkingBudget", 0) })
                        }
                    })
                }
                val req = Request.Builder()
                    .url("$BASE_URL/$candidate:generateContent")
                    .header("x-goog-api-key", cleanKey)
                    .header("Content-Type", "application/json")
                    .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                    .build()

                client.newCall(req).execute().use { resp ->
                    val rawBody = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        return@withContext parsePlanResponse(rawBody, isFa)
                    }
                    val apiErr = parseApiError(resp.code, rawBody)
                    lastError = apiErr
                    val shouldFallback = resp.code == 404 ||
                        resp.code == 503 ||
                        (resp.code == 400 && (
                            apiErr.apiReason.lowercase().contains("thinking") ||
                                apiErr.apiReason.lowercase().contains("model") ||
                                apiErr.apiReason.lowercase().contains("not supported")
                            ))
                    if (!shouldFallback) {
                        return@withContext AiPlanResult(
                            replyText = if (isFa) apiErr.friendlyFa else apiErr.friendlyEn,
                            actions = emptyList(),
                            isError = true
                        )
                    }
                }
            } catch (e: Exception) {
                val mapped = mapNetworkError(e)
                return@withContext AiPlanResult(
                    replyText = if (isFa) mapped.friendlyFa else mapped.friendlyEn,
                    actions = emptyList(),
                    isError = true
                )
            }
        }

        val err = lastError
        return@withContext AiPlanResult(
            replyText = if (isFa) {
                err?.friendlyFa ?: "اتصال به جمینای ناموفق بود."
            } else {
                err?.friendlyEn ?: "Failed to reach Gemini."
            },
            actions = emptyList(),
            isError = true
        )
    }

    private fun parsePlanResponse(rawJson: String, isFa: Boolean): AiPlanResult {
        return runCatching {
            val extracted = extractResponseText(rawJson)
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()

            // Guard against brief lead/trail commentary outside the JSON object
            val startIdx = extracted.indexOf('{')
            val endIdx = extracted.lastIndexOf('}')
            val jsonStr = if (startIdx >= 0 && endIdx > startIdx) {
                extracted.substring(startIdx, endIdx + 1)
            } else extracted

            val obj = JSONObject(jsonStr)
            val reply = obj.optString("reply").ifBlank {
                if (isFa) "اقدامات پیشنهادی آماده تایید هستند." else "Proposed actions are ready for review."
            }
            val arr = obj.optJSONArray("actions") ?: JSONArray()
            val actions = buildList {
                for (i in 0 until arr.length().coerceAtMost(12)) {
                    val a = arr.optJSONObject(i) ?: continue
                    val type = runCatching { AiActionType.valueOf(a.optString("type").uppercase()) }.getOrNull() ?: continue
                    val paramsObj = a.optJSONObject("params") ?: JSONObject()
                    val map = mutableMapOf<String, String>()
                    paramsObj.keys().forEach { k -> map[k] = paramsObj.opt(k)?.toString().orEmpty() }
                    val sensitive = a.optBoolean("sensitive", false) ||
                        type == AiActionType.LOCK_CHILD_DEVICE ||
                        type == AiActionType.SET_TAMPER_GUARD ||
                        type == AiActionType.REMOVE_APP_LIMIT
                    add(
                        PendingAiAction(
                            type = type,
                            title = a.optString("title").ifBlank { if (isFa) type.labelFa else type.labelEn },
                            description = a.optString("description"),
                            params = map,
                            selected = true,
                            isSensitive = sensitive
                        )
                    )
                }
            }
            AiPlanResult(replyText = reply, actions = actions)
        }.getOrElse {
            AiPlanResult(
                replyText = if (isFa) "پاسخ جمینای قابل تحلیل نبود؛ لطفاً درخواست را واضح‌تر بیان کنید."
                else "Could not parse Gemini response; please rephrase your request.",
                actions = emptyList(),
                isError = true
            )
        }
    }
}
