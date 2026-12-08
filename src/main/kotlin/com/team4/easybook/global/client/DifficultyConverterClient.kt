package com.team4.easybook.global.client

import com.team4.easybook.global.client.dto.ConvertDifficultyRequest
import com.team4.easybook.global.client.dto.ConvertDifficultyResponse
import com.team4.easybook.global.exception.ExternalApiException
import org.springframework.stereotype.Component
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.WebClientResponseException
import reactor.core.publisher.Mono

@Component
class DifficultyConverterClient(
    private val webClient: WebClient
) {
    fun convertDifficulty(targetLevel: Int, text: String): ConvertDifficultyResponse? {
        return try {
            webClient.post()
                .uri("/convert")
                .bodyValue(
                    mapOf(
                        "target_level" to targetLevel,
                        "text" to text
                    )
                )
                .retrieve()
                .bodyToMono(Map::class.java)
                .map { response ->
                    ConvertDifficultyResponse(
                        convertedText = response["converted_text"] as String,
                        levelName = response["level_name"] as String,
                        originalText = response["original_text"] as String,
                        targetLevel = (response["target_level"] as Number).toInt()
                    )
                }
                .block()
        } catch (e: Exception) {
            println("Error converting difficulty for level $targetLevel: ${e.message}")
            null
        }
    }

    /** AI 서버의 /evaluate-words 로 어휘 평가 요청을 그대로 전달한다. */
    fun evaluateWords(request: Map<String, Any>): Map<*, *> {
        return try {
            webClient.post()
                .uri("/evaluate-words")
                .bodyValue(request)
                .retrieve()
                .bodyToMono(Map::class.java)
                .block() ?: throw ExternalApiException("AI 서버에서 빈 응답을 받았습니다.")
        } catch (e: WebClientResponseException) {
            if (e.statusCode.is4xxClientError) {
                throw IllegalArgumentException("어휘 평가 요청이 올바르지 않습니다. (단어 9개가 필요합니다)")
            }
            throw ExternalApiException("AI 서버 오류: ${e.statusCode}")
        } catch (e: ExternalApiException) {
            throw e
        } catch (e: Exception) {
            throw ExternalApiException("AI 서버에 연결할 수 없습니다.")
        }
    }
}
