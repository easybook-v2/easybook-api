package com.team4.easybook.domain.word.client.api

import com.team4.easybook.domain.word.application.service.WordService
import com.team4.easybook.domain.word.client.dto.ExtractBookWordsRequest
import com.team4.easybook.domain.word.client.dto.ExtractBookWordsResponse
import com.team4.easybook.domain.word.client.dto.TestWordsResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Word", description = "어휘 수준 평가 API")
@RestController
@RequestMapping("/books/{bookId}/words")
class BookWordController(
    private val wordService: WordService
) {
    @Operation(
        summary = "어휘 테스트 단어 조회",
        description = "그 책 본문에서 미리 뽑아 둔 단어로 어휘 테스트용 단어 9개를 만듭니다. " +
            "책에서 뽑은 단어가 모자라는 레벨은 공통 단어로 채웁니다. 단어의 레벨은 알려주지 않습니다."
    )
    @GetMapping
    fun getTestWords(
        @Parameter(description = "책 ID", required = true) @PathVariable bookId: Long
    ): ResponseEntity<TestWordsResponse> {
        return ResponseEntity.ok(wordService.getTestWords(bookId))
    }

    @Operation(
        summary = "책 단어 추출 (운영용)",
        description = "책 본문에서 AI 서버로 어휘 테스트용 단어를 뽑아 저장합니다. 이미 저장된 단어는 교체됩니다. " +
            "시드 스크립트(scripts/seed/seed_words.py)가 사용합니다."
    )
    @PostMapping("/extract")
    fun extractBookWords(
        @Parameter(description = "책 ID", required = true) @PathVariable bookId: Long,
        @RequestBody request: ExtractBookWordsRequest
    ): ResponseEntity<ExtractBookWordsResponse> {
        return ResponseEntity.ok(wordService.extractBookWords(bookId, request.content))
    }
}
