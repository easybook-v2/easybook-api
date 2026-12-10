package com.team4.easybook.global.exception

class UnauthorizedException(message: String = "로그인이 필요합니다.") : RuntimeException(message)
