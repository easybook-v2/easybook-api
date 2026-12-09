package com.team4.easybook.domain.book.application.service

import com.team4.easybook.domain.ai.application.service.AiUsageService
import com.team4.easybook.domain.ai.application.service.ReserveResult
import com.team4.easybook.domain.book.client.dto.response.ContentFallbackReason
import com.team4.easybook.domain.book.domain.entity.BookContentEntity
import com.team4.easybook.domain.book.domain.repository.BookContentJpaRepository
import com.team4.easybook.global.client.DifficultyConverterClient
import com.team4.easybook.global.exception.AiQuotaExceededException
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import java.util.concurrent.ConcurrentHashMap

sealed interface ConversionOutcome {
    /** 저장된(방금 만들었거나 이미 있던) 변환본. */
    data class Converted(val content: BookContentEntity) : ConversionOutcome

    /** 변환하지 못해서 원문으로 대체해야 한다. */
    data class Fallback(val reason: ContentFallbackReason) : ConversionOutcome
}

/**
 * 원문 한 페이지를 요청한 난이도로 변환해서 저장한다. 한 번 저장되면 모든 사용자가 같은 변환본을 읽는다.
 *
 * - 같은 (책, 페이지, 난이도)를 동시에 요청하면 한 번만 변환하고 나머지는 그 결과를 쓴다.
 * - 변환 전에 하루 한도를 확인하고, 한도가 없거나 AI가 실패하면 원문으로 대체하도록 알린다.
 * - AI 호출 동안 DB 트랜잭션을 잡고 있지 않는다. (호출은 느릴 수 있다)
 */
@Service
class ContentConversionService(
    private val contentRepository: BookContentJpaRepository,
    private val converterClient: DifficultyConverterClient,
    private val aiUsageService: AiUsageService,
) {
    private data class ContentKey(val bookId: Long, val page: Int, val level: Int)

    private val inFlight = ConcurrentHashMap<ContentKey, Any>()
    private val log = LoggerFactory.getLogger(javaClass)

    fun convert(original: BookContentEntity, level: Int): ConversionOutcome {
        val key = ContentKey(original.bookId, original.page, level)
        val lock = inFlight.computeIfAbsent(key) { Any() }
        try {
            return synchronized(lock) { convertLocked(original, level) }
        } finally {
            inFlight.remove(key, lock)
        }
    }

    private fun convertLocked(original: BookContentEntity, level: Int): ConversionOutcome {
        // 먼저 들어온 같은 요청이 방금 저장했을 수 있다.
        findSaved(original, level)?.let { return ConversionOutcome.Converted(it) }

        val reserved = try {
            aiUsageService.tryReserve()
        } catch (e: DataAccessException) {
            // 한도 기록을 못 읽어도 읽기 자체는 원문으로 계속된다.
            log.warn("AI 사용량을 확인하지 못해 원문으로 대체합니다.", e)
            return ConversionOutcome.Fallback(ContentFallbackReason.AI_UNAVAILABLE)
        }
        when (reserved) {
            ReserveResult.DAILY_LIMIT_REACHED -> return ConversionOutcome.Fallback(ContentFallbackReason.DAILY_LIMIT)
            ReserveResult.COOLING_DOWN -> return ConversionOutcome.Fallback(ContentFallbackReason.RATE_LIMITED)
            ReserveResult.RESERVED -> Unit
        }

        val convertedText = try {
            converterClient.convertDifficulty(level, original.content)?.convertedText
        } catch (e: AiQuotaExceededException) {
            // 서버가 거절한 호출도 한도에서 돌려주지 않고, 잠시 새 변환을 쉰다.
            aiUsageService.markRateLimited()
            return ConversionOutcome.Fallback(ContentFallbackReason.RATE_LIMITED)
        }

        if (convertedText.isNullOrBlank()) {
            releaseQuietly()
            aiUsageService.markFailure()
            return ConversionOutcome.Fallback(ContentFallbackReason.AI_UNAVAILABLE)
        }
        return ConversionOutcome.Converted(save(original, level, convertedText))
    }

    private fun releaseQuietly() {
        try {
            aiUsageService.release()
        } catch (e: DataAccessException) {
            log.warn("AI 사용 횟수를 돌려놓지 못했습니다.", e)
        }
    }

    private fun findSaved(original: BookContentEntity, level: Int): BookContentEntity? =
        contentRepository.findByBookIdAndPageAndReadingLevel(original.bookId, original.page, level)

    private fun save(original: BookContentEntity, level: Int, text: String): BookContentEntity =
        try {
            contentRepository.save(
                BookContentEntity(bookId = original.bookId, page = original.page, readingLevel = level, content = text)
            )
        } catch (e: DataIntegrityViolationException) {
            // 다른 서버 인스턴스가 먼저 저장했다. 그 결과를 쓴다.
            findSaved(original, level) ?: throw e
        }
}
