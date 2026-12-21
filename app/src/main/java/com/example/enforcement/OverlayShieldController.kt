package com.example.enforcement

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.model.BlockReason

/**
 * Displays a persistent pure-AMOLED (#000000) `TYPE_APPLICATION_OVERLAY` system shield directly
 * over blocked apps. It stays pinned solidly until the user explicitly taps "Go Home", presses
 * Back, or grants a valid one-time extension — preventing instant eviction or flicker.
 */
object OverlayShieldController {

    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var activeView: View? = null
    @Volatile private var activePackage: String? = null
    @Volatile private var windowManager: WindowManager? = null

    fun canShow(context: Context): Boolean = try {
        Settings.canDrawOverlays(context)
    } catch (_: Exception) {
        false
    }

    fun isShowing(): Boolean = activeView != null

    fun isShowingFor(packageId: String): Boolean = activeView != null && activePackage == packageId

    fun show(
        context: Context,
        packageId: String,
        appLabel: String,
        reason: BlockReason,
        isStrictLocked: Boolean,
        isFa: Boolean,
        cooldownRemainingSeconds: Long,
        focusEndEpochMs: Long,
        usedMinutesToday: Long,
        limitMinutesToday: Long,
        customBanner: String? = null,
        onGoHome: () -> Unit
    ): Boolean {
        val appCtx = context.applicationContext
        if (!canShow(appCtx)) return false

        mainHandler.post {
            if (activeView != null && activePackage == packageId && customBanner == null) {
                return@post
            }
            dismissInternal()

            val wm = appCtx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return@post
            windowManager = wm

            val boldTypeface: Typeface = runCatching {
                val resId = if (isFa) R.font.vazirmatn_700 else R.font.plus_jakarta_sans_700
                ResourcesCompat.getFont(appCtx, resId) ?: Typeface.DEFAULT_BOLD
            }.getOrDefault(Typeface.DEFAULT_BOLD)

            val semiBoldTypeface: Typeface = runCatching {
                val resId = if (isFa) R.font.vazirmatn_600 else R.font.plus_jakarta_sans_600
                ResourcesCompat.getFont(appCtx, resId) ?: Typeface.DEFAULT_BOLD
            }.getOrDefault(Typeface.DEFAULT_BOLD)

            // Pure AMOLED #000000 palette matching BlockShieldActivity
            val bgColor = Color.BLACK
            val cardColor = Color.parseColor("#0A0A0C")
            val subtleColor = Color.parseColor("#141418")
            val hairlineColor = Color.argb(38, 255, 255, 255)
            val primaryText = Color.WHITE
            val secondaryText = Color.parseColor("#A1A1AA")
            val accentColor = when (reason) {
                BlockReason.BEDTIME -> Color.parseColor("#60A5FA")
                BlockReason.FOCUS_MODE -> Color.parseColor("#4ADE80")
                BlockReason.COOLDOWN -> Color.parseColor("#FBBF24")
                else -> Color.parseColor("#F87171")
            }

            fun dp(v: Int): Int = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                v.toFloat(),
                appCtx.resources.displayMetrics
            ).toInt()

            val root = object : FrameLayout(appCtx) {
                override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                    if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                        dismissInternal()
                        onGoHome()
                        return true
                    }
                    return super.dispatchKeyEvent(event)
                }
            }.apply {
                setBackgroundColor(bgColor)
                isFocusable = true
                isFocusableInTouchMode = true
                isClickable = true
                layoutDirection = if (isFa) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            }

            val card = LinearLayout(appCtx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(28).toFloat()
                    setColor(cardColor)
                    setStroke(dp(1), hairlineColor)
                }
                setPadding(dp(24), dp(28), dp(24), dp(24))
            }

            val badge = TextView(appCtx).apply {
                text = if (isStrictLocked || reason == BlockReason.DEVICE_LOCKED) {
                    if (isFa) "قفل سخت‌گیرانه" else "Strict Lock"
                } else if (customBanner != null) {
                    if (isFa) "محافظ ضد دستکاری" else "Tamper Guard"
                } else {
                    "Focus"
                }
                setTextColor(accentColor)
                textSize = 12.5f
                typeface = boldTypeface
                setPadding(dp(14), dp(6), dp(14), dp(6))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(999).toFloat()
                    setColor(subtleColor)
                    setStroke(dp(1), Color.argb(90, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)))
                }
            }
            card.addView(badge, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(16) })

            val title = TextView(appCtx).apply {
                text = customBanner ?: when (reason) {
                    BlockReason.DEVICE_LOCKED -> if (isFa) "دستگاه قفل شده است" else "Device locked"
                    BlockReason.BEDTIME -> if (isFa) "زمان خواب فعال است" else "Bedtime mode active"
                    BlockReason.FOCUS_MODE -> if (isFa) "در حال تمرکز عمیق" else "Focus mode active"
                    BlockReason.COOLDOWN -> if (isFa) "زمان استراحت اجباری" else "Cooldown active"
                    BlockReason.LAUNCH_LIMIT -> if (isFa) "سقف دفعات باز کردن" else "Launch limit reached"
                    BlockReason.WEEKLY_LIMIT -> if (isFa) "سقف هفتگی تمام شد" else "Weekly limit reached"
                    BlockReason.SCHEDULE -> if (isFa) "خارج از بازه مجاز" else "Outside allowed schedule"
                    BlockReason.BLACKLIST -> if (isFa) "برنامه همیشه مسدود" else "Always blocked"
                    else -> if (isFa) "زمان مجاز امروز تمام شد" else "Daily limit reached"
                }
                setTextColor(primaryText)
                textSize = 22f
                gravity = Gravity.CENTER
                typeface = boldTypeface
            }
            card.addView(title, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) })

            val appPill = TextView(appCtx).apply {
                text = appLabel
                setTextColor(secondaryText)
                textSize = 13f
                typeface = boldTypeface
                setPadding(dp(14), dp(6), dp(14), dp(6))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(999).toFloat()
                    setColor(subtleColor)
                    setStroke(dp(1), hairlineColor)
                }
            }
            card.addView(appPill, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) })

            val detail = TextView(appCtx).apply {
                text = when {
                    customBanner != null -> if (isFa) {
                        "تا پایان قفل سخت‌گیرانه امکان تغییر تنظیمات یا توقف محافظت وجود ندارد."
                    } else {
                        "Changing settings or stopping protection is blocked during strict lock."
                    }
                    reason == BlockReason.COOLDOWN && cooldownRemainingSeconds > 0L -> {
                        val m = cooldownRemainingSeconds / 60L
                        val s = cooldownRemainingSeconds % 60L
                        if (isFa) "برای باز کردن مجدد $appLabel، %02d:%02d صبر کنید.".format(m, s)
                        else "Wait %02d:%02d before reopening $appLabel.".format(m, s)
                    }
                    isStrictLocked || reason == BlockReason.DEVICE_LOCKED -> if (isFa) {
                        "دسترسی به $appLabel قفل سخت‌گیرانه شده و امکان تمدید یک‌باره وجود ندارد."
                    } else {
                        "$appLabel is strictly locked. Extensions are disabled."
                    }
                    limitMinutesToday > 0L -> if (isFa) {
                        "$usedMinutesToday از $limitMinutesToday دقیقه مجاز $appLabel مصرف شده است."
                    } else {
                        "Used $usedMinutesToday of $limitMinutesToday min for $appLabel today."
                    }
                    else -> if (isFa) {
                        "دسترسی به $appLabel طبق قانون فعال شما متوقف شده است."
                    } else {
                        "Access to $appLabel is paused by your active rule."
                    }
                }
                setTextColor(secondaryText)
                textSize = 14f
                gravity = Gravity.CENTER
                typeface = semiBoldTypeface
                setLineSpacing(dp(4).toFloat(), 1f)
            }
            card.addView(detail, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(24) })

            val goHomeBtn = TextView(appCtx).apply {
                text = if (isFa) "بازگشت به خانه" else "Go home"
                setTextColor(Color.BLACK)
                textSize = 15.5f
                gravity = Gravity.CENTER
                typeface = boldTypeface
                minimumHeight = dp(52)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(999).toFloat()
                    setColor(Color.WHITE)
                }
                setOnClickListener {
                    dismissInternal()
                    onGoHome()
                }
            }
            card.addView(goHomeBtn, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(52)
            ))

            val canOfferExtension = customBanner == null &&
                !isStrictLocked &&
                reason != BlockReason.DEVICE_LOCKED

            if (canOfferExtension) {
                val extendBtn = TextView(appCtx).apply {
                    text = if (isFa) "تمدید یک‌باره (سهمیه هفتگی)" else "One-time extension"
                    setTextColor(primaryText)
                    textSize = 14f
                    gravity = Gravity.CENTER
                    typeface = boldTypeface
                    minimumHeight = dp(48)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(999).toFloat()
                        setColor(Color.TRANSPARENT)
                        setStroke(dp(1), Color.argb(72, 255, 255, 255))
                    }
                    setOnClickListener {
                        dismissInternal()
                        val intent = Intent(appCtx, BlockShieldActivity::class.java).apply {
                            addFlags(
                                Intent.FLAG_ACTIVITY_NEW_TASK or
                                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                    Intent.FLAG_ACTIVITY_NO_ANIMATION
                            )
                            putExtra(BlockShieldActivity.EXTRA_PACKAGE_ID, packageId)
                            putExtra(BlockShieldActivity.EXTRA_APP_LABEL, appLabel)
                            putExtra(BlockShieldActivity.EXTRA_BLOCK_REASON, reason.name)
                            putExtra(BlockShieldActivity.EXTRA_COOLDOWN_SECONDS, cooldownRemainingSeconds)
                            putExtra(BlockShieldActivity.EXTRA_FOCUS_END_MS, focusEndEpochMs)
                            putExtra(BlockShieldActivity.EXTRA_USED_MINUTES, usedMinutesToday)
                            putExtra(BlockShieldActivity.EXTRA_LIMIT_MINUTES, limitMinutesToday)
                            putExtra(BlockShieldActivity.EXTRA_STRICT_LOCKED, false)
                            putExtra(BlockShieldActivity.EXTRA_OPEN_EXTENSIONS, true)
                        }
                        runCatching { appCtx.startActivity(intent) }
                    }
                }
                card.addView(extendBtn, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(48)
                ).apply { topMargin = dp(10) })
            }

            val rootParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            ).apply {
                leftMargin = dp(20)
                rightMargin = dp(20)
            }
            root.addView(card, rootParams)

            val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }

            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                windowType,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.OPAQUE
            ).apply {
                gravity = Gravity.CENTER
            }

            runCatching {
                wm.addView(root, lp)
                root.requestFocus()
                activeView = root
                activePackage = packageId
            }
        }
        return true
    }

    fun dismiss() {
        mainHandler.post { dismissInternal() }
    }

    private fun dismissInternal() {
        val view = activeView ?: return
        runCatching { windowManager?.removeViewImmediate(view) }
        activeView = null
        activePackage = null
    }
}
