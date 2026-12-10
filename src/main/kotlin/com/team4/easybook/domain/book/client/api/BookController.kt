package com.team4.easybook.domain.book.client.api

import com.team4.easybook.domain.book.application.service.BookService
import com.team4.easybook.domain.book.application.service.ReadingHistoryService
import com.team4.easybook.domain.user.application.service.AuthService
import com.team4.easybook.domain.book.client.dto.request.ImportReadingHistoryRequest
import com.team4.easybook.domain.book.client.dto.request.RegisterBookContentRequest
import com.team4.easybook.domain.book.client.dto.request.RegisterBookRequest
import com.team4.easybook.domain.book.client.dto.request.UpdateProgressRequest
import com.team4.easybook.domain.book.client.dto.response.BookContentResponse
import com.team4.easybook.domain.book.client.dto.response.BookDetailResponse
import com.team4.easybook.domain.book.client.dto.response.BookListResponse
import com.team4.easybook.domain.book.client.dto.response.ReadingHistoryResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

@Tag(name = "Book", description = "책 관리 API")
@RestController
@RequestMapping("/books")
class BookController(
    private val bookService: BookService,
    private val readingHistoryService: ReadingHistoryService,
    private val authService: AuthService,
) {
    @Operation(summary = "책 등록", description = "새로운 책을 등록합니다.")
    @PostMapping
    fun registerBook(@RequestBody request: RegisterBookRequest): ResponseEntity<Void> {
        bookService.registerBook(request)
        return ResponseEntity.ok().build()
    }

    @Operation(summary = "전체 책 목록 조회", description = "등록된 모든 책의 목록을 조회합니다.")
    @GetMapping
    fun getAllBooks(): ResponseEntity<List<BookListResponse>> {
        val books = bookService.getAllBooks()
        return ResponseEntity.ok(books)
    }

    @Operation(summary = "책 상세 조회", description = "책의 상세 정보와 진행 상황을 조회합니다.")
    @GetMapping("/{bookId}")
    fun getBookById(
        @Parameter(description = "책 ID", required = true) @PathVariable bookId: Long,
        @RequestHeader("Authorization", required = false) authorization: String?,
    ): ResponseEntity<BookDetailResponse> {
        val book = bookService.getBookById(bookId, authService.userIdOrNull(authorization))
        return ResponseEntity.ok(book)
    }

    @Operation(summary = "책 내용 등록", description = "특정 페이지의 원문(레벨 5)만 저장합니다. 쉬운 버전(1~4)은 읽을 때 처음 요청되는 순간 만들어집니다. 같은 페이지를 다시 등록하면 원문을 바꾸고 예전 변환본은 지웁니다.")
    @PostMapping("/contents")
    fun registerBookContent(@RequestBody request: RegisterBookContentRequest): ResponseEntity<Void> {
        bookService.registerBookContent(request)
        return ResponseEntity.ok().build()
    }

    @Operation(
        summary = "책 내용 조회",
        description = "특정 페이지의 책 내용을 조회합니다. 요청한 난이도(1~4)의 변환본이 없으면 그때 변환해서 저장합니다. " +
            "하루 AI 한도를 모두 썼거나 AI 서버가 실패하면 원문(readingLevel=5)을 내려주고 fallbackReason 에 이유를 담습니다."
    )
    @GetMapping("/{bookId}/contents")
    fun getBookContent(
        @Parameter(description = "책 ID", required = true) @PathVariable bookId: Long,
        @Parameter(description = "페이지 번호", required = true) @RequestParam page: Int,
        @Parameter(description = "읽기 난이도 (1~5)", required = true) @RequestParam readingLevel: Int,
        @RequestHeader("Authorization", required = false) authorization: String?,
    ): ResponseEntity<BookContentResponse> {
        val content = bookService.getBookContent(bookId, page, readingLevel, authService.userIdOrNull(authorization))
        return ResponseEntity.ok(content)
    }

    @Operation(
        summary = "진행 상황 업데이트",
        description = "로그인한 사용자의 책 읽기 진행 상황을 저장합니다. 처음 저장한 시각이 읽기 시작한 날이 되고, " +
            "finished=true 로 처음 보낸 시각이 다 읽은 날이 됩니다. 로그인하지 않았으면 401 입니다."
    )
    @PutMapping("/{bookId}/progress")
    fun updateProgress(
        @RequestBody request: UpdateProgressRequest,
        @RequestHeader("Authorization", required = false) authorization: String?,
    ): ResponseEntity<Void> {
        readingHistoryService.updateProgress(authService.requireUserId(authorization), request)
        return ResponseEntity.ok().build()
    }

    @Operation(summary = "읽은 기록 조회", description = "로그인한 사용자가 읽기 시작한 책을 최근 순으로 돌려줍니다. 로그인하지 않았으면 401 입니다.")
    @GetMapping("/reading-history")
    fun getReadingHistory(
        @RequestHeader("Authorization", required = false) authorization: String?,
    ): ResponseEntity<List<ReadingHistoryResponse>> =
        ResponseEntity.ok(readingHistoryService.getReadingHistory(authService.requireUserId(authorization)))

    @Operation(
        summary = "브라우저에 남은 읽은 기록 가져오기",
        description = "로그인하기 전에 브라우저에 쌓인 읽은 기록을 서버 기록에 합칩니다. 한 번에 200개까지, 로그인하지 않았으면 401 입니다."
    )
    @PostMapping("/reading-history/import")
    fun importReadingHistory(
        @RequestBody request: ImportReadingHistoryRequest,
        @RequestHeader("Authorization", required = false) authorization: String?,
    ): ResponseEntity<Void> {
        readingHistoryService.importReadingHistory(authService.requireUserId(authorization), request)
        return ResponseEntity.ok().build()
    }
}
