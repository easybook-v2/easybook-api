package com.team4.easybook.domain.word.domain.entity

import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id

/** 어휘 테스트에 쓰려고 책 본문에서 미리 뽑아 둔 단어. 책마다 약 25개, 레벨은 1~5. */
@Entity
data class BookWordEntity(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,
    val bookId: Long,
    val word: String,
    val readingLevel: Int,
)
