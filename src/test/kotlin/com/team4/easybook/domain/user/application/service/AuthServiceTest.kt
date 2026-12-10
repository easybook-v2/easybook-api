package com.team4.easybook.domain.user.application.service

import com.team4.easybook.domain.user.domain.entity.UserEntity
import com.team4.easybook.domain.user.domain.repository.UserJpaRepository
import com.team4.easybook.global.auth.JwtProvider
import com.team4.easybook.global.client.KakaoOAuthClient
import com.team4.easybook.global.client.KakaoProfile
import com.team4.easybook.global.exception.UnauthorizedException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class AuthServiceTest {

    private lateinit var userRepository: UserJpaRepository
    private lateinit var kakao: KakaoOAuthClient
    private lateinit var jwt: JwtProvider
    private lateinit var service: AuthService

    @BeforeEach
    fun setUp() {
        userRepository = mock(UserJpaRepository::class.java)
        kakao = mock(KakaoOAuthClient::class.java)
        jwt = JwtProvider(
            "test-secret-test-secret-test-secret-1234",
            30,
            Clock.fixed(Instant.parse("2026-12-10T00:00:00Z"), ZoneOffset.UTC),
        )
        service = AuthService(userRepository, kakao, jwt)
    }

    @Test
    fun `처음 로그인하면 가입시키고 토큰을 준다`() {
        `when`(kakao.fetchProfile("code", "https://app/cb")).thenReturn(KakaoProfile(1001L, "민수"))
        `when`(userRepository.findByKakaoId(1001L)).thenReturn(null)
        `when`(userRepository.save(UserEntity(username = "민수", kakaoId = 1001L)))
            .thenReturn(UserEntity(id = 7L, username = "민수", kakaoId = 1001L))

        val result = service.loginWithKakao("code", "https://app/cb")

        assertEquals(7L, result.user.id)
        assertEquals("민수", result.user.nickname)
        assertEquals(7L, jwt.parseUserId(result.accessToken))
    }

    @Test
    fun `이미 가입한 사용자는 새로 만들지 않고 같은 사용자로 로그인한다`() {
        `when`(kakao.fetchProfile("code", "https://app/cb")).thenReturn(KakaoProfile(1001L, "민수"))
        `when`(userRepository.findByKakaoId(1001L)).thenReturn(UserEntity(id = 7L, username = "민수", kakaoId = 1001L))

        val result = service.loginWithKakao("code", "https://app/cb")

        assertEquals(7L, result.user.id)
        verify(userRepository, never()).save(UserEntity(username = "민수", kakaoId = 1001L))
    }

    @Test
    fun `카카오에서 닉네임을 바꿨으면 따라 바꾼다`() {
        `when`(kakao.fetchProfile("code", "https://app/cb")).thenReturn(KakaoProfile(1001L, "새이름"))
        val before = UserEntity(id = 7L, username = "민수", kakaoId = 1001L)
        `when`(userRepository.findByKakaoId(1001L)).thenReturn(before)
        `when`(userRepository.save(before.copy(username = "새이름"))).thenReturn(before.copy(username = "새이름"))

        val result = service.loginWithKakao("code", "https://app/cb")

        assertEquals("새이름", result.user.nickname)
    }

    @Test
    fun `닉네임 동의를 하지 않았으면 기본 이름을 쓴다`() {
        `when`(kakao.fetchProfile("code", "https://app/cb")).thenReturn(KakaoProfile(1001L, null))
        `when`(userRepository.findByKakaoId(1001L)).thenReturn(null)
        `when`(userRepository.save(UserEntity(username = "독자", kakaoId = 1001L)))
            .thenReturn(UserEntity(id = 8L, username = "독자", kakaoId = 1001L))

        assertEquals("독자", service.loginWithKakao("code", "https://app/cb").user.nickname)
    }

    @Test
    fun `인가 코드가 비어 있으면 카카오를 부르지 않는다`() {
        assertThrows<IllegalArgumentException> { service.loginWithKakao(" ", "https://app/cb") }

        verify(kakao, never()).fetchProfile(" ", "https://app/cb")
    }

    @Test
    fun `올바른 Bearer 토큰이면 사용자 ID 를 돌려준다`() {
        `when`(userRepository.existsById(7L)).thenReturn(true)

        assertEquals(7L, service.userIdOrNull("Bearer ${jwt.issue(7L)}"))
    }

    @Test
    fun `헤더가 없거나 형식이 틀리거나 토큰이 깨졌으면 null 이다`() {
        assertNull(service.userIdOrNull(null))
        assertNull(service.userIdOrNull(""))
        assertNull(service.userIdOrNull("Bearer "))
        assertNull(service.userIdOrNull("Bearer not-a-jwt"))
        assertNull(service.userIdOrNull(jwt.issue(7L)))
    }

    @Test
    fun `토큰이 유효해도 지워진 사용자면 null 이다`() {
        `when`(userRepository.existsById(7L)).thenReturn(false)

        assertNull(service.userIdOrNull("Bearer ${jwt.issue(7L)}"))
    }

    @Test
    fun `로그인이 필요한 곳에서 토큰이 없으면 401 예외를 던진다`() {
        assertThrows<UnauthorizedException> { service.requireUserId(null) }
    }
}
