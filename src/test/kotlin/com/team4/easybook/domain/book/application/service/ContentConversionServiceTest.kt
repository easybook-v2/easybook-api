package com.team4.easybook.domain.book.application.service

import com.team4.easybook.domain.ai.application.service.AiUsageService
import com.team4.easybook.domain.ai.application.service.ReserveResult
import com.team4.easybook.domain.book.client.dto.response.ContentFallbackReason
import com.team4.easybook.domain.book.domain.entity.BookContentEntity
import com.team4.easybook.domain.book.domain.repository.BookContentJpaRepository
import com.team4.easybook.global.client.DifficultyConverterClient
import com.team4.easybook.global.client.dto.ConvertDifficultyResponse
import com.team4.easybook.global.exception.AiQuotaExceededException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.dao.DataIntegrityViolationException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class ContentConversionServiceTest {

    private lateinit var repository: BookContentJpaRepository
    private lateinit var client: DifficultyConverterClient
    private lateinit var usage: AiUsageService
    private lateinit var service: ContentConversionService

    private val original = BookContentEntity(id = 10L, bookId = 1L, page = 3, readingLevel = 5, content = "어려운 원문")

    private fun converted(text: String) =
        ConvertDifficultyResponse(convertedText = text, levelName = "초등 저학년", originalText = original.content, targetLevel = 2)

    private fun savedLevel2(text: String = "쉬운 글") =
        BookContentEntity(id = 11L, bookId = 1L, page = 3, readingLevel = 2, content = text)

    @BeforeEach
    fun setUp() {
        repository = mock(BookContentJpaRepository::class.java)
        client = mock(DifficultyConverterClient::class.java)
        usage = mock(AiUsageService::class.java)
        service = ContentConversionService(repository, client, usage)
        `when`(repository.findByBookIdAndPageAndReadingLevel(1L, 3, 2)).thenReturn(null)
        `when`(usage.tryReserve()).thenReturn(ReserveResult.RESERVED)
    }

    @Test
    fun `이미 저장된 변환본이 있으면 한도를 쓰지 않고 그대로 돌려준다`() {
        `when`(repository.findByBookIdAndPageAndReadingLevel(1L, 3, 2)).thenReturn(savedLevel2())

        val outcome = service.convert(original, 2)

        assertEquals(ConversionOutcome.Converted(savedLevel2()), outcome)
        verify(usage, never()).tryReserve()
        verify(client, never()).convertDifficulty(2, original.content)
    }

    @Test
    fun `변환에 성공하면 저장해서 돌려준다`() {
        `when`(client.convertDifficulty(2, original.content)).thenReturn(converted("쉬운 글"))
        `when`(repository.save(any(BookContentEntity::class.java))).thenAnswer { it.arguments[0] }

        val outcome = service.convert(original, 2) as ConversionOutcome.Converted

        assertEquals("쉬운 글", outcome.content.content)
        assertEquals(2, outcome.content.readingLevel)
        verify(repository).save(BookContentEntity(bookId = 1L, page = 3, readingLevel = 2, content = "쉬운 글"))
    }

    @Test
    fun `하루 한도를 모두 사용했으면 AI를 부르지 않고 원문으로 대체한다`() {
        `when`(usage.tryReserve()).thenReturn(ReserveResult.DAILY_LIMIT_REACHED)

        val outcome = service.convert(original, 2)

        assertEquals(ConversionOutcome.Fallback(ContentFallbackReason.DAILY_LIMIT), outcome)
        verify(client, never()).convertDifficulty(2, original.content)
    }

    @Test
    fun `쉬는 중이면 AI를 부르지 않고 원문으로 대체한다`() {
        `when`(usage.tryReserve()).thenReturn(ReserveResult.COOLING_DOWN)

        assertEquals(ConversionOutcome.Fallback(ContentFallbackReason.RATE_LIMITED), service.convert(original, 2))
        verify(client, never()).convertDifficulty(2, original.content)
    }

    @Test
    fun `AI 서버가 한도로 거절하면 쉬는 시간을 시작하고 원문으로 대체한다`() {
        `when`(client.convertDifficulty(2, original.content)).thenThrow(AiQuotaExceededException())

        val outcome = service.convert(original, 2)

        assertEquals(ConversionOutcome.Fallback(ContentFallbackReason.RATE_LIMITED), outcome)
        verify(usage).markRateLimited()
        verify(usage, never()).release()
        verify(repository, never()).save(any(BookContentEntity::class.java))
    }

    @Test
    fun `AI 변환이 실패하면 한도를 돌려주고 원문으로 대체한다`() {
        `when`(client.convertDifficulty(2, original.content)).thenReturn(null)

        val outcome = service.convert(original, 2)

        assertEquals(ConversionOutcome.Fallback(ContentFallbackReason.AI_UNAVAILABLE), outcome)
        verify(usage).release()
        verify(usage).markFailure()
        verify(repository, never()).save(any(BookContentEntity::class.java))
    }

    @Test
    fun `한도 기록을 읽지 못해도 오류 대신 원문으로 대체한다`() {
        `when`(usage.tryReserve()).thenThrow(org.springframework.dao.DataAccessResourceFailureException("db down"))

        val outcome = service.convert(original, 2)

        assertEquals(ConversionOutcome.Fallback(ContentFallbackReason.AI_UNAVAILABLE), outcome)
        verify(client, never()).convertDifficulty(2, original.content)
    }

    @Test
    fun `AI가 빈 글을 돌려주면 저장하지 않고 한도를 돌려준다`() {
        `when`(client.convertDifficulty(2, original.content)).thenReturn(converted("  "))

        val outcome = service.convert(original, 2)

        assertEquals(ConversionOutcome.Fallback(ContentFallbackReason.AI_UNAVAILABLE), outcome)
        verify(usage).release()
        verify(repository, never()).save(any(BookContentEntity::class.java))
    }

    @Test
    fun `다른 서버가 먼저 저장해서 중복 저장이 거절되면 그 결과를 쓴다`() {
        `when`(client.convertDifficulty(2, original.content)).thenReturn(converted("내 글"))
        `when`(repository.save(any(BookContentEntity::class.java))).thenThrow(DataIntegrityViolationException("dup"))
        `when`(repository.findByBookIdAndPageAndReadingLevel(1L, 3, 2))
            .thenReturn(null, savedLevel2("먼저 저장된 글"))

        val outcome = service.convert(original, 2) as ConversionOutcome.Converted

        assertEquals("먼저 저장된 글", outcome.content.content)
    }

    @Test
    fun `같은 페이지와 난이도를 동시에 요청해도 변환은 한 번만 한다`() {
        val saved = AtomicInteger(0)
        val stored = AtomicReference<BookContentEntity?>(null)
        `when`(repository.findByBookIdAndPageAndReadingLevel(1L, 3, 2)).thenAnswer { stored.get() }
        `when`(repository.save(any(BookContentEntity::class.java))).thenAnswer {
            saved.incrementAndGet()
            (it.arguments[0] as BookContentEntity).also { entity -> stored.set(entity) }
        }
        `when`(client.convertDifficulty(2, original.content)).thenAnswer {
            Thread.sleep(150)
            converted("쉬운 글")
        }

        val threads = 8
        val pool = Executors.newFixedThreadPool(threads)
        val ready = CountDownLatch(threads)
        val start = CountDownLatch(1)
        val results = (1..threads).map {
            pool.submit<ConversionOutcome> {
                ready.countDown()
                start.await()
                service.convert(original, 2)
            }
        }
        ready.await()
        start.countDown()
        val outcomes = results.map { it.get(10, TimeUnit.SECONDS) }
        pool.shutdown()

        assertEquals(1, saved.get())
        verify(client, times(1)).convertDifficulty(2, original.content)
        assertEquals(threads, outcomes.count { it is ConversionOutcome.Converted })
    }
}
