package com.team4.easybook.domain.book.application.service

import com.team4.easybook.domain.book.client.dto.request.UpdateProgressRequest
import com.team4.easybook.domain.book.domain.entity.BookEntity
import com.team4.easybook.domain.book.domain.entity.BookProgressEntity
import com.team4.easybook.domain.book.domain.repository.BookContentJpaRepository
import com.team4.easybook.domain.book.domain.repository.BookJpaRepository
import com.team4.easybook.domain.book.domain.repository.BookProgressJpaRepository
import com.team4.easybook.global.exception.BookNotFoundException
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.dao.DataIntegrityViolationException
import java.util.Optional

private const val USER_ID = 10L

class BookServiceProgressTest {

    private lateinit var bookRepository: BookJpaRepository
    private lateinit var progressRepository: BookProgressJpaRepository
    private lateinit var service: BookService

    private val book = BookEntity(id = 1L, title = "날개", author = "이상", totalPages = 8, imageUrl = "x")
    private val request = UpdateProgressRequest(bookId = 1L, page = 2, readingLevel = 3)
    private val created = BookProgressEntity(userId = USER_ID, bookId = 1L, page = 2, readingLevel = 3)

    @BeforeEach
    fun setUp() {
        bookRepository = mock(BookJpaRepository::class.java)
        progressRepository = mock(BookProgressJpaRepository::class.java)
        service = BookService(
            bookRepository,
            progressRepository,
            mock(BookContentJpaRepository::class.java),
            mock(ContentConversionService::class.java),
            requireLoginForConversion = false,
        )
        `when`(bookRepository.findById(1L)).thenReturn(Optional.of(book))
    }

    @Test
    fun `처음 저장하면 이 사용자의 진행 상황을 새로 만든다`() {
        `when`(progressRepository.findByUserIdAndBookId(USER_ID, 1L)).thenReturn(null)

        service.updateProgress(USER_ID, request)

        verify(progressRepository).save(created)
    }

    @Test
    fun `이미 있으면 쪽과 난이도를 덮어쓴다`() {
        val existing = BookProgressEntity(id = 5L, userId = USER_ID, bookId = 1L, page = 1, readingLevel = 2)
        `when`(progressRepository.findByUserIdAndBookId(USER_ID, 1L)).thenReturn(existing)

        service.updateProgress(USER_ID, request)

        verify(progressRepository).save(existing.copy(page = 2, readingLevel = 3))
    }

    @Test
    fun `동시에 처음 저장해서 제약에 걸리면 먼저 만들어진 진행 상황을 갱신한다`() {
        val winner = BookProgressEntity(id = 5L, userId = USER_ID, bookId = 1L, page = 1, readingLevel = 1)
        `when`(progressRepository.findByUserIdAndBookId(USER_ID, 1L)).thenReturn(null, winner)
        `when`(progressRepository.save(created)).thenThrow(DataIntegrityViolationException("duplicate"))

        service.updateProgress(USER_ID, request)

        verify(progressRepository).save(winner.copy(page = 2, readingLevel = 3))
    }

    @Test
    fun `난이도가 범위를 벗어나면 저장하지 않는다`() {
        assertThrows<IllegalArgumentException> { service.updateProgress(USER_ID, request.copy(readingLevel = 0)) }
        assertThrows<IllegalArgumentException> { service.updateProgress(USER_ID, request.copy(readingLevel = 6)) }

        verify(progressRepository, never()).save(created)
    }

    @Test
    fun `쪽이 책의 범위를 벗어나면 저장하지 않는다`() {
        assertThrows<IllegalArgumentException> { service.updateProgress(USER_ID, request.copy(page = 0)) }
        assertThrows<IllegalArgumentException> { service.updateProgress(USER_ID, request.copy(page = 9)) }
    }

    @Test
    fun `없는 책이면 찾을 수 없다`() {
        `when`(bookRepository.findById(99L)).thenReturn(Optional.empty())

        assertThrows<BookNotFoundException> { service.updateProgress(USER_ID, request.copy(bookId = 99L)) }
    }
}
