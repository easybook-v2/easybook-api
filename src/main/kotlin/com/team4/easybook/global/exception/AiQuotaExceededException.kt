package com.team4.easybook.global.exception

/** AI 서버(Gemini)가 호출 한도 초과(429)로 변환을 거절했을 때. 일반 장애와 구분해서 원문으로 대체하는 데 쓴다. */
class AiQuotaExceededException(message: String = "AI 변환 한도를 초과했습니다.") : RuntimeException(message)
