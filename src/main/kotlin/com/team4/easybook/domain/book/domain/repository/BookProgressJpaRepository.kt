package com.team4.easybook.domain.book.domain.repository

import com.team4.easybook.domain.book.domain.entity.BookProgressEntity
import org.springframework.data.jpa.repository.JpaRepository

interface BookProgressJpaRepository : JpaRepository<BookProgressEntity, Long> {
    fun findByUserIdAndBookId(userId: Long, bookId: Long): BookProgressEntity?

    fun findAllByUserId(userId: Long): List<BookProgressEntity>
}