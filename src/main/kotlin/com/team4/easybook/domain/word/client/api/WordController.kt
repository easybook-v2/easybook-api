package com.team4.easybook.domain.word.client.api

import com.team4.easybook.global.client.DifficultyConverterClient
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
    private val difficultyConverterClient: DifficultyConverterClient
) {
    @Operation(
        summary = "어휘 수준 평가",
        description = "단어 9개와 아는지 여부를 받아 추천 읽기 난이도를 판정합니다. AI 서버의 /evaluate-words 로 전달합니다."
    )
    @PostMapping("/evaluate")
    fun evaluateWords(@RequestBody request: Map<String, Any>): ResponseEntity<Map<*, *>> {
        return ResponseEntity.ok(difficultyConverterClient.evaluateWords(request))
    }
}
