package com.team4.easybook.domain.word.domain.repository

import com.team4.easybook.domain.word.domain.entity.BookWordEntity
import org.springframework.data.jpa.repository.JpaRepository

interface BookWordJpaRepository : JpaRepository<BookWordEntity, Long> {
    fun findByBookId(bookId: Long): List<BookWordEntity>
    fun deleteByBookId(bookId: Long)
}
