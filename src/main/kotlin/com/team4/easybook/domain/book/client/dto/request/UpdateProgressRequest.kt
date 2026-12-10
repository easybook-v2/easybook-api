package com.team4.easybook.domain.book.client.dto.request

import io.swagger.v3.oas.annotations.media.Schema

@Schema(description = "책 읽기 진행 상황 업데이트 요청")
data class UpdateProgressRequest(
    @Schema(description = "책 ID", example = "1")
    val bookId: Long,

    @Schema(description = "현재 읽은 페이지", example = "42")
    val page: Int,

    @Schema(description = "읽기 난이도 (1~5)", example = "3")
    val readingLevel: Int,

    @Schema(description = "마지막 쪽의 끝까지 읽었으면 true. 처음 true 로 보낸 시각이 다 읽은 날로 남는다", example = "false")
    val finished: Boolean = false,
)
