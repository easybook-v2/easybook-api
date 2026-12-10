package com.team4.easybook.domain.book.domain.entity

import jakarta.persistence.*
import java.time.Instant

// 한 사용자는 한 책에 진행 상황이 하나만 있다. 동시에 처음 저장해도 두 줄이 생기지 않게 DB가 막는다.
@Entity
@Table(uniqueConstraints = [UniqueConstraint(columnNames = ["userId", "bookId"])])
data class BookProgressEntity(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    val userId: Long,
    val bookId: Long,

    // 마지막으로 읽은 페이지
    val page: Int,
    // 마지막으로 설정한 읽기 난이도
    val readingLevel: Int,

    // 아래 셋은 읽은 기록용이다. 읽은 기록이 생기기 전에 만든 줄에는 없어서 비어 있을 수 있다.
    // 처음 읽기 시작한 시각
    val startedAt: Instant? = null,
    // 마지막 쪽 끝까지 처음 읽은 시각
    val finishedAt: Instant? = null,
    // 가장 멀리 읽은 쪽. 앞쪽으로 돌아가도 줄어들지 않는다 (page 는 마지막으로 읽은 쪽)
    val furthestPage: Int? = null,
)
