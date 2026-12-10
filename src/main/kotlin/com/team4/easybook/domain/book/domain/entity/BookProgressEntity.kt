package com.team4.easybook.domain.book.domain.entity

import jakarta.persistence.*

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
)
