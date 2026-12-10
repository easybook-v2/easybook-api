package com.team4.easybook.domain.book.client.dto.request

import io.swagger.v3.oas.annotations.media.Schema
import java.time.Instant

@Schema(description = "이 브라우저에 남아 있던 읽은 기록을 서버로 옮기는 요청")
data class ImportReadingHistoryRequest(
    @Schema(description = "옮길 기록 (최대 200개)")
    val records: List<ImportedReadingRecord>,
)

@Schema(description = "한 책의 읽은 기록")
data class ImportedReadingRecord(
    @Schema(description = "책 ID", example = "1")
    val bookId: Long,

    @Schema(description = "처음 읽기 시작한 시각", example = "2026-12-09T03:21:00Z")
    val startedAt: Instant,

    @Schema(description = "마지막 쪽 끝까지 처음 읽은 시각. 아직 다 읽지 않았으면 없음", nullable = true)
    val finishedAt: Instant? = null,

    @Schema(description = "가장 멀리 읽은 쪽", example = "5", nullable = true)
    val lastPage: Int? = null,
)
