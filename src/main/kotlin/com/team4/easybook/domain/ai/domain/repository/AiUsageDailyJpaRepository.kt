package com.team4.easybook.domain.ai.domain.repository

import com.team4.easybook.domain.ai.domain.entity.AiUsageDailyEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate

interface AiUsageDailyJpaRepository : JpaRepository<AiUsageDailyEntity, LocalDate> {

    /**
     * 한도 미만일 때만 1 올린다. 확인과 증가가 한 문장이라 동시에 요청이 와도 한도를 넘지 않는다.
     * 바뀐 줄 수를 돌려준다(0이면 한도에 도달했거나 오늘 줄이 아직 없다).
     */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("update AiUsageDailyEntity u set u.usedCount = u.usedCount + 1 where u.usageDate = :date and u.usedCount < :limit")
    fun incrementIfBelow(@Param("date") date: LocalDate, @Param("limit") limit: Int): Int

    /** 변환에 실패해서 쓰지 않은 횟수를 돌려놓는다. 0 아래로는 내려가지 않는다. */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("update AiUsageDailyEntity u set u.usedCount = u.usedCount - 1 where u.usageDate = :date and u.usedCount > 0")
    fun decrement(@Param("date") date: LocalDate): Int
}
