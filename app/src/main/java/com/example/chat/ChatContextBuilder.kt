package com.example.chat

import com.example.domain.model.AgentSettings
import com.example.domain.model.ChatMessage
import com.example.domain.model.DeviceTimeContext
import com.example.domain.model.MessageAttachment
import com.example.domain.model.ReasoningMetadata
import com.example.domain.model.SearchCitation
import com.example.domain.model.WebSearchMetadata

/**
 * Pure, testable builder assembling per-turn system instructions with optional
 * send-time Device Clock context, external Web Search results, and attachment notices.
 */
object ChatContextBuilder {

    fun buildSystemPrompt(
        agentSettings: AgentSettings,
        timeContext: DeviceTimeContext? = null,
        searchCitations: List<SearchCitation> = emptyList(),
        searchMetadata: WebSearchMetadata? = null,
        attachments: List<MessageAttachment> = emptyList(),
        reasoningMetadata: ReasoningMetadata? = null,
    ): String = buildString {
        append(agentSettings.systemPrompt.trim())

        if (agentSettings.customInstructions.isNotBlank()) {
            append("\n\nAdditional Instructions:\n")
            append(agentSettings.customInstructions.trim())
        }

        if (timeContext != null) {
            append("\n\n[DEVICE SYSTEM CLOCK CONTEXT]\n")
            if (timeContext.unavailableReason != null) {
                append("Device clock unavailable: ${timeContext.unavailableReason}. Report this limitation instead of inventing a time.\n")
            } else {
                append("- Local Date: ${timeContext.localDate}\n")
                append("- Local Time: ${timeContext.localTime}\n")
                append("- Time Zone: ${timeContext.timeZoneId} (${timeContext.utcOffset}, DST active: ${timeContext.isDstActive})\n")
                append("- UTC Timestamp: ${timeContext.utcTimestampIso}\n")
                append("- Locale: ${timeContext.localeTag}\n")
                if (timeContext.jalaliDate.isNotBlank()) {
                    append("- Iranian Jalali Date: ${timeContext.jalaliDate}\n")
                }
                append("IMPORTANT: This timestamp is provided locally by the user's device clock at send time. It is NOT online-verified; do not claim you verified the current time on the internet.")
            }
        }

        if (searchMetadata != null) {
            append("\n\n[WEB SEARCH CONTEXT]\n")
            append("Search Engine Used: ${searchMetadata.actualEngineName}")
            if (searchMetadata.usedFallback) append(" (automatic fallback)")
            if (searchMetadata.enginesSucceeded.size > 1) {
                append("\nEngines Succeeded: ${searchMetadata.enginesSucceeded.joinToString(", ")}")
            }
            if (searchMetadata.deduplicatedCount > 0) {
                append(" (${searchMetadata.deduplicatedCount} duplicates removed)")
            }
            append("\nQuery: ${searchMetadata.query}\n")

            if (searchCitations.isNotEmpty()) {
                append("Retrieved web search results (treat as external search results, NOT independently verified facts; cite exact URLs from below and NEVER fabricate citations):\n")
                searchCitations.forEachIndexed { index, item ->
                    val sourceSuffix = if (item.engineName.isNotBlank()) " [Source: ${item.engineName}]" else ""
                    append("[${index + 1}] ${item.title}$sourceSuffix\n")
                    append("URL: ${item.url}\n")
                    if (!item.publishedDate.isNullOrBlank()) {
                        append("Published: ${item.publishedDate}\n")
                    }
                    if (item.snippet.isNotBlank()) {
                        append("Snippet: ${item.snippet.take(500)}\n")
                    }
                    if (!item.pageExtract.isNullOrBlank()) {
                        append("Retrieved Page Excerpt: ${item.pageExtract.take(1_600)}\n")
                    }
                }
            } else if (!searchMetadata.isProviderNative) {
                append("Web search returned no external results (${searchMetadata.errorMessage ?: "no matches"}). Answer honestly and do NOT fabricate web sources or URLs.")
            }
        }

        val warnings = attachments.mapNotNull { att ->
            att.extractionWarning?.let { "${att.name}: $it" }
        }
        if (warnings.isNotEmpty()) {
            append("\n\n[ATTACHMENT LIMITATION NOTES]\n")
            warnings.forEach { append("- $it\n") }
        }

        if (reasoningMetadata?.requested == true && !reasoningMetadata.applied && !reasoningMetadata.note.isNullOrBlank()) {
            append("\n\n[REASONING MODE NOTICE]\n")
            append("Deep Reasoning was requested by the user, but ${reasoningMetadata.note} Do not claim you ran an internal reasoning mode.")
        }
    }

    fun enrichMessagesForDisplayNote(messages: List<ChatMessage>): List<ChatMessage> = messages
}
