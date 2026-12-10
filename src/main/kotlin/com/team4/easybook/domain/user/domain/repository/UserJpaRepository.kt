package com.team4.easybook.domain.user.domain.repository

import com.team4.easybook.domain.user.domain.entity.UserEntity
import org.springframework.data.jpa.repository.JpaRepository

interface UserJpaRepository : JpaRepository<UserEntity, Long> {
    fun findByKakaoId(kakaoId: Long): UserEntity?
}
