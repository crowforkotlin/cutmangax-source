package com.crow.module_home

import com.crow.module_home.ui.viewmodel.requireTopicBrief
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TopicBriefValidationTest {
    @Test
    fun returnsValidatedBriefText() {
        assertEquals(
            "专题简介",
            requireTopicBrief(Json.parseToJsonElement("""{"brief":"专题简介"}""")),
        )
    }

    @Test
    fun acceptsEmptyTextButRejectsMissingOrMalformedResults() {
        assertEquals("", requireTopicBrief(Json.parseToJsonElement("""{"brief":""}""")))
        val invalidResults =
            listOf(
                "{}",
                "null",
                """{"brief":null}""",
                """{"brief":42}""",
                """{"brief":true}""",
                """{"brief":[]}""",
                """{"brief":{}}""",
                "[]",
                "\"text\"",
            )
        for (raw in invalidResults) {
            assertTrue(raw, runCatching { requireTopicBrief(Json.parseToJsonElement(raw)) }.isFailure)
        }
        assertTrue(runCatching { requireTopicBrief(null) }.isFailure)
    }
}
