package com.youtalk.app.core.session

import com.youtalk.app.core.prompts.Prompts

/**
 * The opening turn YouTalk sends immediately after `setupComplete` so the model greets the
 * learner first instead of waiting for them to break the ice. Pure data so it is unit-testable.
 */
object SessionOpeners {

    const val PLACEMENT =
        "Session started (Stage 1: warm-up). Greet the user warmly in 1 short sentence and ask one easy everyday opening question right now."

    fun freeTalk(topic: String): String =
        "Session started. Topic: '$topic'. Greet the user casually in 1 short sentence and ask one open, inviting question about this topic right now."

    fun drill(topic: String): String =
        "Round 1 (4 minutes) started. Topic: '$topic'. Give a brisk 1-sentence warm welcome inviting them to start talking freely about it, then stop and listen."

    fun deepTopic(topic: String, ideasDepth: String): String =
        "Session started. Topic: '$topic'. Open directly with 1 intriguing angle and 1 sharp question calibrated to ideasDepth='$ideasDepth'."

    /** Mode key -> opening trigger, resolving an empty topic to a curated one. */
    fun forMode(mode: String, topic: String, ideasDepth: String): String {
        val resolved = resolveTopic(mode, topic)
        return when (mode) {
            "DRILL" -> drill(resolved)
            "DEEP_TOPIC" -> deepTopic(resolved, ideasDepth.ifBlank { "B2" })
            "PLACEMENT" -> PLACEMENT
            else -> freeTalk(resolved)
        }
    }

    /** Never open an aimless blank topic: pick a curated one for the mode. */
    fun resolveTopic(mode: String, topic: String): String {
        if (topic.isNotBlank()) return topic.trim()
        val options = Prompts.CURATED_TOPICS[mode].orEmpty()
        return options.randomOrNull() ?: "your day so far"
    }
}
