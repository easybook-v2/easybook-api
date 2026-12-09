package com.team4.easybook.domain.ai.application.service

import com.team4.easybook.domain.ai.domain.entity.AiUsageDailyEntity
import com.team4.easybook.domain.ai.domain.repository.AiUsageDailyJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.dao.DataIntegrityViolationException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class AiUsageServiceTest {

    private val zone = ZoneId.of("Asia/Seoul")
    private val today = LocalDate.of(2026, 12, 9)
    private lateinit var repository: AiUsageDailyJpaRepository

    private class MutableClock(var instant: Instant, private val zone: ZoneId) : Clock() {
        override fun getZone(): ZoneId = zone
        override fun withZone(zone: ZoneId): Clock = MutableClock(instant, zone)
        override fun instant(): Instant = instant
    }

    private lateinit var clock: MutableClock
    private lateinit var service: AiUsageService

    @BeforeEach
    fun setUp() {
        repository = mock(AiUsageDailyJpaRepository::class.java)
        // 2026-12-09 12:00 KST
        clock = MutableClock(today.atTime(12, 0).atZone(zone).toInstant(), zone)
        service = AiUsageService(repository, clock, dailyLimit = 2, cooldownSeconds = 300)
    }

    @Test
    fun `한도가 남아 있으면 예약된다`() {
        `when`(repository.incrementIfBelow(today, 2)).thenReturn(1)

        assertEquals(ReserveResult.RESERVED, service.tryReserve())
    }

    @Test
    fun `오늘 줄이 없으면 만든 뒤 다시 시도해서 예약된다`() {
        `when`(repository.incrementIfBelow(today, 2)).thenReturn(0, 1)
        `when`(repository.existsById(today)).thenReturn(false)

        assertEquals(ReserveResult.RESERVED, service.tryReserve())
        verify(repository).saveAndFlush(AiUsageDailyEntity(today, 0))
    }

    @Test
    fun `동시에 다른 요청이 오늘 줄을 먼저 만들어도 예약된다`() {
        `when`(repository.incrementIfBelow(today, 2)).thenReturn(0, 1)
        `when`(repository.existsById(today)).thenReturn(false)
        `when`(repository.saveAndFlush(AiUsageDailyEntity(today, 0))).thenThrow(DataIntegrityViolationException("dup"))

        assertEquals(ReserveResult.RESERVED, service.tryReserve())
    }

    @Test
    fun `오늘 한도를 모두 사용했으면 거절된다`() {
        `when`(repository.incrementIfBelow(today, 2)).thenReturn(0)
        `when`(repository.existsById(today)).thenReturn(true)

        assertEquals(ReserveResult.DAILY_LIMIT_REACHED, service.tryReserve())
        verify(repository, never()).saveAndFlush(AiUsageDailyEntity(today, 0))
    }

    @Test
    fun `AI 서버가 한도로 거절한 뒤에는 쉬는 시간 동안 저장소를 확인하지 않고 거절한다`() {
        service.markRateLimited()

        assertEquals(ReserveResult.COOLING_DOWN, service.tryReserve())
        verify(repository, never()).incrementIfBelow(today, 2)
    }

    @Test
    fun `쉬는 시간이 지나면 다시 예약할 수 있다`() {
        `when`(repository.incrementIfBelow(today, 2)).thenReturn(1)
        service.markRateLimited()

        clock.instant = clock.instant.plusSeconds(301)

        assertEquals(ReserveResult.RESERVED, service.tryReserve())
    }

    @Test
    fun `날짜가 바뀌면 새 날짜로 센다`() {
        val tomorrow = today.plusDays(1)
        `when`(repository.incrementIfBelow(tomorrow, 2)).thenReturn(1)
        clock.instant = tomorrow.atTime(0, 5).atZone(zone).toInstant()

        assertEquals(ReserveResult.RESERVED, service.tryReserve())
        verify(repository, times(1)).incrementIfBelow(tomorrow, 2)
    }

    @Test
    fun `한국 시간 기준으로 날짜를 센다`() {
        // 2026-12-09 16:00 UTC 는 한국 시간으로 12-10 01:00 이다.
        clock.instant = LocalDate.of(2026, 12, 9).atTime(16, 0).toInstant(ZoneOffset.UTC)
        `when`(repository.incrementIfBelow(LocalDate.of(2026, 12, 10), 2)).thenReturn(1)

        assertEquals(ReserveResult.RESERVED, service.tryReserve())
    }

    @Test
    fun `쓰지 않은 한 번을 돌려놓는다`() {
        service.release()

        verify(repository).decrement(today)
    }

    @Test
    fun `한도가 0이면 항상 거절된다`() {
        val closed = AiUsageService(repository, clock, dailyLimit = 0, cooldownSeconds = 300)
        `when`(repository.incrementIfBelow(today, 0)).thenReturn(0)
        `when`(repository.existsById(today)).thenReturn(true)

        assertEquals(ReserveResult.DAILY_LIMIT_REACHED, closed.tryReserve())
    }

    @Test
    fun `AI 호출이 실패하면 짧게 쉬고 그동안 거절한다`() {
        service.markFailure()

        assertEquals(ReserveResult.COOLING_DOWN, service.tryReserve())
        verify(repository, never()).incrementIfBelow(today, 2)

        clock.instant = clock.instant.plusSeconds(31)
        `when`(repository.incrementIfBelow(today, 2)).thenReturn(1)
        assertEquals(ReserveResult.RESERVED, service.tryReserve())
    }

    @Test
    fun `짧은 실패 쉬는 시간이 긴 429 쉬는 시간을 줄이지 않는다`() {
        service.markRateLimited()
        service.markFailure()

        clock.instant = clock.instant.plusSeconds(31)
        assertEquals(ReserveResult.COOLING_DOWN, service.tryReserve())
    }
}
