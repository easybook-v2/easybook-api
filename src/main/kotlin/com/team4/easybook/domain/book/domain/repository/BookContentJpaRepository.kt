package com.team4.easybook.domain.book.domain.repository

import com.team4.easybook.domain.book.domain.entity.BookContentEntity
import org.springframework.data.jpa.repository.JpaRepository

interface BookContentJpaRepository : JpaRepository<BookContentEntity, Long> {
    fun findByBookIdAndPage(bookId: Long, page: Int): BookContentEntity?
    fun findByBookIdAndPageAndReadingLevel(bookId: Long, page: Int, readingLevel: Int): BookContentEntity?
    fun findByBookId(bookId: Long): List<BookContentEntity>

    /** 원문이 바뀐 페이지의 예전 변환본을 지울 때 쓴다. 지정한 난이도(원문)만 남긴다. */
    fun deleteByBookIdAndPageAndReadingLevelNot(bookId: Long, page: Int, readingLevel: Int)
}