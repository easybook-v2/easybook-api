package com.team4.easybook.domain.book.client.dto.response

import io.swagger.v3.oas.annotations.media.Schema
import java.time.Instant

@Schema(description = "한 책의 읽은 기록")
data class ReadingHistoryResponse(
    @Schema(description = "책 ID", example = "1")
    val bookId: Long,

    @Schema(description = "처음 읽기 시작한 시각", example = "2026-12-09T03:21:00Z")
    val startedAt: Instant,

    @Schema(description = "마지막 쪽 끝까지 처음 읽은 시각. 아직 다 읽지 않았으면 null", nullable = true)
    val finishedAt: Instant?,

    @Schema(description = "가장 멀리 읽은 쪽. 앞쪽으로 돌아가도 줄어들지 않는다", example = "5")
    val lastPage: Int,

    @Schema(description = "마지막으로 읽은 난이도 (1~5)", example = "3")
    val readingLevel: Int,
)
