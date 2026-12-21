package com.example.ai

import java.util.UUID

/**
 * Typed native Generative UI widgets rendered directly inside Gemini chat bubbles.
 * No untrusted HTML/WebView — 100% Compose, RTL/Persian-native, and live-wired to app mutations.
 */
sealed class AiUiBlock {
    abstract val id: String

    data class StatRow(
        override val id: String = UUID.randomUUID().toString().take(8),
        val title: String,
        val items: List<StatMetric>
    ) : AiUiBlock()

    data class BarChart(
        override val id: String = UUID.randomUUID().toString().take(8),
        val title: String,
        val unit: String = "",
        val bars: List<ChartBar>
    ) : AiUiBlock()

    data class SliderControl(
        override val id: String = UUID.randomUUID().toString().take(8),
        val title: String,
        val subtitle: String = "",
        val paramKey: String,
        val actionIndex: Int = 0,
        val minValue: Float = 0f,
        val maxValue: Float = 240f,
        val step: Float = 5f,
        val currentValue: Float = 60f,
        val unit: String = ""
    ) : AiUiBlock()

    data class RulePreview(
        override val id: String = UUID.randomUUID().toString().take(8),
        val appName: String,
        val limitText: String,
        val scopeLabel: String = "",
        val isStrict: Boolean = false
    ) : AiUiBlock()

    data class ChoiceChips(
        override val id: String = UUID.randomUUID().toString().take(8),
        val title: String,
        val options: List<ChoiceChipOption>
    ) : AiUiBlock()

    data class InfoBanner(
        override val id: String = UUID.randomUUID().toString().take(8),
        val title: String,
        val body: String,
        val tone: String = "info" // info | success | warning | danger
    ) : AiUiBlock()
}

data class StatMetric(
    val label: String,
    val value: String,
    val accent: String = "primary" // primary | online | warning | danger
)

data class ChartBar(
    val label: String,
    val value: Float,
    val maxValue: Float = 100f,
    val displayValue: String = ""
)

data class ChoiceChipOption(
    val label: String,
    val prompt: String
)

/**
 * Persistent local AI chat conversation entry.
 */
data class AiChatSession(
    val id: String = UUID.randomUUID().toString().take(12),
    val title: String = "گفتگوی جدید",
    val updatedAtMs: Long = System.currentTimeMillis(),
    val messages: List<AiChatMessage> = emptyList()
)

/**
 * Online-verified model recommendation discovered via Google Search grounding or API ranking.
 */
data class GeminiModelRecommendation(
    val modelId: String,
    val badge: String, // e.g., Newest / Fastest / Smartest / Recommended
    val reason: String,
    val sourceUrl: String = "",
    val rank: Int = 99
)
