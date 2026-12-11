package app.timbang.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.File

/** The app's copy buttons must give exactly the prompts documented in AI_PROMPTS.md. */
class AiPromptsTest {
    private val blocks: List<String> = run {
        val md = generateSequence(File("").absoluteFile) { it.parentFile }
            .map { File(it, "AI_PROMPTS.md") }.first { it.exists() }.readText()
        Regex("```text\\n(.*?)\\n```", RegexOption.DOT_MATCHES_ALL).findAll(md).map { it.groupValues[1] }.toList()
    }

    /** The setup prompt is the doc's four steps followed by the daily check-in it schedules. */
    @Test fun setupMatchesTheDoc() = assertEquals(blocks[0] + "\n\n" + blocks[1], AiPrompts.SETUP)

    @Test fun dailyCheckInMatchesTheDoc() = assertEquals(blocks[1], AiPrompts.DAILY_CHECK_IN)
}
