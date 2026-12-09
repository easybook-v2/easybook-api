package com.team4.easybook.global.client

import com.team4.easybook.global.client.dto.ConvertDifficultyRequest
import com.team4.easybook.global.client.dto.ConvertDifficultyResponse
import com.team4.easybook.global.exception.ExternalApiException
import org.springframework.stereotype.Component
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.WebClientResponseException
import reactor.core.publisher.Mono

/** AI 서버가 본문에서 뽑아 준 단어와 레벨(1~5). */
data class ExtractedWord(val word: String, val level: Int)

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

    /**
     * AI 서버의 /extract-words 로 책 본문에서 어휘 테스트용 단어(와 레벨)를 뽑는다.
     * 호출이 실패하면 ExternalApiException 을 던진다. 뽑힌 단어가 없으면 빈 목록.
     */
    fun extractWords(text: String, count: Int): List<ExtractedWord> {
        return try {
            val response = webClient.post()
                .uri("/extract-words")
                .bodyValue(mapOf("text" to text, "count" to count))
                .retrieve()
                .bodyToMono(Map::class.java)
                .block() ?: throw ExternalApiException("AI 서버에서 빈 응답을 받았습니다.")

            (response["words"] as? List<*>).orEmpty().mapNotNull { item ->
                val entry = item as? Map<*, *> ?: return@mapNotNull null
                val word = entry["word"] as? String ?: return@mapNotNull null
                val level = (entry["level"] as? Number)?.toInt() ?: return@mapNotNull null
                ExtractedWord(word, level)
            }
        } catch (e: ExternalApiException) {
            throw e
        } catch (e: WebClientResponseException) {
            throw ExternalApiException("AI 서버 오류: ${e.statusCode}")
        } catch (e: Exception) {
            throw ExternalApiException("AI 서버에 연결할 수 없습니다.")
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
