package com.team4.easybook.global.config

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Clock
import java.time.ZoneId

@Configuration
class ClockConfig {

    /** 하루 AI 사용량은 한국 시간 자정에 초기화되므로 KST 시계를 쓴다. 테스트에서는 고정 시계로 바꿔 끼운다. */
    @Bean
    fun clock(): Clock = Clock.system(ZoneId.of("Asia/Seoul"))
}
