package com.team4.easybook.domain.user

import com.fasterxml.jackson.databind.ObjectMapper
import com.team4.easybook.domain.book.domain.entity.BookEntity
import com.team4.easybook.domain.book.domain.repository.BookContentJpaRepository
import com.team4.easybook.domain.book.domain.repository.BookJpaRepository
import com.team4.easybook.domain.book.domain.repository.BookProgressJpaRepository
import com.team4.easybook.domain.user.domain.repository.UserJpaRepository
import com.team4.easybook.global.client.DifficultyConverterClient
import com.team4.easybook.global.client.KakaoOAuthClient
import com.team4.easybook.global.client.KakaoProfile
import com.team4.easybook.global.client.dto.ConvertDifficultyResponse
import com.team4.easybook.global.exception.UnauthorizedException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.test.annotation.DirtiesContext
import org.springframework.test.context.TestPropertySource
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * 카카오 로그인 → 토큰 → 내 정보 → 사용자별 진행 상황 → 로그인하지 않은 사용자의 AI 변환 제한까지
 * 실제 스프링 구성(메모리 DB)으로 이어서 확인한다. 카카오와 AI 서버만 가짜로 둔다.
 */
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(
    properties = [
        "auth.jwt-secret=integration-secret-integration-secret-12",
        "auth.require-login-for-conversion=true",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:easybook-auth-it;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
    ]
)
class AuthIntegrationTest {

    @Autowired private lateinit var mockMvc: MockMvc
    @Autowired private lateinit var objectMapper: ObjectMapper
    @Autowired private lateinit var bookRepository: BookJpaRepository
    @Autowired private lateinit var contentRepository: BookContentJpaRepository
    @Autowired private lateinit var progressRepository: BookProgressJpaRepository
    @Autowired private lateinit var userRepository: UserJpaRepository

    @MockitoBean private lateinit var kakao: KakaoOAuthClient
    @MockitoBean private lateinit var converterClient: DifficultyConverterClient

    private var bookId = 0L

    @BeforeEach
    fun setUp() {
        progressRepository.deleteAll()
        contentRepository.deleteAll()
        bookRepository.deleteAll()
        userRepository.deleteAll()
        bookId = bookRepository.save(BookEntity(title = "날개", author = "이상", totalPages = 3, imageUrl = "x")).id!!
        val body = objectMapper.writeValueAsString(mapOf("bookId" to bookId, "page" to 1, "content" to "페이지1 원문"))
        mockMvc.perform(post("/books/contents").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk)
    }

    private fun loginAs(kakaoId: Long, nickname: String): String {
        `when`(kakao.fetchProfile("code-$kakaoId", "https://app/cb")).thenReturn(KakaoProfile(kakaoId, nickname))
        val body = objectMapper.writeValueAsString(mapOf("code" to "code-$kakaoId", "redirectUri" to "https://app/cb"))
        val response = mockMvc.perform(post("/auth/kakao").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.user.nickname").value(nickname))
            .andReturn().response.contentAsString
        return "Bearer " + objectMapper.readTree(response).path("accessToken").asText()
    }

    private fun updateProgress(authorization: String, page: Int, level: Int) {
        val body = objectMapper.writeValueAsString(mapOf("bookId" to bookId, "page" to page, "readingLevel" to level))
        mockMvc.perform(
            put("/books/$bookId/progress")
                .header("Authorization", authorization)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
        ).andExpect(status().isOk)
    }

    private fun detail(authorization: String?) =
        mockMvc.perform(
            get("/books/$bookId").also { request -> authorization?.let { request.header("Authorization", it) } }
        )

    @Test
    fun `로그인하면 내 정보를 볼 수 있고 토큰이 없으면 401 이다`() {
        val token = loginAs(1001L, "민수")

        mockMvc.perform(get("/auth/me").header("Authorization", token))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.nickname").value("민수"))
        mockMvc.perform(get("/auth/me")).andExpect(status().isUnauthorized)
        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer garbage")).andExpect(status().isUnauthorized)
    }

    private fun putReadingLevel(authorization: String?, level: Int) =
        mockMvc.perform(
            put("/auth/me/reading-level")
                .also { request -> authorization?.let { request.header("Authorization", it) } }
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("readingLevel" to level)))
        )

    @Test
    fun `내 읽기 난이도를 저장하면 내 정보와 다시 로그인한 응답에 나오고 사용자마다 따로다`() {
        val minsu = loginAs(1001L, "민수")
        val yuna = loginAs(1002L, "유나")

        mockMvc.perform(get("/auth/me").header("Authorization", minsu)).andExpect(jsonPath("$.readingLevel").isEmpty)

        putReadingLevel(minsu, 2).andExpect(status().isOk).andExpect(jsonPath("$.readingLevel").value(2))
        putReadingLevel(minsu, 3).andExpect(status().isOk)

        mockMvc.perform(get("/auth/me").header("Authorization", minsu)).andExpect(jsonPath("$.readingLevel").value(3))
        mockMvc.perform(get("/auth/me").header("Authorization", yuna)).andExpect(jsonPath("$.readingLevel").isEmpty)

        // 다시 로그인해도 닉네임 갱신이 난이도를 지우지 않는다
        loginAs(1001L, "민수")
        mockMvc.perform(get("/auth/me").header("Authorization", minsu)).andExpect(jsonPath("$.readingLevel").value(3))
    }

    @Test
    fun `읽기 난이도는 1에서 5 사이만 저장되고 로그인하지 않으면 401 이다`() {
        val token = loginAs(1001L, "민수")

        putReadingLevel(token, 0).andExpect(status().isBadRequest)
        putReadingLevel(token, 6).andExpect(status().isBadRequest)
        putReadingLevel(null, 3).andExpect(status().isUnauthorized)
        putReadingLevel("Bearer garbage", 3).andExpect(status().isUnauthorized)

        mockMvc.perform(get("/auth/me").header("Authorization", token)).andExpect(jsonPath("$.readingLevel").isEmpty)
    }

    @Test
    fun `같은 카카오 계정으로 다시 로그인하면 같은 사용자다`() {
        loginAs(1001L, "민수")
        loginAs(1001L, "민수")

        assertEquals(1, userRepository.count())
    }

    @Test
    fun `카카오 인증에 실패하면 401 이다`() {
        `when`(kakao.fetchProfile("bad", "https://app/cb")).thenThrow(UnauthorizedException("카카오 로그인에 실패했습니다."))
        val body = objectMapper.writeValueAsString(mapOf("code" to "bad", "redirectUri" to "https://app/cb"))

        mockMvc.perform(post("/auth/kakao").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isUnauthorized)
    }

    @Test
    fun `진행 상황은 로그인해야 저장되고 사용자마다 따로 보인다`() {
        val minsu = loginAs(1001L, "민수")
        val yuna = loginAs(1002L, "유나")

        val body = objectMapper.writeValueAsString(mapOf("bookId" to bookId, "page" to 2, "readingLevel" to 3))
        mockMvc.perform(put("/books/$bookId/progress").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isUnauthorized)

        updateProgress(minsu, page = 2, level = 3)
        updateProgress(minsu, page = 3, level = 4)

        detail(minsu).andExpect(jsonPath("$.currentPage").value(3)).andExpect(jsonPath("$.currentReadingLevel").value(4))
        detail(yuna).andExpect(jsonPath("$.currentPage").isEmpty)
        detail(null).andExpect(status().isOk).andExpect(jsonPath("$.currentPage").isEmpty)
        assertEquals(1, progressRepository.count())
    }

    @Test
    fun `읽은 기록은 로그인해야 보이고 사용자마다 따로 쌓인다`() {
        val minsu = loginAs(1001L, "민수")
        val yuna = loginAs(1002L, "유나")

        mockMvc.perform(get("/books/reading-history")).andExpect(status().isUnauthorized)

        updateProgress(minsu, page = 1, level = 3)
        updateProgress(minsu, page = 3, level = 3)
        updateProgress(minsu, page = 2, level = 3)

        mockMvc.perform(get("/books/reading-history").header("Authorization", minsu))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].bookId").value(bookId))
            .andExpect(jsonPath("$[0].lastPage").value(3))
            .andExpect(jsonPath("$[0].finishedAt").isEmpty)
            .andExpect(jsonPath("$[0].startedAt").isNotEmpty)
        mockMvc.perform(get("/books/reading-history").header("Authorization", yuna))
            .andExpect(jsonPath("$.length()").value(0))
    }

    @Test
    fun `마지막 쪽까지 읽었다고 알리면 다 읽은 날이 남는다`() {
        val token = loginAs(1001L, "민수")
        val body = objectMapper.writeValueAsString(
            mapOf("bookId" to bookId, "page" to 3, "readingLevel" to 5, "finished" to true)
        )

        mockMvc.perform(
            put("/books/$bookId/progress").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(body)
        ).andExpect(status().isOk)

        mockMvc.perform(get("/books/reading-history").header("Authorization", token))
            .andExpect(jsonPath("$[0].lastPage").value(3))
            .andExpect(jsonPath("$[0].finishedAt").isNotEmpty)
    }

    @Test
    fun `브라우저에 남은 기록을 가져오면 서버 기록에 합쳐진다`() {
        val token = loginAs(1001L, "민수")
        val body = objectMapper.writeValueAsString(
            mapOf(
                "records" to listOf(
                    mapOf("bookId" to bookId, "startedAt" to "2026-12-01T01:00:00Z", "finishedAt" to "2026-12-02T01:00:00Z", "lastPage" to 3),
                    mapOf("bookId" to 9999, "startedAt" to "2026-12-01T01:00:00Z"),
                )
            )
        )

        mockMvc.perform(post("/books/reading-history/import").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isUnauthorized)
        mockMvc.perform(
            post("/books/reading-history/import").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(body)
        ).andExpect(status().isOk)

        mockMvc.perform(get("/books/reading-history").header("Authorization", token))
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].startedAt").value("2026-12-01T01:00:00Z"))
            .andExpect(jsonPath("$[0].finishedAt").value("2026-12-02T01:00:00Z"))
            .andExpect(jsonPath("$[0].lastPage").value(3))
    }

    @Test
    fun `로그인하지 않으면 새 변환 대신 원문을 받고 AI 를 부르지 않는다`() {
        mockMvc.perform(get("/books/$bookId/contents").param("page", "1").param("readingLevel", "2"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.content").value("페이지1 원문"))
            .andExpect(jsonPath("$.readingLevel").value(5))
            .andExpect(jsonPath("$.requestedLevel").value(2))
            .andExpect(jsonPath("$.fallbackReason").value("LOGIN_REQUIRED"))

        verify(converterClient, never()).convertDifficulty(anyInt(), anyString())
    }

    @Test
    fun `로그인하면 새로 변환하고 그 변환본은 로그인 없이도 읽힌다`() {
        `when`(converterClient.convertDifficulty(2, "페이지1 원문"))
            .thenReturn(ConvertDifficultyResponse(convertedText = "쉬운 페이지1", levelName = "레벨", originalText = "", targetLevel = 2))
        val token = loginAs(1001L, "민수")

        mockMvc.perform(get("/books/$bookId/contents").param("page", "1").param("readingLevel", "2").header("Authorization", token))
            .andExpect(jsonPath("$.content").value("쉬운 페이지1"))
            .andExpect(jsonPath("$.fallbackReason").isEmpty)
        mockMvc.perform(get("/books/$bookId/contents").param("page", "1").param("readingLevel", "2"))
            .andExpect(jsonPath("$.content").value("쉬운 페이지1"))
            .andExpect(jsonPath("$.fallbackReason").isEmpty)
    }
}
