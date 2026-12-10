package com.team4.easybook.domain.user.application.service

import com.team4.easybook.domain.book.domain.ReadingLevel
import com.team4.easybook.domain.user.client.dto.LoginResponse
import com.team4.easybook.domain.user.client.dto.UserResponse
import com.team4.easybook.domain.user.domain.entity.UserEntity
import com.team4.easybook.domain.user.domain.repository.UserJpaRepository
import com.team4.easybook.global.auth.JwtProvider
import com.team4.easybook.global.client.KakaoOAuthClient
import com.team4.easybook.global.exception.UnauthorizedException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service

private const val BEARER_PREFIX = "Bearer "
private const val DEFAULT_NICKNAME = "독자"

/**
 * 카카오 로그인과 우리 서비스 토큰 확인을 맡는다.
 * 카카오 서버를 부르는 동안 DB 트랜잭션을 잡고 있지 않도록, 이 클래스는 트랜잭션으로 묶지 않는다.
 */
@Service
class AuthService(
    private val userRepository: UserJpaRepository,
    private val kakaoOAuthClient: KakaoOAuthClient,
    private val jwtProvider: JwtProvider,
) {
    /** 인가 코드로 카카오 사용자를 확인하고, 처음이면 가입시킨 뒤 우리 토큰을 발급한다. */
    fun loginWithKakao(code: String, redirectUri: String): LoginResponse {
        require(code.isNotBlank() && redirectUri.isNotBlank()) { "code 와 redirectUri 는 비어 있을 수 없습니다." }

        val profile = kakaoOAuthClient.fetchProfile(code, redirectUri)
        val nickname = profile.nickname?.takeIf { it.isNotBlank() } ?: DEFAULT_NICKNAME

        val user = userRepository.findByKakaoId(profile.id)
            ?.let { existing ->
                if (existing.username == nickname) existing else userRepository.save(existing.copy(username = nickname))
            }
            ?: createUser(profile.id, nickname)

        return LoginResponse(
            accessToken = jwtProvider.issue(user.id!!),
            user = user.toResponse(),
        )
    }

    /** Authorization 헤더의 토큰이 올바르면 사용자 ID, 없거나 잘못됐으면 null. */
    fun userIdOrNull(authorization: String?): Long? {
        val token = authorization?.takeIf { it.startsWith(BEARER_PREFIX) }?.removePrefix(BEARER_PREFIX)?.trim()
        if (token.isNullOrEmpty()) return null
        val userId = jwtProvider.parseUserId(token) ?: return null
        // 토큰은 유효해도 사용자가 지워졌을 수 있다.
        return userId.takeIf { userRepository.existsById(it) }
    }

    fun requireUserId(authorization: String?): Long =
        userIdOrNull(authorization) ?: throw UnauthorizedException()

    fun getUser(userId: Long): UserResponse =
        (userRepository.findByIdOrNull(userId) ?: throw UnauthorizedException()).toResponse()

    /** 내 읽기 난이도를 저장한다. 범위(1~5) 밖이면 IllegalArgumentException(400). */
    fun updateReadingLevel(userId: Long, readingLevel: Int): UserResponse {
        require(readingLevel in ReadingLevel.MIN..ReadingLevel.ORIGINAL) {
            "읽기 난이도는 ${ReadingLevel.MIN}~${ReadingLevel.ORIGINAL} 사이여야 합니다."
        }
        val user = userRepository.findByIdOrNull(userId) ?: throw UnauthorizedException()
        val saved = if (user.readingLevel == readingLevel) user else userRepository.save(user.copy(readingLevel = readingLevel))
        return saved.toResponse()
    }

    // 같은 사람이 동시에 처음 로그인하면 unique 제약에 걸릴 수 있어, 그때는 먼저 만들어진 사용자를 쓴다.
    private fun createUser(kakaoId: Long, nickname: String): UserEntity =
        try {
            userRepository.save(UserEntity(username = nickname, kakaoId = kakaoId))
        } catch (e: DataIntegrityViolationException) {
            userRepository.findByKakaoId(kakaoId) ?: throw e
        }

    private fun UserEntity.toResponse() = UserResponse(id = id!!, nickname = username, readingLevel = readingLevel)
}
