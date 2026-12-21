package com.example.enforcement

/**
 * Pure, deterministic detector identifying system Settings or Package Installer screens
 * attempting to force-stop, uninstall, clear data, disable Accessibility/Usage Access,
 * or manipulate system time while a strict Focus lock is active.
 */
object TamperGuardMatcher {

    val SETTINGS_AND_INSTALLER_PACKAGES = setOf(
        "com.android.settings",
        "com.samsung.android.settings",
        "com.miui.securitycenter",
        "com.coloros.safecenter",
        "com.huawei.systemmanager",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.samsung.android.packageinstaller",
        "com.google.android.permissioncontroller",
        "com.android.permissioncontroller"
    )

    private val SENSITIVE_CLASS_HINTS = listOf(
        "installedappdetails",
        "appinfodashboard",
        "manageapplications",
        "accessibilitysettings",
        "toggleaccessibility",
        "usageaccess",
        "datetimesettings",
        "datetime",
        "uninstallapp",
        "uninstaller",
        "deviceadmin",
        "developmentsettings",
        "dualapp",
        "parallelspace"
    )

    private val SENSITIVE_ACTION_KEYWORDS = listOf(
        "force stop",
        "uninstall",
        "clear storage",
        "clear data",
        "usage access",
        "accessibility",
        "date & time",
        "set time",
        "automatic date",
        "usb debugging",
        "developer options",
        "device admin",
        "deactivate",
        "توقف اجباری",
        "حذف نصب",
        "حذف برنامه",
        "پاک کردن داده",
        "پاک کردن حافظه",
        "دسترسی‌پذیری",
        "دسترسی مصرف",
        "تاریخ و زمان",
        "تنظیم زمان",
        "مدیر دستگاه",
        "غیرفعال کردن",
        "گزینه‌های برنامه‌نویس",
        "اشکال‌زدایی usb",
        "برنامه‌های دوگانه"
    )

    fun isSettingsOrInstallerPackage(packageName: String): Boolean =
        packageName in SETTINGS_AND_INSTALLER_PACKAGES

    /**
     * Returns a short tamper reason key if the inspected window appears to target Focus
     * or sensitive clock/permission controls while strict protection is active; else null.
     */
    fun detectTamperReason(
        packageName: String,
        className: String?,
        visibleTexts: Collection<String>,
        appLabel: String,
        appPackageName: String
    ): String? {
        if (!isSettingsOrInstallerPackage(packageName)) return null

        val normalizedClass = className.orEmpty().lowercase()
        val combinedText = visibleTexts.joinToString(" ").lowercase()
        val normalizedLabel = appLabel.trim().lowercase()
        val normalizedPkg = appPackageName.trim().lowercase()

        val referencesApp = (normalizedLabel.isNotBlank() && normalizedLabel in combinedText) ||
            (normalizedPkg.isNotBlank() && normalizedPkg in combinedText)

        val isDateTimeScreen = "datetimesettings" in normalizedClass ||
            "date & time" in combinedText ||
            "تاریخ و زمان" in combinedText
        if (isDateTimeScreen) return "clock_tamper_attempt"

        val isUninstallOrInstaller = "packageinstaller" in packageName && referencesApp
        if (isUninstallOrInstaller) return "uninstall_attempt"

        val hasSensitiveClass = SENSITIVE_CLASS_HINTS.any { it in normalizedClass }
        val hasSensitiveAction = SENSITIVE_ACTION_KEYWORDS.any { it in combinedText }

        if (referencesApp && (hasSensitiveClass || hasSensitiveAction)) {
            return when {
                "accessibility" in normalizedClass || "دسترسی‌پذیری" in combinedText || "accessibility" in combinedText ->
                    "accessibility_disable_attempt"
                "usageaccess" in normalizedClass || "دسترسی مصرف" in combinedText || "usage access" in combinedText ->
                    "usage_access_revoke_attempt"
                "uninstall" in combinedText || "حذف نصب" in combinedText ->
                    "uninstall_attempt"
                else -> "app_info_tamper_attempt"
            }
        }

        return null
    }
}
