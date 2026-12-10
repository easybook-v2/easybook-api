package com.team4.easybook.domain.book.application.service

import com.team4.easybook.domain.book.client.dto.request.RegisterBookContentRequest
import com.team4.easybook.domain.book.client.dto.response.ContentFallbackReason
import com.team4.easybook.domain.book.domain.entity.BookContentEntity
import com.team4.easybook.domain.book.domain.entity.BookEntity
import com.team4.easybook.domain.book.domain.repository.BookContentJpaRepository
import com.team4.easybook.domain.book.domain.repository.BookJpaRepository
import com.team4.easybook.domain.book.domain.repository.BookProgressJpaRepository
import com.team4.easybook.global.exception.BookContentNotFoundException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.util.Optional

private const val USER_ID = 10L

class BookServiceContentTest {

    private lateinit var bookRepository: BookJpaRepository
    private lateinit var contentRepository: BookContentJpaRepository
    private lateinit var conversion: ContentConversionService
    private lateinit var service: BookService

    private val book = BookEntity(id = 1L, title = "날개", author = "이상", totalPages = 8, imageUrl = "x")
    private val original = BookContentEntity(id = 5L, bookId = 1L, page = 2, readingLevel = 5, content = "원문")
    private val easy = BookContentEntity(id = 6L, bookId = 1L, page = 2, readingLevel = 2, content = "쉬운 글")

    @BeforeEach
    fun setUp() {
        bookRepository = mock(BookJpaRepository::class.java)
        contentRepository = mock(BookContentJpaRepository::class.java)
        conversion = mock(ContentConversionService::class.java)
        service = serviceWith(requireLoginForConversion = false)
        `when`(bookRepository.findById(1L)).thenReturn(Optional.of(book))
        `when`(contentRepository.findByBookIdAndPageAndReadingLevel(1L, 2, 5)).thenReturn(original)
    }

    private fun serviceWith(requireLoginForConversion: Boolean) = BookService(
        bookRepository,
        mock(BookProgressJpaRepository::class.java),
        contentRepository,
        conversion,
        requireLoginForConversion,
    )

    @Test
    fun `로그인이 필요하도록 설정하면 로그인하지 않은 사용자에게는 새로 변환하지 않고 원문을 준다`() {
        service = serviceWith(requireLoginForConversion = true)
        `when`(contentRepository.findByBookIdAndPageAndReadingLevel(1L, 2, 3)).thenReturn(null)

        val response = service.getBookContent(1L, 2, 3, userId = null)

        assertEquals("원문", response.content)
        assertEquals(5, response.readingLevel)
        assertEquals(3, response.requestedLevel)
        assertEquals(ContentFallbackReason.LOGIN_REQUIRED, response.fallbackReason)
        verify(conversion, never()).convert(original, 3)
    }

    @Test
    fun `로그인이 필요하도록 설정해도 이미 만들어 둔 변환본은 로그인 없이 준다`() {
        service = serviceWith(requireLoginForConversion = true)
        `when`(contentRepository.findByBookIdAndPageAndReadingLevel(1L, 2, 2)).thenReturn(easy)

        val response = service.getBookContent(1L, 2, 2, userId = null)

        assertEquals("쉬운 글", response.content)
        assertNull(response.fallbackReason)
    }

    @Test
    fun `로그인이 필요하도록 설정해도 로그인한 사용자는 새로 변환할 수 있다`() {
        service = serviceWith(requireLoginForConversion = true)
        `when`(contentRepository.findByBookIdAndPageAndReadingLevel(1L, 2, 3)).thenReturn(null)
        val made = BookContentEntity(id = 7L, bookId = 1L, page = 2, readingLevel = 3, content = "새로 만든 글")
        `when`(conversion.convert(original, 3)).thenReturn(ConversionOutcome.Converted(made))

        val response = service.getBookContent(1L, 2, 3, userId = USER_ID)

        assertEquals("새로 만든 글", response.content)
        assertNull(response.fallbackReason)
    }

    @Test
    fun `로그인이 필요하지 않게 설정하면 로그인하지 않아도 새로 변환한다`() {
        `when`(contentRepository.findByBookIdAndPageAndReadingLevel(1L, 2, 3)).thenReturn(null)
        val made = BookContentEntity(id = 7L, bookId = 1L, page = 2, readingLevel = 3, content = "새로 만든 글")
        `when`(conversion.convert(original, 3)).thenReturn(ConversionOutcome.Converted(made))

        val response = service.getBookContent(1L, 2, 3, userId = null)

        assertEquals("새로 만든 글", response.content)
    }

    @Test
    fun `원문을 요청하면 변환 없이 원문을 돌려준다`() {
        val response = service.getBookContent(1L, 2, 5, userId = null)

        assertEquals("원문", response.content)
        assertEquals(5, response.readingLevel)
        assertEquals(5, response.requestedLevel)
        assertNull(response.fallbackReason)
        verify(conversion, never()).convert(original, 5)
    }

    @Test
    fun `저장된 변환본이 있으면 변환하지 않고 돌려준다`() {
        `when`(contentRepository.findByBookIdAndPageAndReadingLevel(1L, 2, 2)).thenReturn(easy)

        val response = service.getBookContent(1L, 2, 2, userId = null)

        assertEquals("쉬운 글", response.content)
        assertEquals(2, response.readingLevel)
        assertEquals(2, response.requestedLevel)
        assertNull(response.fallbackReason)
        verify(conversion, never()).convert(original, 2)
    }

    @Test
    fun `변환본이 없으면 변환해서 돌려준다`() {
        `when`(contentRepository.findByBookIdAndPageAndReadingLevel(1L, 2, 3)).thenReturn(null)
        val made = BookContentEntity(id = 7L, bookId = 1L, page = 2, readingLevel = 3, content = "새로 만든 글")
        `when`(conversion.convert(original, 3)).thenReturn(ConversionOutcome.Converted(made))

        val response = service.getBookContent(1L, 2, 3, userId = null)

        assertEquals("새로 만든 글", response.content)
        assertEquals(3, response.readingLevel)
        assertNull(response.fallbackReason)
    }

    @Test
    fun `변환하지 못하면 원문을 내려주고 이유와 요청 난이도를 알려준다`() {
        `when`(contentRepository.findByBookIdAndPageAndReadingLevel(1L, 2, 1)).thenReturn(null)
        `when`(conversion.convert(original, 1))
            .thenReturn(ConversionOutcome.Fallback(ContentFallbackReason.DAILY_LIMIT))

        val response = service.getBookContent(1L, 2, 1, userId = null)

        assertEquals("원문", response.content)
        assertEquals(5, response.readingLevel)
        assertEquals(1, response.requestedLevel)
        assertEquals(ContentFallbackReason.DAILY_LIMIT, response.fallbackReason)
    }

    @Test
    fun `원문이 없는 페이지는 찾을 수 없다`() {
        `when`(contentRepository.findByBookIdAndPageAndReadingLevel(1L, 9, 5)).thenReturn(null)
        `when`(contentRepository.findByBookIdAndPageAndReadingLevel(1L, 9, 2)).thenReturn(null)

        assertThrows<BookContentNotFoundException> { service.getBookContent(1L, 9, 2, userId = null) }
    }

    @Test
    fun `범위를 벗어난 난이도는 변환하지 않고 찾을 수 없다고 한다`() {
        `when`(contentRepository.findByBookIdAndPageAndReadingLevel(1L, 2, 9)).thenReturn(null)

        assertThrows<BookContentNotFoundException> { service.getBookContent(1L, 2, 9, userId = null) }
        verify(conversion, never()).convert(original, 9)
    }

    @Test
    fun `처음 등록하면 원문만 저장하고 변환은 하지 않는다`() {
        `when`(contentRepository.findByBookIdAndPageAndReadingLevel(1L, 4, 5)).thenReturn(null)

        service.registerBookContent(RegisterBookContentRequest(bookId = 1L, page = 4, content = "새 원문"))

        verify(contentRepository).save(BookContentEntity(bookId = 1L, page = 4, readingLevel = 5, content = "새 원문"))
        verify(contentRepository, never()).deleteByBookIdAndPageAndReadingLevelNot(1L, 4, 5)
    }

    @Test
    fun `다시 등록하면 원문을 바꾸고 예전 변환본을 지운다`() {
        service.registerBookContent(RegisterBookContentRequest(bookId = 1L, page = 2, content = "고친 원문"))

        verify(contentRepository).save(original.copy(content = "고친 원문"))
        verify(contentRepository).deleteByBookIdAndPageAndReadingLevelNot(1L, 2, 5)
    }

    @Test
    fun `같은 원문을 다시 등록하면 아무것도 바꾸지 않아 변환본이 남는다`() {
        service.registerBookContent(RegisterBookContentRequest(bookId = 1L, page = 2, content = "원문"))

        verify(contentRepository, never()).save(any(BookContentEntity::class.java))
        verify(contentRepository, never()).deleteByBookIdAndPageAndReadingLevelNot(1L, 2, 5)
    }

    @Test
    fun `너무 긴 원문은 등록할 수 없다`() {
        assertThrows<IllegalArgumentException> {
            service.registerBookContent(RegisterBookContentRequest(bookId = 1L, page = 2, content = "가".repeat(20_001)))
        }

        verify(contentRepository, never()).save(any(BookContentEntity::class.java))
    }
}
