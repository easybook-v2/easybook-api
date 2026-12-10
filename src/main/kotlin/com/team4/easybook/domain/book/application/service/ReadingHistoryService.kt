package com.team4.easybook.domain.book.application.service

import com.team4.easybook.domain.book.client.dto.request.ImportReadingHistoryRequest
import com.team4.easybook.domain.book.client.dto.request.UpdateProgressRequest
import com.team4.easybook.domain.book.client.dto.response.ReadingHistoryResponse
import com.team4.easybook.domain.book.domain.ReadingLevel
import com.team4.easybook.domain.book.domain.entity.BookProgressEntity
import com.team4.easybook.domain.book.domain.repository.BookJpaRepository
import com.team4.easybook.domain.book.domain.repository.BookProgressJpaRepository
import com.team4.easybook.global.exception.BookNotFoundException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant

/**
 * 로그인한 사용자가 어떤 책을 어디까지 읽었는지 서버에 남긴다.
 * 진행 상황(지금 쪽과 난이도)과 읽은 기록(시작한 날, 다 읽은 날, 가장 멀리 읽은 쪽)은 같은 줄에 담는다.
 */
@Service
class ReadingHistoryService(
    private val bookJpaRepository: BookJpaRepository,
    private val bookProgressJpaRepository: BookProgressJpaRepository,
    private val clock: Clock,
) {
    /**
     * 진행 상황을 저장한다. 없으면 만들고, 있으면 덮어쓴다. 시작한 시각은 처음 값을 지키고,
     * 가장 멀리 읽은 쪽은 줄어들지 않으며, 다 읽은 시각은 처음 다 읽었다고 알린 때로 남는다.
     * 이 함수는 트랜잭션으로 묶지 않는다. (묶으면 제약 위반 뒤에 같은 트랜잭션에서 다시 읽을 수 없다)
     */
    fun updateProgress(userId: Long, request: UpdateProgressRequest) {
        val book = bookJpaRepository.findByIdOrNull(request.bookId)
            ?: throw BookNotFoundException("ID가 ${request.bookId}인 책을 찾을 수 없습니다.")
        require(request.readingLevel in ReadingLevel.MIN..ReadingLevel.ORIGINAL) {
            "읽기 난이도는 ${ReadingLevel.MIN}~${ReadingLevel.ORIGINAL} 사이여야 합니다."
        }
        require(request.page in 1..book.totalPages) {
            "페이지는 1~${book.totalPages} 사이여야 합니다."
        }

        val now = clock.instant()
        val finishedAt = now.takeIf { request.finished }
        saveProgress(
            userId = userId,
            bookId = book.id!!,
            create = {
                BookProgressEntity(
                    userId = userId,
                    bookId = book.id!!,
                    page = request.page,
                    readingLevel = request.readingLevel,
                    startedAt = now,
                    finishedAt = finishedAt,
                    furthestPage = request.page,
                )
            },
            update = { existing ->
                existing.copy(
                    page = request.page,
                    readingLevel = request.readingLevel,
                    startedAt = existing.startedAt ?: now,
                    finishedAt = existing.finishedAt ?: finishedAt,
                    furthestPage = maxOf(existing.furthestPage ?: existing.page, request.page),
                )
            },
        )
    }

    // 읽기 시작한 책을 최근 순으로. 읽은 기록이 생기기 전에 만든 줄(시작한 시각 없음)은 넣지 않는다
    @Transactional(readOnly = true)
    fun getReadingHistory(userId: Long): List<ReadingHistoryResponse> =
        bookProgressJpaRepository.findAllByUserId(userId)
            .mapNotNull { progress ->
                progress.startedAt?.let { startedAt ->
                    ReadingHistoryResponse(
                        bookId = progress.bookId,
                        startedAt = startedAt,
                        finishedAt = progress.finishedAt,
                        lastPage = progress.furthestPage ?: progress.page,
                        readingLevel = progress.readingLevel,
                    )
                }
            }
            .sortedByDescending { it.startedAt }

    /**
     * 로그인하기 전에 이 브라우저에 쌓인 읽은 기록을 서버로 합친다.
     * 서버에 이미 있으면 더 이른 시작 시각, 더 이른 다 읽은 시각, 더 먼 쪽을 남기고, 없으면 원문 난이도로 새로 만든다.
     * 서버에 없는 책의 기록은 건너뛴다.
     */
    fun importReadingHistory(userId: Long, request: ImportReadingHistoryRequest) {
        require(request.records.size <= MAX_IMPORT_RECORDS) {
            "한 번에 가져올 수 있는 기록은 ${MAX_IMPORT_RECORDS}개까지입니다."
        }

        val booksById = bookJpaRepository.findAllById(request.records.map { it.bookId }.distinct())
            .associateBy { it.id!! }

        val now = clock.instant()
        request.records.forEach { record ->
            val book = booksById[record.bookId]?.takeIf { it.totalPages >= 1 } ?: return@forEach
            val lastPage = (record.lastPage ?: 1).coerceIn(1, book.totalPages)
            // 브라우저가 보낸 시각은 믿지 않는다: 미래는 지금으로 줄이고, 다 읽은 시각이 시작보다 앞서면 시작으로 맞춘다
            val startedAt = minOf(record.startedAt, now)
            val finishedAt = record.finishedAt?.let { maxOf(minOf(it, now), startedAt) }
            saveProgress(
                userId = userId,
                bookId = record.bookId,
                create = {
                    BookProgressEntity(
                        userId = userId,
                        bookId = record.bookId,
                        page = lastPage,
                        readingLevel = ReadingLevel.ORIGINAL,
                        startedAt = startedAt,
                        finishedAt = finishedAt,
                        furthestPage = lastPage,
                    )
                },
                update = { existing ->
                    val mergedStartedAt = earliest(existing.startedAt, startedAt)
                    existing.copy(
                        startedAt = mergedStartedAt,
                        finishedAt = earliest(existing.finishedAt, finishedAt)
                            ?.let { finished -> mergedStartedAt?.let { maxOf(finished, it) } ?: finished },
                        furthestPage = maxOf(existing.furthestPage ?: existing.page, lastPage),
                    )
                },
            )
        }
    }

    /**
     * 이 사용자의 이 책 줄을 만들거나 고친다.
     * 같은 사용자의 첫 저장이 동시에 오면 한쪽이 유니크 제약에 걸리므로, 그때는 먼저 만들어진 줄을 고친다.
     */
    private fun saveProgress(
        userId: Long,
        bookId: Long,
        create: () -> BookProgressEntity,
        update: (BookProgressEntity) -> BookProgressEntity,
    ) {
        val existing = bookProgressJpaRepository.findByUserIdAndBookId(userId, bookId)
        try {
            bookProgressJpaRepository.save(existing?.let(update) ?: create())
        } catch (e: DataIntegrityViolationException) {
            val winner = bookProgressJpaRepository.findByUserIdAndBookId(userId, bookId) ?: throw e
            bookProgressJpaRepository.save(update(winner))
        }
    }

    private fun earliest(a: Instant?, b: Instant?): Instant? = listOfNotNull(a, b).minOrNull()
}

private const val MAX_IMPORT_RECORDS = 200
