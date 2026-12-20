package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ReleaseInfo(
    val tagName: String,
    val title: String,
    val notes: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val publishedAt: String
)

sealed class UpdateCheckState {
    data object Idle : UpdateCheckState()
    data object Checking : UpdateCheckState()
    data class UpToDate(val currentVersion: String) : UpdateCheckState()
    data class UpdateAvailable(val release: ReleaseInfo, val currentVersion: String) : UpdateCheckState()
    data class NoReleases(val repoSlug: String) : UpdateCheckState()
    data class Error(val messageFa: String, val messageEn: String) : UpdateCheckState()
}

/**
 * Policy-safe GitHub Releases update checker (no silent APK install / no DCL).
 * Checks latest GitHub release tag, compares semantic versions against BuildConfig.VERSION_NAME,
 * and opens the verified release page or APK download URL in the system browser.
 */
class AppUpdateManager(private val context: Context) {

    companion object {
        const val DEFAULT_REPO = "cryptoroyaa3232-cell/Sync"
        private const val PREFS_NAME = "focus_app_update"
        private const val KEY_REPO = "github_repo"
        private const val KEY_LAST_CHECK = "last_check_ms"
        private const val KEY_DISMISSED_TAG = "dismissed_tag"
        private const val AUTO_CHECK_INTERVAL_MS = 24 * 60 * 60_000L

        private val httpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()

        fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
            val remoteParts = parseSemver(remoteTag)
            val currentParts = parseSemver(currentVersion)
            val maxLen = maxOf(remoteParts.size, currentParts.size)
            for (i in 0 until maxLen) {
                val r = remoteParts.getOrElse(i) { 0 }
                val c = currentParts.getOrElse(i) { 0 }
                if (r != c) return r > c
            }
            return false
        }

        private fun parseSemver(raw: String): List<Int> {
            val cleaned = raw.trim().removePrefix("v").removePrefix("V")
                .substringBefore('-')
                .substringBefore('+')
            return cleaned.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        }
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)
    val state: StateFlow<UpdateCheckState> = _state.asStateFlow()

    private val _repoSlug = MutableStateFlow(prefs.getString(KEY_REPO, DEFAULT_REPO).orEmpty().ifBlank { DEFAULT_REPO })
    val repoSlug: StateFlow<String> = _repoSlug.asStateFlow()

    private val _lastCheckMs = MutableStateFlow(prefs.getLong(KEY_LAST_CHECK, 0L))
    val lastCheckMs: StateFlow<Long> = _lastCheckMs.asStateFlow()

    private val _dismissedTag = MutableStateFlow(prefs.getString(KEY_DISMISSED_TAG, "").orEmpty())
    val dismissedTag: StateFlow<String> = _dismissedTag.asStateFlow()

    val currentVersionName: String = BuildConfig.VERSION_NAME
    val currentVersionCode: Int = BuildConfig.VERSION_CODE

    fun updateRepoSlug(raw: String) {
        val cleaned = raw.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .trim('/')
            .ifBlank { DEFAULT_REPO }
        prefs.edit().putString(KEY_REPO, cleaned).apply()
        _repoSlug.value = cleaned
    }

    fun dismissBannerForTag(tag: String) {
        prefs.edit().putString(KEY_DISMISSED_TAG, tag).apply()
        _dismissedTag.value = tag
    }

    suspend fun autoCheckIfDue() {
        val elapsed = System.currentTimeMillis() - _lastCheckMs.value
        if (elapsed >= AUTO_CHECK_INTERVAL_MS || _lastCheckMs.value == 0L) {
            checkForUpdates(silentIfNoRelease = true)
        }
    }

    suspend fun checkForUpdates(silentIfNoRelease: Boolean = false) {
        if (_state.value is UpdateCheckState.Checking) return
        val slug = _repoSlug.value
        if (!slug.contains('/') || slug.split('/').size != 2) {
            _state.value = UpdateCheckState.Error(
                messageFa = "فرمت ریپازیتوری باید به شکل owner/repo باشد.",
                messageEn = "Repository format must be owner/repo."
            )
            return
        }

        _state.value = UpdateCheckState.Checking

        val result = withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url("https://api.github.com/repos/$slug/releases/latest")
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "FocusApp/${BuildConfig.VERSION_NAME}")
                    .build()

                httpClient.newCall(request).execute().use { resp ->
                    val now = System.currentTimeMillis()
                    prefs.edit().putLong(KEY_LAST_CHECK, now).apply()
                    _lastCheckMs.value = now

                    when (resp.code) {
                        404 -> return@runCatching UpdateCheckState.NoReleases(slug)
                        !in 200..299 -> return@runCatching UpdateCheckState.Error(
                            messageFa = "پاسخ نامعتبر از گیت‌هاب (کد ${resp.code}).",
                            messageEn = "GitHub returned HTTP ${resp.code}."
                        )
                    }

                    val body = resp.body?.string().orEmpty()
                    val json = JSONObject(body)
                    val tag = json.optString("tag_name").trim()
                    if (tag.isBlank()) {
                        return@runCatching UpdateCheckState.NoReleases(slug)
                    }
                    val title = json.optString("name").ifBlank { tag }
                    val notes = json.optString("body").trim()
                    val htmlUrl = json.optString("html_url").ifBlank { "https://github.com/$slug/releases" }
                    val publishedAt = json.optString("published_at").take(10)

                    var apkUrl: String? = null
                    val assets = json.optJSONArray("assets")
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val asset = assets.optJSONObject(i) ?: continue
                            val name = asset.optString("name")
                            if (name.endsWith(".apk", ignoreCase = true)) {
                                apkUrl = asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                                break
                            }
                        }
                    }

                    if (isNewerVersion(tag, currentVersionName)) {
                        UpdateCheckState.UpdateAvailable(
                            release = ReleaseInfo(
                                tagName = tag,
                                title = title,
                                notes = notes,
                                htmlUrl = htmlUrl,
                                apkDownloadUrl = apkUrl,
                                publishedAt = publishedAt
                            ),
                            currentVersion = currentVersionName
                        )
                    } else {
                        UpdateCheckState.UpToDate(currentVersionName)
                    }
                }
            }
        }

        _state.value = result.getOrElse { err ->
            if (silentIfNoRelease) {
                UpdateCheckState.Idle
            } else {
                UpdateCheckState.Error(
                    messageFa = "خطا در اتصال به گیت‌هاب؛ اینترنت را بررسی کنید.",
                    messageEn = err.localizedMessage?.take(80) ?: "Failed to connect to GitHub."
                )
            }
        }.let { checked ->
            if (silentIfNoRelease && checked is UpdateCheckState.NoReleases) UpdateCheckState.Idle
            else checked
        }
    }

    fun openUrl(url: String) {
        val safeUrl = url.takeIf { it.startsWith("https://") || it.startsWith("http://") }
            ?: "https://github.com/${_repoSlug.value}/releases"
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun openReleasesPage() {
        openUrl("https://github.com/${_repoSlug.value}/releases")
    }
}
