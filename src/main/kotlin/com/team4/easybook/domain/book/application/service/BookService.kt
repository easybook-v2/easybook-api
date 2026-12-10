package com.team4.easybook.domain.book.application.service

import com.team4.easybook.domain.book.client.dto.request.RegisterBookContentRequest
import com.team4.easybook.domain.book.client.dto.request.RegisterBookRequest
import com.team4.easybook.domain.book.client.dto.request.UpdateProgressRequest
import com.team4.easybook.domain.book.client.dto.response.BookContentResponse
import com.team4.easybook.domain.book.client.dto.response.BookDetailResponse
import com.team4.easybook.domain.book.client.dto.response.BookListResponse
import com.team4.easybook.domain.book.client.dto.response.ContentFallbackReason
import com.team4.easybook.domain.book.domain.entity.BookContentEntity
import com.team4.easybook.domain.book.domain.entity.BookEntity
import com.team4.easybook.domain.book.domain.entity.BookProgressEntity
import com.team4.easybook.domain.book.domain.repository.BookContentJpaRepository
import com.team4.easybook.domain.book.domain.repository.BookJpaRepository
import com.team4.easybook.domain.book.domain.repository.BookProgressJpaRepository
import com.team4.easybook.global.exception.BookContentNotFoundException
import com.team4.easybook.global.exception.BookNotFoundException
import org.springframework.beans.factory.annotation.Value
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class BookService(
    private val bookJpaRepository: BookJpaRepository,
    private val bookProgressJpaRepository: BookProgressJpaRepository,
    private val bookContentJpaRepository: BookContentJpaRepository,
    private val contentConversionService: ContentConversionService,
    // true 면 로그인하지 않은 사용자에게는 새 변환을 하지 않고 원문을 준다. (AI 하루 한도를 아무나 쓰지 못하게)
    @Value("\${auth.require-login-for-conversion:false}") private val requireLoginForConversion: Boolean,
) {
    @Transactional
    fun registerBook(request: RegisterBookRequest) {
        bookJpaRepository.save(
            BookEntity(
                title = request.title,
                author = request.author,
                totalPages = request.totalPages,
                imageUrl = request.imageUrl,
                description = request.description,
            )
        )
    }

    /**
     * 한 페이지의 원문(레벨 5)만 저장한다. 쉬운 버전(레벨 1~4)은 읽을 때 처음 요청되는 순간 만들어 저장한다.
     * 같은 페이지를 다시 등록하면 원문을 바꾸고, 예전 원문으로 만든 변환본은 지운다.
     */
    @Transactional
    fun registerBookContent(request: RegisterBookContentRequest) {
        bookJpaRepository.findByIdOrNull(request.bookId)
            ?: throw BookNotFoundException("ID가 ${request.bookId}인 책을 찾을 수 없습니다.")

        require(request.content.length <= MAX_CONTENT_LENGTH) {
            "페이지 내용은 ${MAX_CONTENT_LENGTH}자를 넘을 수 없습니다."
        }

        val existing = bookContentJpaRepository.findByBookIdAndPageAndReadingLevel(
            request.bookId, request.page, ORIGINAL_LEVEL
        )
        // 같은 원문을 다시 등록하면 아무것도 바꾸지 않는다. 이미 만든 변환본을 지워 한도를 낭비하지 않는다.
        if (existing?.content == request.content) return

        bookContentJpaRepository.save(
            existing?.copy(content = request.content)
                ?: BookContentEntity(
                    bookId = request.bookId,
                    page = request.page,
                    readingLevel = ORIGINAL_LEVEL,
                    content = request.content
                )
        )
        if (existing != null) {
            bookContentJpaRepository.deleteByBookIdAndPageAndReadingLevelNot(
                request.bookId, request.page, ORIGINAL_LEVEL
            )
        }
    }

    /**
     * 로그인한 사용자의 진행 상황을 저장한다. 없으면 만들고, 있으면 덮어쓴다.
     * 같은 사용자의 첫 저장 요청이 동시에 오면 한쪽이 유니크 제약에 걸리므로, 그때는 먼저 만들어진 쪽을 갱신한다.
     * 그래서 이 함수는 트랜잭션으로 묶지 않는다. (묶으면 제약 위반 뒤에 같은 트랜잭션에서 다시 읽을 수 없다)
     */
    fun updateProgress(userId: Long, request: UpdateProgressRequest) {
        val book = bookJpaRepository.findByIdOrNull(request.bookId)
            ?: throw BookNotFoundException("ID가 ${request.bookId}인 책을 찾을 수 없습니다.")
        require(request.readingLevel in MIN_LEVEL..ORIGINAL_LEVEL) {
            "읽기 난이도는 ${MIN_LEVEL}~${ORIGINAL_LEVEL} 사이여야 합니다."
        }
        require(request.page in 1..book.totalPages) {
            "페이지는 1~${book.totalPages} 사이여야 합니다."
        }

        val bookId = book.id!!
        val current = bookProgressJpaRepository.findByUserIdAndBookId(userId, bookId)
            ?: BookProgressEntity(userId = userId, bookId = bookId, page = request.page, readingLevel = request.readingLevel)
        try {
            bookProgressJpaRepository.save(current.copy(page = request.page, readingLevel = request.readingLevel))
        } catch (e: DataIntegrityViolationException) {
            val winner = bookProgressJpaRepository.findByUserIdAndBookId(userId, bookId) ?: throw e
            bookProgressJpaRepository.save(winner.copy(page = request.page, readingLevel = request.readingLevel))
        }
    }

    @Transactional(readOnly = true)
    fun getAllBooks(): List<BookListResponse> {
        return bookJpaRepository.findAll().map { book ->
            BookListResponse(
                id = book.id!!,
                title = book.title,
                author = book.author,
                totalPages = book.totalPages,
                imageUrl = book.imageUrl
            )
        }
    }

    @Transactional(readOnly = true)
    fun getBookById(bookId: Long, userId: Long?): BookDetailResponse {
        val book = bookJpaRepository.findByIdOrNull(bookId)
            ?: throw BookNotFoundException("ID가 ${bookId}인 책을 찾을 수 없습니다.")

        // 로그인하지 않았으면 진행 상황은 없다
        val bookProgress = userId?.let { bookProgressJpaRepository.findByUserIdAndBookId(it, bookId) }

        return BookDetailResponse(
            id = book.id!!,
            title = book.title,
            author = book.author,
            totalPages = book.totalPages,
            imageUrl = book.imageUrl,
            description = book.description,
            currentPage = bookProgress?.page,
            currentReadingLevel = bookProgress?.readingLevel
        )
    }

    /**
     * 요청한 난이도의 본문을 돌려준다. 저장된 변환본이 있으면 그대로, 없으면 원문을 그 난이도로 변환해 저장한 뒤 준다.
     * 한도 초과나 AI 장애로 변환하지 못하면 원문(레벨 5)을 내려주고 fallbackReason 에 이유를 담는다.
     * AI 호출이 오래 걸릴 수 있어서 이 함수 전체를 DB 트랜잭션으로 묶지 않는다.
     */
    fun getBookContent(bookId: Long, page: Int, readingLevel: Int, userId: Long?): BookContentResponse {
        val book = bookJpaRepository.findByIdOrNull(bookId)
            ?: throw BookNotFoundException("ID가 ${bookId}인 책을 찾을 수 없습니다.")

        bookContentJpaRepository.findByBookIdAndPageAndReadingLevel(bookId, page, readingLevel)
            ?.let { return toContentResponse(book, it, readingLevel) }

        val original = bookContentJpaRepository.findByBookIdAndPageAndReadingLevel(bookId, page, ORIGINAL_LEVEL)
        if (original == null || readingLevel !in CONVERTIBLE_LEVELS) {
            throw BookContentNotFoundException("책 ID ${bookId}, 페이지 ${page}, 난이도 ${readingLevel}에 해당하는 내용을 찾을 수 없습니다.")
        }

        // 새로 변환하는 것은 AI 한도를 쓰므로, 설정에 따라 로그인한 사용자에게만 해 준다.
        if (requireLoginForConversion && userId == null) {
            return toContentResponse(book, original, readingLevel, ContentFallbackReason.LOGIN_REQUIRED)
        }

        return when (val outcome = contentConversionService.convert(original, readingLevel)) {
            is ConversionOutcome.Converted -> toContentResponse(book, outcome.content, readingLevel)
            is ConversionOutcome.Fallback -> toContentResponse(book, original, readingLevel, outcome.reason)
        }
    }

    private fun toContentResponse(
        book: BookEntity,
        content: BookContentEntity,
        requestedLevel: Int,
        fallbackReason: ContentFallbackReason? = null,
    ) = BookContentResponse(
        page = content.page,
        readingLevel = content.readingLevel,
        content = content.content,
        title = book.title,
        totalPage = book.totalPages,
        requestedLevel = requestedLevel,
        fallbackReason = fallbackReason,
    )
}

private const val ORIGINAL_LEVEL = 5
private const val MIN_LEVEL = 1

// 한 페이지 원문의 최대 길이. 비정상적으로 큰 본문이 AI 호출을 오래 붙잡는 것을 막는다.
private const val MAX_CONTENT_LENGTH = 20_000
private val CONVERTIBLE_LEVELS = 1 until ORIGINAL_LEVEL