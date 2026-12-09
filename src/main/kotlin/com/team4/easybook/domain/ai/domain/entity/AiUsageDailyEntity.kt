package com.team4.easybook.domain.ai.domain.entity

import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.LocalDate

/** 하루(KST) 동안 사용한 AI 변환 횟수. 날짜당 한 줄. */
@Entity
@Table(name = "ai_usage_daily")
data class AiUsageDailyEntity(
    @Id
    val usageDate: LocalDate,

    val usedCount: Int = 0,
)
