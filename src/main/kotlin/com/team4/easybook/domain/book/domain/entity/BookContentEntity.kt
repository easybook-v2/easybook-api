package com.team4.easybook.domain.book.domain.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint

// 같은 (책, 페이지, 난이도)는 한 줄만 둔다. 동시에 변환해도 중복 저장되지 않게 하는 마지막 안전장치.
@Entity
@Table(uniqueConstraints = [UniqueConstraint(columnNames = ["bookId", "page", "readingLevel"])])
data class BookContentEntity(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    val bookId: Long,

    // 페이지와 읽기 난이도(1~5)를 구분으로 다른 내용이 저장되도록 함.
    val page: Int,
    val readingLevel: Int,

    // 해당 페이지에 저장된 내용
    @Column(columnDefinition = "TEXT")
    val content: String
)
