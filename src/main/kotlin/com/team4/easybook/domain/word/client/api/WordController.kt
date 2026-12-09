package com.team4.easybook.domain.word.client.api

import com.team4.easybook.domain.word.application.service.WordService
import com.team4.easybook.domain.word.client.dto.EvaluateWordsRequest
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Word", description = "어휘 수준 평가 API")
@RestController
@RequestMapping("/api/words")
class WordController(
    private val wordService: WordService
) {
    @Operation(
        summary = "어휘 수준 평가",
        description = "출제된 단어와 아는지 여부를 받아 추천 읽기 난이도(1~5)를 판정합니다. " +
            "단어의 레벨을 모두 알 수 있으면(bookId 의 책 단어 또는 공통 단어) 서버가 규칙으로 바로 판정하고, " +
            "모르는 단어가 섞여 있으면 AI 서버의 /evaluate-words 로 전달합니다."
    )
    @PostMapping("/evaluate")
    fun evaluateWords(@RequestBody request: EvaluateWordsRequest): ResponseEntity<Any> {
        return ResponseEntity.ok(wordService.evaluate(request))
    }
}
