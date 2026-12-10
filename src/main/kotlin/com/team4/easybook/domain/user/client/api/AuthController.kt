package com.team4.easybook.domain.user.client.api

import com.team4.easybook.domain.user.application.service.AuthService
import com.team4.easybook.domain.user.client.dto.KakaoLoginRequest
import com.team4.easybook.domain.user.client.dto.LoginResponse
import com.team4.easybook.domain.user.client.dto.UpdateReadingLevelRequest
import com.team4.easybook.domain.user.client.dto.UserResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Auth", description = "로그인 API")
@RestController
@RequestMapping("/auth")
class AuthController(
    private val authService: AuthService,
) {
    @Operation(
        summary = "카카오 로그인",
        description = "카카오 로그인 뒤 받은 인가 코드로 로그인(처음이면 가입)하고 토큰을 발급합니다.",
    )
    @PostMapping("/kakao")
    fun loginWithKakao(@RequestBody request: KakaoLoginRequest): ResponseEntity<LoginResponse> =
        ResponseEntity.ok(authService.loginWithKakao(request.code, request.redirectUri))

    @Operation(summary = "내 정보", description = "토큰의 사용자 정보를 돌려줍니다. 토큰이 없거나 올바르지 않으면 401 입니다.")
    @GetMapping("/me")
    fun me(@RequestHeader("Authorization", required = false) authorization: String?): ResponseEntity<UserResponse> =
        ResponseEntity.ok(authService.getUser(authService.requireUserId(authorization)))

    @Operation(
        summary = "내 읽기 난이도 저장",
        description = "레벨 테스트로 정한 내 읽기 난이도(1~5)를 저장합니다. 범위 밖이면 400, 토큰이 올바르지 않으면 401 입니다.",
    )
    @PutMapping("/me/reading-level")
    fun updateReadingLevel(
        @RequestHeader("Authorization", required = false) authorization: String?,
        @RequestBody request: UpdateReadingLevelRequest,
    ): ResponseEntity<UserResponse> =
        ResponseEntity.ok(authService.updateReadingLevel(authService.requireUserId(authorization), request.readingLevel))
}
