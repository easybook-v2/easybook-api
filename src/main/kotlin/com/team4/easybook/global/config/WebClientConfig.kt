package com.team4.easybook.global.config

import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.web.reactive.function.client.WebClient

@Configuration
class WebClientConfig(
    @Value("\${ai.base-url}") private val aiBaseUrl: String
) {

    @Bean
    fun webClient(): WebClient {
        return WebClient.builder()
            .baseUrl(aiBaseUrl)
            .build()
    }
}
