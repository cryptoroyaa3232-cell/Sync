package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalGlassTokens
import com.example.update.ReleaseInfo
import com.example.update.UpdateCheckState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AppUpdateCard(
    currentVersion: String,
    repoSlug: String,
    lastCheckMs: Long,
    updateState: UpdateCheckState,
    onCheckNow: () -> Unit,
    onSaveRepo: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenReleasesPage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val isFa = LocalAppLanguage.current == AppLanguage.FA
    var repoExpanded by remember { mutableStateOf(false) }
    var repoDraft by remember(repoSlug) { mutableStateOf(repoSlug) }

    val lastCheckText = remember(lastCheckMs, isFa) {
        if (lastCheckMs <= 0L) {
            if (isFa) "هنوز بررسی نشده" else "Not checked yet"
        } else {
            val fmt = SimpleDateFormat("yyyy/MM/dd • HH:mm", Locale.getDefault())
            val formatted = fmt.format(Date(lastCheckMs))
            if (isFa) "آخرین بررسی: $formatted" else "Last checked: $formatted"
        }
    }

    FocusCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = 16.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(FocusRadius.sm))
                    .background(tokens.primarySoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = tokens.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isFa) "به‌روزرسانی از گیت‌هاب" else "GitHub Updates",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary
                )
                Text(
                    text = if (isFa) "نسخه فعلی: $currentVersion • $lastCheckText"
                    else "Version $currentVersion • $lastCheckText",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        when (updateState) {
            UpdateCheckState.Idle -> Unit
            UpdateCheckState.Checking -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = tokens.primary)
                    Text(
                        text = if (isFa) "در حال بررسی آخرین نسخه در گیت‌هاب..." else "Checking GitHub releases...",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                }
                Spacer(Modifier.height(10.dp))
            }
            is UpdateCheckState.UpToDate -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = tokens.online, modifier = Modifier.size(18.dp))
                    Text(
                        text = if (isFa) "شما از آخرین نسخه (${updateState.currentVersion}) استفاده می‌کنید."
                        else "You are on the latest version (${updateState.currentVersion}).",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.online,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(Modifier.height(10.dp))
            }
            is UpdateCheckState.NoReleases -> {
                Text(
                    text = if (isFa) "هنوز نسخه منتشرشده‌ای (Release) در این ریپازیتوری ثبت نشده است."
                    else "No published releases found for ${updateState.repoSlug} yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )
                Spacer(Modifier.height(10.dp))
            }
            is UpdateCheckState.Error -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = tokens.danger, modifier = Modifier.size(18.dp))
                    Text(
                        text = if (isFa) updateState.messageFa else updateState.messageEn,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.danger
                    )
                }
                Spacer(Modifier.height(10.dp))
            }
            is UpdateCheckState.UpdateAvailable -> {
                val rel = updateState.release
                Surface(
                    shape = RoundedCornerShape(FocusRadius.md),
                    color = tokens.primarySoft,
                    border = BorderStroke(1.dp, tokens.primary.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (isFa) "نسخه جدید موجود است: ${rel.tagName}"
                            else "New version available: ${rel.tagName}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = tokens.primary
                        )
                        if (rel.publishedAt.isNotBlank()) {
                            Text(
                                text = if (isFa) "تاریخ انتشار: ${rel.publishedAt}" else "Published: ${rel.publishedAt}",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textSecondary
                            )
                        }
                        if (rel.notes.isNotBlank()) {
                            Text(
                                text = rel.notes.take(260),
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textPrimary,
                                maxLines = 5,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = { onOpenUrl(rel.apkDownloadUrl ?: rel.htmlUrl) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("update_download_button")
                        ) {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isFa) "دریافت نسخه جدید از مرورگر" else "Download update in browser",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onCheckNow,
                enabled = updateState !is UpdateCheckState.Checking,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = tokens.primary),
                modifier = Modifier
                    .weight(1f)
                    .testTag("check_update_button")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isFa) "بررسی آپدیت" else "Check now",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.Bold
                )
            }
            OutlinedButton(
                onClick = onOpenReleasesPage,
                shape = CircleShape,
                modifier = Modifier.testTag("open_releases_page_button")
            ) {
                Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
            }
            OutlinedButton(
                onClick = { repoExpanded = !repoExpanded },
                shape = CircleShape
            ) {
                Text(
                    text = if (isFa) "مخزن" else "Repo",
                    maxLines = 1
                )
            }
        }

        AnimatedVisibility(
            visible = repoExpanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier.padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = repoDraft,
                    onValueChange = { repoDraft = it },
                    label = { Text(if (isFa) "آدرس مخزن گیت‌هاب (owner/repo)" else "GitHub repository (owner/repo)") },
                    singleLine = true,
                    shape = RoundedCornerShape(FocusRadius.md),
                    modifier = Modifier.fillMaxWidth().testTag("update_repo_input")
                )
                Button(
                    onClick = {
                        onSaveRepo(repoDraft)
                        repoExpanded = false
                    },
                    shape = CircleShape,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(if (isFa) "ذخیره مخزن" else "Save repository")
                }
            }
        }
    }
}

@Composable
fun UpdateAvailableBanner(
    release: ReleaseInfo,
    onOpenUpdate: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val isFa = LocalAppLanguage.current == AppLanguage.FA

    Surface(
        shape = RoundedCornerShape(FocusRadius.lg),
        color = tokens.primarySoft,
        border = BorderStroke(1.dp, tokens.primary.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("dashboard_update_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Rounded.CloudDownload, contentDescription = null, tint = tokens.primary, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isFa) "نسخه جدید ${release.tagName} آماده است" else "Update ${release.tagName} is available",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isFa) "برای مشاهده و دانلود ضربه بزنید" else "Tap to view and download",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary
                )
            }
            OutlinedButton(
                onClick = onOpenUpdate,
                shape = CircleShape,
                modifier = Modifier.testTag("dashboard_update_open_btn")
            ) {
                Text(if (isFa) "دریافت" else "Get", fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = if (isFa) "بستن" else "Dismiss", tint = tokens.textSecondary)
            }
        }
    }
}
