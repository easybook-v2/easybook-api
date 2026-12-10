package com.team4.easybook.global.auth

import io.jsonwebtoken.JwtException
import io.jsonwebtoken.Jwts
import io.jsonwebtoken.security.Keys
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.util.Date
import javax.crypto.SecretKey

private const val MIN_SECRET_LENGTH = 32

/**
 * 우리 서비스의 로그인 토큰(JWT, HS256)을 만들고 읽는다.
 * 비밀키(JWT_SECRET)는 토큰을 쓰는 순간 확인한다. 설정이 없어도 로그인과 무관한 기능은 그대로 뜬다.
 */
@Component
class JwtProvider(
    @Value("\${auth.jwt-secret:}") private val secret: String,
    @Value("\${auth.jwt-ttl-days:30}") private val ttlDays: Long,
    private val clock: Clock,
) {
    // 설정 오류는 IllegalStateException(서버 오류)로 알린다. 잘못된 토큰(비로그인 취급)이나 잘못된 요청(400)과 섞이지 않게 한다.
    private val key: SecretKey by lazy {
        check(secret.length >= MIN_SECRET_LENGTH) {
            "JWT_SECRET 은 ${MIN_SECRET_LENGTH}자 이상으로 설정해야 합니다."
        }
        Keys.hmacShaKeyFor(secret.toByteArray())
    }

    fun issue(userId: Long): String {
        val now = clock.instant()
        return Jwts.builder()
            .subject(userId.toString())
            .issuedAt(Date.from(now))
            .expiration(Date.from(now.plus(Duration.ofDays(ttlDays))))
            .signWith(key)
            .compact()
    }

    /** 서명이 맞고 만료되지 않은 토큰이면 사용자 ID, 아니면 null. */
    fun parseUserId(token: String): Long? {
        // 키 설정이 틀렸으면 여기서 바로 실패시킨다. 아래 try 안에 두면 모든 토큰이 조용히 "잘못된 토큰"이 된다.
        val verificationKey = key
        return try {
            Jwts.parser()
                .verifyWith(verificationKey)
                .clock { Date.from(clock.instant()) }
                .build()
                .parseSignedClaims(token)
                .payload
                .subject
                ?.toLongOrNull()
        } catch (e: JwtException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }
}
