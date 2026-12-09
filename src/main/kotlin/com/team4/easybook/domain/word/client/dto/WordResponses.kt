package com.team4.easybook.domain.word.client.dto

import com.fasterxml.jackson.annotation.JsonProperty
import io.swagger.v3.oas.annotations.media.Schema

@Schema(description = "어휘 테스트에 쓸 단어 목록 (레벨은 알려주지 않습니다)")
data class TestWordsResponse(
    val words: List<String>,
)

@Schema(description = "단어 하나의 평가 결과")
data class WordResultResponse(
    val word: String,
    val knows: Boolean,
    @get:JsonProperty("word_level") val wordLevel: Int,
    @get:JsonProperty("word_level_name") val wordLevelName: String,
)

@Schema(description = "어휘 수준 평가 결과. 필드 이름은 AI 서버 응답과 같은 snake_case 입니다.")
data class EvaluateWordsResponse(
    val words: List<WordResultResponse>,
    @get:JsonProperty("estimated_level") val estimatedLevel: Int,
    @get:JsonProperty("estimated_level_name") val estimatedLevelName: String,
    val explanation: String,
)

@Schema(description = "책 단어 추출 결과")
data class ExtractBookWordsResponse(
    @Schema(description = "저장된 단어 수") val count: Int,
    @Schema(description = "레벨별 단어 수") val levelCounts: Map<Int, Int>,
)
