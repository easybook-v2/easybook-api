package com.team4.easybook.domain.book

import com.fasterxml.jackson.databind.ObjectMapper
import com.team4.easybook.domain.book.domain.entity.BookEntity
import com.team4.easybook.domain.book.domain.repository.BookContentJpaRepository
import com.team4.easybook.domain.book.domain.repository.BookJpaRepository
import com.team4.easybook.global.client.DifficultyConverterClient
import com.team4.easybook.global.client.dto.ConvertDifficultyResponse
import com.team4.easybook.global.exception.AiQuotaExceededException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.never
import org.mockito.Mockito.times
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
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * 등록 → 읽기 → 변환 저장 → 한도 소진 → 원문 대체까지 실제 스프링 구성(메모리 DB)으로 이어서 확인한다.
 * AI 서버만 가짜로 둔다. 하루 한도는 1로 낮춘다.
 */
// 하루 사용량(DB)과 429 쉬는 시간(서비스 메모리)이 테스트끼리 섞이지 않게 테스트마다 컨텍스트를 새로 만든다.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(
    properties = [
        "ai.daily-limit=1",
        "ai.quota-cooldown-seconds=300",
        "ai.failure-cooldown-seconds=0",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:easybook-it;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
    ]
)
class OnDemandConversionIntegrationTest {

    @Autowired private lateinit var mockMvc: MockMvc
    @Autowired private lateinit var bookRepository: BookJpaRepository
    @Autowired private lateinit var contentRepository: BookContentJpaRepository
    @Autowired private lateinit var objectMapper: ObjectMapper

    @MockitoBean private lateinit var converterClient: DifficultyConverterClient

    private var bookId = 0L

    private fun converted(text: String) =
        ConvertDifficultyResponse(convertedText = text, levelName = "레벨", originalText = "", targetLevel = 2)

    private fun registerPage(page: Int, content: String) {
        val body = objectMapper.writeValueAsString(mapOf("bookId" to bookId, "page" to page, "content" to content))
        mockMvc.perform(post("/books/contents").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk)
    }

    private fun read(page: Int, level: Int) =
        mockMvc.perform(get("/books/$bookId/contents").param("page", "$page").param("readingLevel", "$level"))

    @BeforeEach
    fun setUp() {
        contentRepository.deleteAll()
        bookRepository.deleteAll()
        bookId = bookRepository.save(BookEntity(title = "날개", author = "이상", totalPages = 3, imageUrl = "x")).id!!
        registerPage(1, "페이지1 원문")
        registerPage(2, "페이지2 원문")
        registerPage(3, "페이지3 원문")
    }

    @Test
    fun `등록은 원문만 저장하고 AI를 부르지 않는다`() {
        assertEquals(3, contentRepository.findByBookId(bookId).size)
        verify(converterClient, never()).convertDifficulty(anyInt(), anyString())
    }

    @Test
    fun `원문은 바로 읽힌다`() {
        read(1, 5).andExpect(status().isOk)
            .andExpect(jsonPath("$.content").value("페이지1 원문"))
            .andExpect(jsonPath("$.readingLevel").value(5))
            .andExpect(jsonPath("$.requestedLevel").value(5))
            .andExpect(jsonPath("$.fallbackReason").isEmpty)
    }

    @Test
    fun `처음 읽을 때 변환해서 저장하고 다시 읽을 때는 변환하지 않는다`() {
        `when`(converterClient.convertDifficulty(2, "페이지1 원문")).thenReturn(converted("쉬운 페이지1"))

        read(1, 2).andExpect(status().isOk)
            .andExpect(jsonPath("$.content").value("쉬운 페이지1"))
            .andExpect(jsonPath("$.readingLevel").value(2))
            .andExpect(jsonPath("$.requestedLevel").value(2))
            .andExpect(jsonPath("$.fallbackReason").isEmpty)
        read(1, 2).andExpect(status().isOk).andExpect(jsonPath("$.content").value("쉬운 페이지1"))

        verify(converterClient, times(1)).convertDifficulty(2, "페이지1 원문")
    }

    @Test
    fun `하루 한도를 모두 사용하면 변환 안 된 페이지는 원문과 이유를 받고 이미 변환된 페이지는 계속 읽힌다`() {
        `when`(converterClient.convertDifficulty(2, "페이지1 원문")).thenReturn(converted("쉬운 페이지1"))
        read(1, 2).andExpect(jsonPath("$.content").value("쉬운 페이지1")) // 한도 1 사용

        read(2, 2).andExpect(status().isOk)
            .andExpect(jsonPath("$.content").value("페이지2 원문"))
            .andExpect(jsonPath("$.readingLevel").value(5))
            .andExpect(jsonPath("$.requestedLevel").value(2))
            .andExpect(jsonPath("$.fallbackReason").value("DAILY_LIMIT"))
        read(1, 2).andExpect(jsonPath("$.content").value("쉬운 페이지1")) // 캐시는 무료

        verify(converterClient, never()).convertDifficulty(2, "페이지2 원문")
    }

    @Test
    fun `AI 서버가 실패하면 한도를 돌려주고 원문으로 대체하며 다음에 다시 시도할 수 있다`() {
        `when`(converterClient.convertDifficulty(2, "페이지1 원문")).thenReturn(null, converted("쉬운 페이지1"))

        read(1, 2).andExpect(status().isOk)
            .andExpect(jsonPath("$.content").value("페이지1 원문"))
            .andExpect(jsonPath("$.fallbackReason").value("AI_UNAVAILABLE"))
        read(1, 2).andExpect(jsonPath("$.content").value("쉬운 페이지1")) // 한도를 돌려받았으니 재시도 성공
    }

    @Test
    fun `AI 서버가 429로 거절하면 원문으로 대체하고 쉬는 동안 AI를 다시 부르지 않는다`() {
        `when`(converterClient.convertDifficulty(2, "페이지1 원문")).thenThrow(AiQuotaExceededException())

        read(1, 2).andExpect(status().isOk).andExpect(jsonPath("$.fallbackReason").value("RATE_LIMITED"))
        read(2, 3).andExpect(status().isOk).andExpect(jsonPath("$.fallbackReason").value("RATE_LIMITED"))

        verify(converterClient, times(1)).convertDifficulty(anyInt(), anyString())
    }

    @Test
    fun `없는 페이지와 범위 밖 난이도는 404다`() {
        read(9, 2).andExpect(status().isNotFound)
        read(1, 9).andExpect(status().isNotFound)
        read(9, 5).andExpect(status().isNotFound)
    }

    @Test
    fun `같은 페이지를 다시 등록하면 원문이 바뀌고 예전 변환본은 사라진다`() {
        `when`(converterClient.convertDifficulty(2, "페이지1 원문")).thenReturn(converted("쉬운 페이지1"))
        read(1, 2).andExpect(jsonPath("$.content").value("쉬운 페이지1"))

        registerPage(1, "고친 원문")

        assertEquals(1, contentRepository.findByBookId(bookId).count { it.page == 1 })
        read(1, 5).andExpect(jsonPath("$.content").value("고친 원문"))
    }
}
