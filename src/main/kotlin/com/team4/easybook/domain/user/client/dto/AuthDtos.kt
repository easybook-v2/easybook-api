package com.team4.easybook.domain.user.client.dto

import io.swagger.v3.oas.annotations.media.Schema

@Schema(description = "카카오 로그인 요청")
data class KakaoLoginRequest(
    @Schema(description = "카카오 로그인 뒤 돌려받은 인가 코드")
    val code: String,

    @Schema(description = "인가 코드를 받을 때 쓴 Redirect URI (카카오에 등록한 값과 같아야 한다)")
    val redirectUri: String,
)

@Schema(description = "로그인한 사용자")
data class UserResponse(
    @Schema(description = "사용자 ID", example = "1")
    val id: Long,

    @Schema(description = "닉네임", example = "민수")
    val nickname: String,

    @Schema(description = "레벨 테스트로 정한 내 읽기 난이도 (1~5). 아직 정하지 않았으면 null", example = "3", nullable = true)
    val readingLevel: Int?,
)

@Schema(description = "내 읽기 난이도 저장 요청")
data class UpdateReadingLevelRequest(
    @Schema(description = "읽기 난이도 (1~5)", example = "3")
    val readingLevel: Int,
)

@Schema(description = "로그인 결과")
data class LoginResponse(
    @Schema(description = "이후 요청의 Authorization: Bearer 헤더에 담을 토큰")
    val accessToken: String,
    val user: UserResponse,
)
