package com.team4.easybook.domain.user.domain.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id

@Entity
data class UserEntity(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    val username: String,

    // 카카오 회원번호. 카카오 로그인으로 가입한 사용자를 다시 찾는 열쇠다.
    @Column(unique = true)
    val kakaoId: Long? = null,
)
