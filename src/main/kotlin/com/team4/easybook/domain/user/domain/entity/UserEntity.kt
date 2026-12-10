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

    // 레벨 테스트로 정한 내 읽기 난이도. 아직 정하지 않았으면 비어 있다. 기기를 바꿔도 이어지도록 서버에 둔다.
    val readingLevel: Int? = null,
)
