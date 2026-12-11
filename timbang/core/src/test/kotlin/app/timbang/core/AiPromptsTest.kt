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

    @Test fun connectionTestMatchesTheDoc() = assertEquals(blocks[0], AiPrompts.CONNECTION_TEST)

    @Test fun dailyCheckInMatchesTheDoc() = assertEquals(blocks[1], AiPrompts.DAILY_CHECK_IN)
}
