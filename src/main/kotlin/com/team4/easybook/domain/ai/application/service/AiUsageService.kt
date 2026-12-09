package com.team4.easybook.domain.ai.application.service

import com.team4.easybook.domain.ai.domain.entity.AiUsageDailyEntity
import com.team4.easybook.domain.ai.domain.repository.AiUsageDailyJpaRepository
import org.springframework.beans.factory.annotation.Value
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicReference

enum class ReserveResult {
    /** 변환을 시작해도 된다. 한 번 사용한 것으로 센다. */
    RESERVED,

    /** 오늘 한도를 모두 사용했다. */
    DAILY_LIMIT_REACHED,

    /** AI 서버가 최근 호출 한도(429)로 거절해서 잠시 쉬는 중이다. */
    COOLING_DOWN,
}

/**
 * 하루 AI 변환 횟수를 세어 한도를 지킨다. (한국 시간 자정에 초기화)
 *
 * 서버가 정한 한도와는 별개로, AI 서버가 429로 거절하면 잠시(cooldown) 새 변환을 막아서
 * 한도에 걸린 서버를 계속 두드리지 않는다.
 * 각 저장소 호출은 자기 트랜잭션이라 여기서는 트랜잭션을 열지 않는다.
 */
@Service
class AiUsageService(
    private val repository: AiUsageDailyJpaRepository,
    private val clock: Clock,
    @Value("\${ai.daily-limit:350}") private val dailyLimit: Int,
    @Value("\${ai.quota-cooldown-seconds:300}") private val cooldownSeconds: Long,
    @Value("\${ai.failure-cooldown-seconds:30}") private val failureCooldownSeconds: Long = 30,
) {
    private val blockedUntil = AtomicReference(Instant.EPOCH)

    fun tryReserve(): ReserveResult {
        if (Instant.now(clock).isBefore(blockedUntil.get())) return ReserveResult.COOLING_DOWN

        val today = LocalDate.now(clock)
        if (repository.incrementIfBelow(today, dailyLimit) > 0) return ReserveResult.RESERVED

        // 오늘 줄이 아직 없어서 0이었을 수 있으니 만들어 보고 한 번만 더 시도한다.
        createTodayRowIfMissing(today)
        return if (repository.incrementIfBelow(today, dailyLimit) > 0) {
            ReserveResult.RESERVED
        } else {
            ReserveResult.DAILY_LIMIT_REACHED
        }
    }

    /** 변환하지 못해 쓰지 않은 한 번을 돌려놓는다. */
    fun release() {
        repository.decrement(LocalDate.now(clock))
    }

    /** AI 서버가 호출 한도(429)로 거절했다. 한동안 새 변환을 시작하지 않는다. */
    fun markRateLimited() = blockFor(cooldownSeconds)

    /**
     * AI 호출이 실패(서버 오류, 시간 초과)했다. 죽어 가는 서버에 요청이 쌓여 스레드를 붙잡지 않도록
     * 짧게 쉰다. 한도는 돌려주지만 이 쉬는 시간이 반복 호출을 막는다.
     */
    fun markFailure() = blockFor(failureCooldownSeconds)

    // 이미 더 길게 쉬는 중이면 그 시간을 줄이지 않는다.
    private fun blockFor(seconds: Long) {
        val until = Instant.now(clock).plus(Duration.ofSeconds(seconds))
        blockedUntil.updateAndGet { current -> if (until.isAfter(current)) until else current }
    }

    private fun createTodayRowIfMissing(today: LocalDate) {
        if (repository.existsById(today)) return
        try {
            repository.saveAndFlush(AiUsageDailyEntity(usageDate = today, usedCount = 0))
        } catch (e: DataIntegrityViolationException) {
            // 동시에 다른 요청이 먼저 만들었다. 이미 있으니 그대로 쓰면 된다.
        }
    }
}
