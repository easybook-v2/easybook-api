package com.team4.easybook.domain.word.application.service

import com.team4.easybook.domain.book.domain.entity.BookEntity
import com.team4.easybook.domain.book.domain.repository.BookJpaRepository
import com.team4.easybook.domain.word.client.dto.EvaluateWordsRequest
import com.team4.easybook.domain.word.client.dto.EvaluateWordsResponse
import com.team4.easybook.domain.word.client.dto.WordKnowledge
import com.team4.easybook.domain.word.domain.entity.BookWordEntity
import com.team4.easybook.domain.word.domain.repository.BookWordJpaRepository
import com.team4.easybook.global.client.DifficultyConverterClient
import com.team4.easybook.global.client.ExtractedWord
import com.team4.easybook.global.exception.BookNotFoundException
import com.team4.easybook.global.exception.ExternalApiException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.util.Optional

class WordServiceTest {

    private lateinit var bookRepository: BookJpaRepository
    private lateinit var wordRepository: BookWordJpaRepository
    private lateinit var client: DifficultyConverterClient
    private lateinit var service: WordService

    private val book = BookEntity(id = 1L, title = "날개", author = "이상", totalPages = 8, imageUrl = "x")

    @BeforeEach
    fun setUp() {
        bookRepository = mock(BookJpaRepository::class.java)
        wordRepository = mock(BookWordJpaRepository::class.java)
        client = mock(DifficultyConverterClient::class.java)
        service = WordService(bookRepository, wordRepository, client)
        `when`(bookRepository.findById(1L)).thenReturn(Optional.of(book))
        `when`(bookRepository.findById(404L)).thenReturn(Optional.empty())
    }

    private fun bookWords(): List<BookWordEntity> =
        (1..5).flatMap { level ->
            (1..4).map { BookWordEntity(bookId = 1L, word = "책단어${level}번$it", readingLevel = level) }
        }

    // ---- 테스트 단어 조회 ----

    @Test
    fun `책의 단어 풀에서 9개를 골라 돌려준다`() {
        `when`(wordRepository.findByBookId(1L)).thenReturn(bookWords())

        val response = service.getTestWords(1L)

        assertEquals(9, response.words.size)
        assertTrue(response.words.all { it.startsWith("책단어") })
    }

    @Test
    fun `단어 풀이 없는 책은 공통 단어로 9개를 만든다`() {
        `when`(wordRepository.findByBookId(1L)).thenReturn(emptyList())

        assertEquals(9, service.getTestWords(1L).words.size)
    }

    @Test
    fun `없는 책의 테스트 단어를 요청하면 404 예외`() {
        assertThrows<BookNotFoundException> { service.getTestWords(404L) }
    }

    // ---- 레벨 평가 ----

    private fun request(bookId: Long?, vararg words: Pair<String, Boolean>) =
        EvaluateWordsRequest(bookId, words.map { WordKnowledge(it.first, it.second) })

    @Test
    fun `책 단어는 저장된 레벨로 AI 호출 없이 판정한다`() {
        `when`(wordRepository.findByBookId(1L)).thenReturn(bookWords())
        val answers = arrayOf(
            "책단어1번1" to true, "책단어1번2" to true,
            "책단어2번1" to true, "책단어2번2" to true,
            "책단어3번1" to false, "책단어3번2" to false,
            "책단어4번1" to false, "책단어4번2" to false,
            "책단어5번1" to false,
        )

        val result = service.evaluate(request(1L, *answers))

        val response = result as EvaluateWordsResponse
        assertEquals(2, response.estimatedLevel)
        assertEquals(9, response.words.size)
        assertEquals(3, response.words.first { it.word == "책단어3번1" }.wordLevel)
        verify(client, never()).evaluateWords(org.mockito.ArgumentMatchers.anyMap())
    }

    @Test
    fun `예전 프론트의 고정 단어 9개는 공통 은행 레벨로 판정한다`() {
        val result = service.evaluate(
            request(
                null,
                "한탄" to true, "부귀" to false, "폐단" to false, "고뇌" to false, "파멸" to true,
                "읊조리다" to false, "어폐" to false, "권세" to false, "각설하다" to false,
            )
        )

        val response = result as EvaluateWordsResponse
        assertTrue(response.estimatedLevel in 1..5)
        verify(client, never()).evaluateWords(org.mockito.ArgumentMatchers.anyMap())
    }

    @Test
    fun `레벨을 알 수 없는 단어가 섞이면 AI 서버 평가로 넘긴다`() {
        val aiAnswer = mapOf("estimated_level" to 3)
        `when`(client.evaluateWords(org.mockito.ArgumentMatchers.anyMap())).thenReturn(aiAnswer)
        val words = (1..9).map { "모르는단어$it" to true }.toTypedArray()

        val result = service.evaluate(request(null, *words))

        assertSame(aiAnswer, result)
    }

    @Test
    fun `단어가 비어 있으면 거부한다`() {
        assertThrows<IllegalArgumentException> { service.evaluate(EvaluateWordsRequest(null, emptyList())) }
    }

    @Test
    fun `단어가 너무 많으면 거부한다`() {
        val words = (1..31).map { WordKnowledge("단어$it", true) }

        assertThrows<IllegalArgumentException> { service.evaluate(EvaluateWordsRequest(null, words)) }
    }

    // ---- 단어 추출/저장 ----

    @Test
    fun `추출한 단어를 기존 단어와 교체해서 저장하고 레벨별 개수를 돌려준다`() {
        `when`(client.extractWords("본문", WordService.EXTRACT_COUNT)).thenReturn(
            listOf(ExtractedWord("한탄", 3), ExtractedWord("권세", 4), ExtractedWord("고뇌", 4))
        )

        val response = service.extractBookWords(1L, "본문")

        assertEquals(3, response.count)
        assertEquals(mapOf(3 to 1, 4 to 2), response.levelCounts)
        verify(wordRepository).deleteByBookId(1L)
        verify(wordRepository).saveAll(
            listOf(
                BookWordEntity(bookId = 1L, word = "한탄", readingLevel = 3),
                BookWordEntity(bookId = 1L, word = "권세", readingLevel = 4),
                BookWordEntity(bookId = 1L, word = "고뇌", readingLevel = 4),
            )
        )
    }

    @Test
    fun `뽑힌 단어가 없으면 기존 단어를 지우지 않고 실패한다`() {
        `when`(client.extractWords("본문", WordService.EXTRACT_COUNT)).thenReturn(emptyList())

        assertThrows<ExternalApiException> { service.extractBookWords(1L, "본문") }
        verify(wordRepository, never()).deleteByBookId(1L)
    }

    @Test
    fun `없는 책에는 단어를 추출하지 않는다`() {
        assertThrows<BookNotFoundException> { service.extractBookWords(404L, "본문") }
        verify(client, never()).extractWords("본문", WordService.EXTRACT_COUNT)
    }

    @Test
    fun `본문이 비어 있으면 거부한다`() {
        assertThrows<IllegalArgumentException> { service.extractBookWords(1L, "   ") }
    }
}
