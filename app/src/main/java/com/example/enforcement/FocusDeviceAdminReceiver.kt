package com.example.enforcement

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.example.data.local.LocalPreferencesStore
import com.example.data.model.AppLanguage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Lightweight Device Admin receiver that prevents quick accidental or unauthorized uninstallation
 * while protection is enabled. Deactivating it requires going through Device Admin settings
 * (which is itself guarded by Accessibility Tamper Guard during strict/child protection).
 */
class FocusDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        val isFa = runCatching {
            runBlocking { LocalPreferencesStore(context).preferencesFlow.first().language == AppLanguage.FA }
        }.getOrDefault(true)
        return if (isFa) {
            "غیرفعال کردن محافظ حذف باعث می‌شود امکان حذف سریع برنامه Focus وجود داشته باشد."
        } else {
            "Disabling uninstall protection will allow Focus to be uninstalled quickly."
        }
    }

    companion object {
        fun componentName(context: Context): ComponentName =
            ComponentName(context.applicationContext, FocusDeviceAdminReceiver::class.java)

        fun isActive(context: Context): Boolean {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return false
            return runCatching { dpm.isAdminActive(componentName(context)) }.getOrDefault(false)
        }

        fun createActivationIntent(context: Context, isFa: Boolean): Intent {
            return Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, componentName(context))
                putExtra(
                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    if (isFa) {
                        "این مجوز از حذف سریع یا ناخواسته برنامه Focus جلوگیری می‌کند و فقط در صورت نیاز با تأیید شما غیرفعال می‌شود."
                    } else {
                        "Prevents quick or unauthorized uninstallation of Focus until you explicitly deactivate it."
                    }
                )
            }
        }

        fun deactivate(context: Context) {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return
            runCatching { dpm.removeActiveAdmin(componentName(context)) }
        }
    }
}
