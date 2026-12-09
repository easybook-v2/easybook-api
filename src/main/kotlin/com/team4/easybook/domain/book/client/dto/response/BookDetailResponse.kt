package com.team4.easybook.domain.book.client.dto.response

import io.swagger.v3.oas.annotations.media.Schema

@Schema(description = "책 상세 정보 응답")
data class BookDetailResponse(
    @Schema(description = "책 ID", example = "1")
    val id: Long,

    @Schema(description = "책 제목", example = "어린왕자")
    val title: String,

    @Schema(description = "저자", example = "생텍쥐페리")
    val author: String,

    @Schema(description = "총 페이지 수", example = "96")
    val totalPages: Int,
    @Schema(description = "표지 이미지 URL", example = "https://example.com/cover.png")
    val imageUrl: String,

    @Schema(description = "책 소개", example = "어린 왕자가 여러 별을 여행하는 이야기", nullable = true)
    val description: String?,

    @Schema(description = "현재 읽은 페이지", example = "42", nullable = true)
    val currentPage: Int?,

    @Schema(description = "현재 읽기 난이도 (1~5)", example = "3", nullable = true)
    val currentReadingLevel: Int?
)

@Schema(description = "책 내용 응답")
data class BookContentResponse(
    @Schema(description = "페이지 번호", example = "1")
    val page: Int,

    @Schema(description = "실제로 내려준 읽기 난이도 (1~5). 변환하지 못했으면 원문인 5", example = "3")
    val readingLevel: Int,

    @Schema(description = "페이지 내용", example = "옛날 옛적에...")
    val content: String,

    @Schema(description = "책 제목", example = "동백꽃")
    val title: String,

    @Schema(description = "전체 페이지 수", example = "12")
    val totalPage: Int,

    @Schema(description = "요청한 읽기 난이도 (1~5)", example = "3")
    val requestedLevel: Int,

    @Schema(
        description = "요청한 난이도 대신 원문을 내려준 이유. 정상이면 null",
        nullable = true,
    )
    val fallbackReason: ContentFallbackReason? = null,
)
