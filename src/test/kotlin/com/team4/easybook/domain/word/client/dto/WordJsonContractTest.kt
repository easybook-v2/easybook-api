package com.team4.easybook.domain.word.client.dto

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** 프론트(postWordAssessment.ts)와 맞춰 둔 JSON 계약을 지키는지 확인한다. */
class WordJsonContractTest {
    private val mapper: ObjectMapper = jacksonObjectMapper()

    @Test
    fun `예전 프론트의 요청(bookId 없음)도 읽는다`() {
        val request: EvaluateWordsRequest =
            mapper.readValue("""{"words":[{"word":"한탄","knows":true},{"word":"부귀","knows":false}]}""")

        assertNull(request.bookId)
        assertEquals(listOf(WordKnowledge("한탄", true), WordKnowledge("부귀", false)), request.words)
    }

    @Test
    fun `bookId 가 있는 요청을 읽는다`() {
        val request: EvaluateWordsRequest =
            mapper.readValue("""{"bookId":3,"words":[{"word":"한탄","knows":true}]}""")

        assertEquals(3L, request.bookId)
    }

    @Test
    fun `평가 응답은 AI 서버와 같은 snake_case 키로 나간다`() {
        val response = EvaluateWordsResponse(
            words = listOf(WordResultResponse("한탄", true, 3, "중학생 수준")),
            estimatedLevel = 3,
            estimatedLevelName = "중학생 수준",
            explanation = "설명",
        )

        val json = mapper.readTree(mapper.writeValueAsString(response))

        assertEquals(3, json["estimated_level"].asInt())
        assertEquals("중학생 수준", json["estimated_level_name"].asText())
        assertEquals("설명", json["explanation"].asText())
        val word = json["words"][0]
        assertEquals("한탄", word["word"].asText())
        assertEquals(true, word["knows"].asBoolean())
        assertEquals(3, word["word_level"].asInt())
        assertEquals("중학생 수준", word["word_level_name"].asText())
        assertEquals(false, json.has("estimatedLevel"))
        assertEquals(false, word.has("wordLevel"))
    }

    @Test
    fun `테스트 단어 응답에는 레벨이 들어 있지 않다`() {
        val json = mapper.readTree(mapper.writeValueAsString(TestWordsResponse(listOf("한탄", "권세"))))

        assertEquals(listOf("한탄", "권세"), json["words"].map { it.asText() })
    }
}
