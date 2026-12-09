package com.team4.easybook.domain.word.application.service

import com.team4.easybook.domain.book.domain.repository.BookJpaRepository
import com.team4.easybook.domain.word.application.FallbackWordBank
import com.team4.easybook.domain.word.application.LeveledWord
import com.team4.easybook.domain.word.application.WordAnswer
import com.team4.easybook.domain.word.application.WordTestPolicy
import com.team4.easybook.domain.word.client.dto.EvaluateWordsRequest
import com.team4.easybook.domain.word.client.dto.EvaluateWordsResponse
import com.team4.easybook.domain.word.client.dto.ExtractBookWordsResponse
import com.team4.easybook.domain.word.client.dto.TestWordsResponse
import com.team4.easybook.domain.word.client.dto.WordResultResponse
import com.team4.easybook.domain.word.domain.entity.BookWordEntity
import com.team4.easybook.domain.word.domain.repository.BookWordJpaRepository
import com.team4.easybook.global.client.DifficultyConverterClient
import com.team4.easybook.global.exception.BookNotFoundException
import com.team4.easybook.global.exception.ExternalApiException
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class WordService(
    private val bookJpaRepository: BookJpaRepository,
    private val bookWordJpaRepository: BookWordJpaRepository,
    private val difficultyConverterClient: DifficultyConverterClient,
) {
    /** 책에서 미리 뽑아 둔 단어로 어휘 테스트 단어 9개를 만든다. 단어가 모자라면 공통 단어로 채운다. */
    @Transactional(readOnly = true)
    fun getTestWords(bookId: Long): TestWordsResponse {
        requireBookExists(bookId)
        val pool = bookWordJpaRepository.findByBookId(bookId).map { LeveledWord(it.word, it.readingLevel) }
        return TestWordsResponse(WordTestPolicy.selectTestWords(pool))
    }

    /** 책 본문에서 단어를 뽑아(AI 서버) 그 책의 기존 단어를 교체해서 저장한다. 뽑힌 게 없으면 기존 단어를 유지한다. */
    @Transactional
    fun extractBookWords(bookId: Long, content: String): ExtractBookWordsResponse {
        require(content.isNotBlank()) { "본문이 비어 있습니다." }
        requireBookExists(bookId)

        val extracted = difficultyConverterClient.extractWords(content, EXTRACT_COUNT)
        if (extracted.isEmpty()) {
            throw ExternalApiException("본문에서 단어를 추출하지 못했습니다.")
        }

        bookWordJpaRepository.deleteByBookId(bookId)
        bookWordJpaRepository.saveAll(
            extracted.map { BookWordEntity(bookId = bookId, word = it.word, readingLevel = it.level) }
        )
        return ExtractBookWordsResponse(
            count = extracted.size,
            levelCounts = extracted.groupingBy { it.level }.eachCount().toSortedMap(),
        )
    }

    /**
     * 사용자의 답변으로 읽기 레벨을 판정한다.
     * 모든 단어의 레벨을 알 수 있으면(그 책의 단어 풀 또는 공통 은행) 규칙으로 바로 판정하고,
     * 하나라도 모르는 단어가 섞여 있으면 예전처럼 AI 서버(/evaluate-words)에 맡긴다.
     * 반환 JSON 형식은 두 경우 모두 AI 서버 응답과 같다(snake_case).
     */
    @Transactional(readOnly = true)
    fun evaluate(request: EvaluateWordsRequest): Any {
        require(request.words.isNotEmpty()) { "단어가 비어 있습니다." }
        require(request.words.size <= MAX_EVALUATE_WORDS) { "한 번에 평가할 수 있는 단어는 최대 ${MAX_EVALUATE_WORDS}개입니다." }

        val bookLevels = request.bookId
            ?.let { id -> bookWordJpaRepository.findByBookId(id).associate { it.word to it.readingLevel } }
            .orEmpty()
        val answers = request.words.map { entry ->
            (bookLevels[entry.word] ?: FallbackWordBank.levelOf(entry.word))
                ?.let { level -> WordAnswer(entry.word, entry.knows, level) }
        }

        if (answers.any { it == null }) {
            return difficultyConverterClient.evaluateWords(
                mapOf("words" to request.words.map { mapOf("word" to it.word, "knows" to it.knows) })
            )
        }
        return toResponse(answers.filterNotNull())
    }

    private fun toResponse(answers: List<WordAnswer>): EvaluateWordsResponse {
        val estimate = WordTestPolicy.estimateLevel(answers)
        return EvaluateWordsResponse(
            words = answers.map {
                WordResultResponse(it.word, it.knows, it.level, WordTestPolicy.levelName(it.level))
            },
            estimatedLevel = estimate.level,
            estimatedLevelName = WordTestPolicy.levelName(estimate.level),
            explanation = estimate.explanation,
        )
    }

    private fun requireBookExists(bookId: Long) {
        bookJpaRepository.findByIdOrNull(bookId)
            ?: throw BookNotFoundException("ID가 ${bookId}인 책을 찾을 수 없습니다.")
    }

    companion object {
        const val EXTRACT_COUNT = 25
        const val MAX_EVALUATE_WORDS = 30
    }
}
