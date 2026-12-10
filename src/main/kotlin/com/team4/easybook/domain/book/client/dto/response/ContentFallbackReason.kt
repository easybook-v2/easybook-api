package com.team4.easybook.domain.book.client.dto.response

/** 요청한 난이도 대신 원문(레벨 5)을 내려준 이유. 정상적으로 변환본을 준 경우에는 응답에 담지 않는다(null). */
enum class ContentFallbackReason {
    /** 서버가 정한 하루 AI 변환 한도를 모두 사용했다. */
    DAILY_LIMIT,

    /** AI 서버가 호출 한도(429)로 거절해서 잠시 변환을 쉬는 중이다. */
    RATE_LIMITED,

    /** AI 서버 오류나 시간 초과로 변환하지 못했다. */
    AI_UNAVAILABLE,

    /** 로그인하지 않아서 새 변환을 하지 않았다. 이미 만들어 둔 변환본이 있으면 로그인 없이도 준다. */
    LOGIN_REQUIRED,
}
