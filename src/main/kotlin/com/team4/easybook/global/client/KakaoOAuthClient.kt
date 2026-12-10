package com.team4.easybook.global.client

import com.team4.easybook.global.exception.ExternalApiException
import com.team4.easybook.global.exception.UnauthorizedException
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import org.springframework.util.LinkedMultiValueMap
import org.springframework.web.reactive.function.BodyInserters
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.WebClientResponseException
import java.time.Duration

/** 카카오가 알려 준 사용자. id 는 카카오 회원번호, nickname 은 동의하지 않았으면 null. */
data class KakaoProfile(val id: Long, val nickname: String?)

private val KAKAO_TIMEOUT: Duration = Duration.ofSeconds(10)
private val log = LoggerFactory.getLogger(KakaoOAuthClient::class.java)

@Component
class KakaoOAuthClient(
    @Value("\${kakao.client-id:}") private val clientId: String,
    @Value("\${kakao.client-secret:}") private val clientSecret: String,
) {
    private val http = WebClient.builder().build()

    /**
     * 카카오 로그인 후 받은 인가 코드를 카카오 토큰으로 바꾸고, 그 토큰으로 사용자 정보를 가져온다.
     * 코드가 잘못됐거나 만료됐으면 UnauthorizedException, 카카오 서버 문제면 ExternalApiException.
     */
    fun fetchProfile(code: String, redirectUri: String): KakaoProfile {
        check(clientId.isNotBlank()) { "KAKAO_CLIENT_ID 가 설정되지 않았습니다." }
        try {
            val accessToken = requestAccessToken(code, redirectUri)
            return requestProfile(accessToken)
        } catch (e: WebClientResponseException) {
            if (e.statusCode.is4xxClientError) {
                log.warn("카카오 인증 거절 (status={})", e.statusCode.value())
                throw UnauthorizedException("카카오 로그인에 실패했습니다. 다시 시도해 주세요.")
            }
            log.warn("카카오 서버 오류 (status={})", e.statusCode.value())
            throw ExternalApiException("카카오 서버와 통신하지 못했습니다.")
        } catch (e: ExternalApiException) {
            throw e
        } catch (e: Exception) {
            log.warn("카카오 호출 실패: {}", e.javaClass.simpleName)
            throw ExternalApiException("카카오 서버와 통신하지 못했습니다.")
        }
    }

    private fun requestAccessToken(code: String, redirectUri: String): String {
        val form = LinkedMultiValueMap<String, String>().apply {
            add("grant_type", "authorization_code")
            add("client_id", clientId)
            add("redirect_uri", redirectUri)
            add("code", code)
            if (clientSecret.isNotBlank()) add("client_secret", clientSecret)
        }
        val response = http.post()
            .uri("https://kauth.kakao.com/oauth/token")
            .body(BodyInserters.fromFormData(form))
            .retrieve()
            .bodyToMono(Map::class.java)
            .block(KAKAO_TIMEOUT)
        return response?.get("access_token") as? String
            ?: throw ExternalApiException("카카오 토큰 응답이 올바르지 않습니다.")
    }

    private fun requestProfile(accessToken: String): KakaoProfile {
        val response = http.get()
            .uri("https://kapi.kakao.com/v2/user/me")
            .headers { it.setBearerAuth(accessToken) }
            .retrieve()
            .bodyToMono(Map::class.java)
            .block(KAKAO_TIMEOUT)
        val id = (response?.get("id") as? Number)?.toLong()
            ?: throw ExternalApiException("카카오 사용자 응답이 올바르지 않습니다.")
        val properties = response["properties"] as? Map<*, *>
        return KakaoProfile(id = id, nickname = properties?.get("nickname") as? String)
    }
}
