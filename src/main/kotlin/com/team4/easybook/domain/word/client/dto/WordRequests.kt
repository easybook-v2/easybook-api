package com.team4.easybook.domain.word.client.dto

import io.swagger.v3.oas.annotations.media.Schema

@Schema(description = "단어 하나와 사용자가 아는지 여부")
data class WordKnowledge(
    @Schema(description = "단어", example = "한탄")
    val word: String,
    @Schema(description = "아는 단어인지", example = "true")
    val knows: Boolean,
)

@Schema(description = "어휘 수준 평가 요청")
data class EvaluateWordsRequest(
    @Schema(
        description = "테스트에 쓴 책 ID. 있으면 그 책에서 뽑은 단어의 레벨을 우선 사용합니다.",
        example = "1",
        nullable = true,
    )
    val bookId: Long? = null,
    @Schema(description = "출제된 단어와 아는지 여부")
    val words: List<WordKnowledge>,
)

@Schema(description = "책 본문에서 어휘 테스트 단어 추출 요청")
data class ExtractBookWordsRequest(
    @Schema(description = "단어를 뽑을 책 본문(여러 페이지를 이어 붙인 원문)")
    val content: String,
)
