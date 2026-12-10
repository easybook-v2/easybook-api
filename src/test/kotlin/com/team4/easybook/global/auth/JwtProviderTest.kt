package com.team4.easybook.global.auth

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class JwtProviderTest {

    private val secret = "test-secret-test-secret-test-secret-1234"
    private val now: Instant = Instant.parse("2026-12-10T00:00:00Z")

    private fun providerAt(instant: Instant, secret: String = this.secret, ttlDays: Long = 30) =
        JwtProvider(secret, ttlDays, Clock.fixed(instant, ZoneOffset.UTC))

    @Test
    fun `발급한 토큰에서 사용자 ID 를 읽는다`() {
        val provider = providerAt(now)

        assertEquals(42L, provider.parseUserId(provider.issue(42L)))
    }

    @Test
    fun `다른 키로 서명된 토큰은 받아들이지 않는다`() {
        val token = providerAt(now, secret = "other-secret-other-secret-other-secret-99").issue(42L)

        assertNull(providerAt(now).parseUserId(token))
    }

    @Test
    fun `만료된 토큰은 받아들이지 않는다`() {
        val token = providerAt(now, ttlDays = 30).issue(42L)

        assertEquals(42L, providerAt(now.plusSeconds(29L * 24 * 3600)).parseUserId(token))
        assertNull(providerAt(now.plusSeconds(31L * 24 * 3600)).parseUserId(token))
    }

    @Test
    fun `깨진 토큰은 null 이다`() {
        assertNull(providerAt(now).parseUserId("not-a-jwt"))
        assertNull(providerAt(now).parseUserId(""))
    }

    @Test
    fun `비밀키가 짧으면 토큰을 만들 수 없다`() {
        assertThrows<IllegalStateException> { providerAt(now, secret = "short").issue(1L) }
    }

    @Test
    fun `비밀키 설정이 틀렸으면 토큰을 읽을 때도 조용히 null 이 아니라 설정 오류로 실패한다`() {
        val token = providerAt(now).issue(42L)

        assertThrows<IllegalStateException> { providerAt(now, secret = "").parseUserId(token) }
    }

    @Test
    fun `비밀키가 없어도 객체는 만들어진다`() {
        // 로그인과 무관한 기능이 JWT_SECRET 없이도 뜨도록, 키는 쓸 때 확인한다
        providerAt(now, secret = "")
    }
}
