package com.team4.easybook.domain.book.application.service

import com.team4.easybook.domain.book.client.dto.request.ImportReadingHistoryRequest
import com.team4.easybook.domain.book.client.dto.request.ImportedReadingRecord
import com.team4.easybook.domain.book.client.dto.request.UpdateProgressRequest
import com.team4.easybook.domain.book.client.dto.response.ReadingHistoryResponse
import com.team4.easybook.domain.book.domain.entity.BookEntity
import com.team4.easybook.domain.book.domain.entity.BookProgressEntity
import com.team4.easybook.domain.book.domain.repository.BookJpaRepository
import com.team4.easybook.domain.book.domain.repository.BookProgressJpaRepository
import com.team4.easybook.global.exception.BookNotFoundException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.dao.DataIntegrityViolationException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Optional

private const val USER_ID = 10L

class ReadingHistoryServiceTest {

    private lateinit var bookRepository: BookJpaRepository
    private lateinit var progressRepository: BookProgressJpaRepository
    private lateinit var service: ReadingHistoryService

    private val now = Instant.parse("2026-12-10T01:00:00Z")
    private val earlier = Instant.parse("2026-12-01T01:00:00Z")
    private val book = BookEntity(id = 1L, title = "날개", author = "이상", totalPages = 8, imageUrl = "x")
    private val request = UpdateProgressRequest(bookId = 1L, page = 2, readingLevel = 3)

    @BeforeEach
    fun setUp() {
        bookRepository = mock(BookJpaRepository::class.java)
        progressRepository = mock(BookProgressJpaRepository::class.java)
        service = ReadingHistoryService(bookRepository, progressRepository, Clock.fixed(now, ZoneOffset.UTC))
        `when`(bookRepository.findById(1L)).thenReturn(Optional.of(book))
    }

    private fun progress(
        id: Long? = 5L,
        bookId: Long = 1L,
        page: Int = 1,
        readingLevel: Int = 2,
        startedAt: Instant? = earlier,
        finishedAt: Instant? = null,
        furthestPage: Int? = 1,
    ) = BookProgressEntity(
        id = id, userId = USER_ID, bookId = bookId, page = page, readingLevel = readingLevel,
        startedAt = startedAt, finishedAt = finishedAt, furthestPage = furthestPage,
    )

    // ---- 진행 상황 저장 ----

    @Test
    fun `처음 저장하면 시작한 시각과 가장 멀리 읽은 쪽까지 새로 만든다`() {
        `when`(progressRepository.findByUserIdAndBookId(USER_ID, 1L)).thenReturn(null)

        service.updateProgress(USER_ID, request)

        verify(progressRepository).save(
            progress(id = null, page = 2, readingLevel = 3, startedAt = now, furthestPage = 2)
        )
    }

    @Test
    fun `이미 있으면 쪽과 난이도를 덮어쓰고 처음 시작한 시각은 그대로 둔다`() {
        `when`(progressRepository.findByUserIdAndBookId(USER_ID, 1L)).thenReturn(progress())

        service.updateProgress(USER_ID, request)

        verify(progressRepository).save(progress(page = 2, readingLevel = 3, startedAt = earlier, furthestPage = 2))
    }

    @Test
    fun `앞쪽으로 돌아가도 가장 멀리 읽은 쪽은 줄어들지 않는다`() {
        `when`(progressRepository.findByUserIdAndBookId(USER_ID, 1L))
            .thenReturn(progress(page = 6, furthestPage = 6))

        service.updateProgress(USER_ID, request)

        verify(progressRepository).save(progress(page = 2, readingLevel = 3, furthestPage = 6))
    }

    @Test
    fun `기록 기능이 생기기 전에 만든 진행 상황은 지금을 시작 시각으로 채운다`() {
        `when`(progressRepository.findByUserIdAndBookId(USER_ID, 1L))
            .thenReturn(progress(page = 4, startedAt = null, furthestPage = null))

        service.updateProgress(USER_ID, request)

        verify(progressRepository).save(
            progress(page = 2, readingLevel = 3, startedAt = now, furthestPage = 4)
        )
    }

    @Test
    fun `마지막 쪽까지 읽었다고 알리면 다 읽은 시각을 남긴다`() {
        `when`(progressRepository.findByUserIdAndBookId(USER_ID, 1L)).thenReturn(progress())

        service.updateProgress(USER_ID, request.copy(page = 8, finished = true))

        verify(progressRepository).save(
            progress(page = 8, readingLevel = 3, finishedAt = now, furthestPage = 8)
        )
    }

    @Test
    fun `이미 다 읽은 책이면 처음 다 읽은 시각을 그대로 둔다`() {
        `when`(progressRepository.findByUserIdAndBookId(USER_ID, 1L))
            .thenReturn(progress(finishedAt = earlier, furthestPage = 8))

        service.updateProgress(USER_ID, request.copy(page = 8, finished = true))

        verify(progressRepository).save(
            progress(page = 8, readingLevel = 3, finishedAt = earlier, furthestPage = 8)
        )
    }

    @Test
    fun `동시에 처음 저장해서 제약에 걸리면 먼저 만들어진 진행 상황을 갱신한다`() {
        val created = progress(id = null, page = 2, readingLevel = 3, startedAt = now, furthestPage = 2)
        val winner = progress(readingLevel = 1)
        `when`(progressRepository.findByUserIdAndBookId(USER_ID, 1L)).thenReturn(null, winner)
        `when`(progressRepository.save(created)).thenThrow(DataIntegrityViolationException("duplicate"))

        service.updateProgress(USER_ID, request)

        verify(progressRepository).save(progress(page = 2, readingLevel = 3, startedAt = earlier, furthestPage = 2))
    }

    @Test
    fun `난이도가 범위를 벗어나면 저장하지 않는다`() {
        assertThrows<IllegalArgumentException> { service.updateProgress(USER_ID, request.copy(readingLevel = 0)) }
        assertThrows<IllegalArgumentException> { service.updateProgress(USER_ID, request.copy(readingLevel = 6)) }

        verify(progressRepository, never()).save(progress())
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

    // ---- 읽은 기록 조회 ----

    @Test
    fun `읽은 기록은 최근에 시작한 책부터 돌려주고 가장 멀리 읽은 쪽을 보여준다`() {
        val older = progress(id = 1L, bookId = 1L, startedAt = earlier, furthestPage = 3, page = 2)
        val newer = progress(id = 2L, bookId = 2L, startedAt = now, finishedAt = now, furthestPage = 8, page = 8)
        `when`(progressRepository.findAllByUserId(USER_ID)).thenReturn(listOf(older, newer))

        val history = service.getReadingHistory(USER_ID)

        assertEquals(
            listOf(
                ReadingHistoryResponse(bookId = 2L, startedAt = now, finishedAt = now, lastPage = 8, readingLevel = 2),
                ReadingHistoryResponse(bookId = 1L, startedAt = earlier, finishedAt = null, lastPage = 3, readingLevel = 2),
            ),
            history,
        )
    }

    @Test
    fun `시작한 시각이 없는 예전 진행 상황은 읽은 기록에 넣지 않는다`() {
        `when`(progressRepository.findAllByUserId(USER_ID))
            .thenReturn(listOf(progress(startedAt = null, furthestPage = null)))

        assertEquals(emptyList<ReadingHistoryResponse>(), service.getReadingHistory(USER_ID))
    }

    // ---- 이 브라우저에 남은 기록 가져오기 ----

    private fun imported(vararg records: ImportedReadingRecord) = ImportReadingHistoryRequest(records.toList())

    @Test
    fun `가져온 기록이 서버에 없으면 원문 난이도로 새로 만든다`() {
        `when`(bookRepository.findAllById(listOf(1L))).thenReturn(listOf(book))
        `when`(progressRepository.findByUserIdAndBookId(USER_ID, 1L)).thenReturn(null)

        service.importReadingHistory(
            USER_ID,
            imported(ImportedReadingRecord(bookId = 1L, startedAt = earlier, finishedAt = now, lastPage = 5)),
        )

        verify(progressRepository).save(
            progress(id = null, page = 5, readingLevel = 5, startedAt = earlier, finishedAt = now, furthestPage = 5)
        )
    }

    @Test
    fun `가져온 쪽이 책의 범위를 벗어나면 범위 안으로 맞춘다`() {
        `when`(bookRepository.findAllById(listOf(1L))).thenReturn(listOf(book))
        `when`(progressRepository.findByUserIdAndBookId(USER_ID, 1L)).thenReturn(null)

        service.importReadingHistory(
            USER_ID,
            imported(ImportedReadingRecord(bookId = 1L, startedAt = earlier, lastPage = 99)),
        )

        verify(progressRepository).save(
            progress(id = null, page = 8, readingLevel = 5, startedAt = earlier, furthestPage = 8)
        )
    }

    @Test
    fun `이미 서버에 있으면 더 이른 시작 시각과 더 먼 쪽으로 합친다`() {
        `when`(bookRepository.findAllById(listOf(1L))).thenReturn(listOf(book))
        `when`(progressRepository.findByUserIdAndBookId(USER_ID, 1L))
            .thenReturn(progress(page = 3, readingLevel = 4, startedAt = now, furthestPage = 3))

        service.importReadingHistory(
            USER_ID,
            imported(ImportedReadingRecord(bookId = 1L, startedAt = earlier, finishedAt = earlier, lastPage = 6)),
        )

        verify(progressRepository).save(
            progress(page = 3, readingLevel = 4, startedAt = earlier, finishedAt = earlier, furthestPage = 6)
        )
    }

    @Test
    fun `가져온 시각이 미래면 지금으로 줄인다`() {
        val future = now.plusSeconds(3_600)
        `when`(bookRepository.findAllById(listOf(1L))).thenReturn(listOf(book))
        `when`(progressRepository.findByUserIdAndBookId(USER_ID, 1L)).thenReturn(null)

        service.importReadingHistory(
            USER_ID,
            imported(ImportedReadingRecord(bookId = 1L, startedAt = future, finishedAt = future, lastPage = 2)),
        )

        verify(progressRepository).save(
            progress(id = null, page = 2, readingLevel = 5, startedAt = now, finishedAt = now, furthestPage = 2)
        )
    }

    @Test
    fun `가져온 다 읽은 시각이 시작보다 앞서면 시작 시각으로 맞춘다`() {
        `when`(bookRepository.findAllById(listOf(1L))).thenReturn(listOf(book))
        `when`(progressRepository.findByUserIdAndBookId(USER_ID, 1L)).thenReturn(null)

        service.importReadingHistory(
            USER_ID,
            imported(ImportedReadingRecord(bookId = 1L, startedAt = now, finishedAt = earlier, lastPage = 2)),
        )

        verify(progressRepository).save(
            progress(id = null, page = 2, readingLevel = 5, startedAt = now, finishedAt = now, furthestPage = 2)
        )
    }

    @Test
    fun `페이지 수가 없는 책의 기록은 건너뛰고 나머지는 계속 가져온다`() {
        val emptyBook = BookEntity(id = 2L, title = "빈 책", author = "x", totalPages = 0, imageUrl = "x")
        `when`(bookRepository.findAllById(listOf(2L, 1L))).thenReturn(listOf(emptyBook, book))
        `when`(progressRepository.findByUserIdAndBookId(USER_ID, 1L)).thenReturn(null)

        service.importReadingHistory(
            USER_ID,
            imported(
                ImportedReadingRecord(bookId = 2L, startedAt = earlier),
                ImportedReadingRecord(bookId = 1L, startedAt = earlier, lastPage = 3),
            ),
        )

        verify(progressRepository).save(
            progress(id = null, page = 3, readingLevel = 5, startedAt = earlier, furthestPage = 3)
        )
        verify(progressRepository, never()).findByUserIdAndBookId(USER_ID, 2L)
    }

    @Test
    fun `서버에 없는 책의 기록은 건너뛴다`() {
        `when`(bookRepository.findAllById(listOf(99L))).thenReturn(emptyList())

        service.importReadingHistory(USER_ID, imported(ImportedReadingRecord(bookId = 99L, startedAt = earlier)))

        verify(progressRepository, never()).save(progress())
    }

    @Test
    fun `한 번에 너무 많은 기록을 가져오려 하면 거절한다`() {
        val tooMany = (1L..201L).map { ImportedReadingRecord(bookId = it, startedAt = earlier) }

        assertThrows<IllegalArgumentException> {
            service.importReadingHistory(USER_ID, ImportReadingHistoryRequest(tooMany))
        }
    }
}
