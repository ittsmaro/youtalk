package com.youtalk.app

import com.youtalk.app.data.model.StructuredParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StructuredParserTest {

    @Test
    fun `parses a clean placement payload`() {
        val raw = """
            {"speakingLevel":"B1+","ideasDepth":"B2+","primaryFocus":"Slow down and finish your sentences."}
        """.trimIndent()
        val result = StructuredParser.parsePlacement(raw)
        assertNotNull(result)
        assertEquals("B1+", result?.speakingLevel)
        assertEquals("B2+", result?.ideasDepth)
        assertTrue(result?.primaryFocus?.isNotBlank() == true)
    }

    @Test
    fun `parses placement wrapped in prose and code fences`() {
        val raw = """
            Here is the assessment:
            ```json
            {"speakingLevel":"A2","ideasDepth":"B1","primaryFocus":"Add reasons after opinions."}
            ```
        """.trimIndent()
        val result = StructuredParser.parsePlacement(raw)
        assertEquals("A2", result?.speakingLevel)
    }

    @Test
    fun `rejects a truncated placement payload`() {
        val raw = """{"speakingLevel":"B1","ideasDepth":"B2","primaryFoc"""
        assertNull(StructuredParser.parsePlacement(raw))
    }

    @Test
    fun `parses a debrief report with corrections and vocab`() {
        val raw = """
            {
              "snapshot": "You kept the story moving and explained your reasons clearly.",
              "corrections": [
                {"youSaid": "I very like it", "moreNatural": "I really like it", "why": "very does not modify verbs"}
              ],
              "vocabUpgrades": [
                {"simpleWord": "good", "upgrade": "compelling", "example": "It was a compelling argument."}
              ],
              "nextPrompt": "What would you change about that day?"
            }
        """.trimIndent()
        val report = StructuredParser.parseDebrief(raw)
        assertNotNull(report)
        assertEquals(1, report?.corrections?.size)
        assertEquals("compelling", report?.vocabUpgrades?.first()?.upgrade)
        assertEquals("What would you change about that day?", report?.nextPrompt)
    }

    @Test
    fun `malformed debrief falls back to null`() {
        assertNull(StructuredParser.parseDebrief("not json at all"))
        assertNull(StructuredParser.parseDebrief("""{"corrections":[]}"""))
    }

    @Test
    fun `reads text out of a generateContent response`() {
        val body = """
            {"candidates":[{"content":{"parts":[{"text":"{\"snapshot\":\"ok\"}"}]}}]}
        """.trimIndent()
        val text = StructuredParser.textFromGenerateContent(body)
        assertEquals("{\"snapshot\":\"ok\"}", text)
        assertNull(StructuredParser.textFromGenerateContent("{}"))
    }
}
