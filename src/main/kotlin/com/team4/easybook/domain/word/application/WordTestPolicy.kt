package com.team4.easybook.domain.word.application

import kotlin.random.Random

/** 책(또는 공통 은행)에 있는 단어와 그 난이도 레벨(1~5). */
data class LeveledWord(val word: String, val level: Int)

/** 사용자의 답변: 이 단어를 아는지, 그리고 이 단어의 레벨. */
data class WordAnswer(val word: String, val knows: Boolean, val level: Int)

data class LevelEstimate(val level: Int, val explanation: String)

/**
 * 어휘 테스트의 규칙. LLM 없이 결정적으로 동작한다.
 *
 * - 출제: 레벨별로 정해진 개수(합계 9개)를 책 단어에서 뽑고, 모자라면 공통 단어 은행으로 채운다.
 * - 판정: 쉬운 레벨부터 차례로 보면서 "그 레벨 단어를 절반 이상 알면" 통과.
 *   처음 탈락한 레벨 직전까지가 추천 레벨이다. (어려운 단어 하나만 아는 경우를 걸러낸다)
 */
object WordTestPolicy {
    const val TEST_SIZE = 9

    /** 레벨별 출제 개수. 합계가 TEST_SIZE. */
    val LEVEL_QUOTA: Map<Int, Int> = mapOf(1 to 2, 2 to 2, 3 to 2, 4 to 2, 5 to 1)

    private val LEVEL_NAMES = mapOf(
        1 to "동화책 수준",
        2 to "초등 고학년 수준",
        3 to "중학생 수준",
        4 to "고등학생/일반 성인 수준",
        5 to "원문 수준",
    )

    fun levelName(level: Int): String = LEVEL_NAMES[level] ?: "레벨 $level"

    fun selectTestWords(bookWords: List<LeveledWord>, random: Random = Random.Default): List<String> {
        // 책에 있는 단어는 책이 정한 레벨만 따른다. (은행의 다른 레벨 자리에 다시 뽑으면 판정과 출제 레벨이 어긋난다)
        val bookWordSet = bookWords.map { it.word }.toSet()
        val picked = LEVEL_QUOTA.flatMap { (level, quota) ->
            val fromBook = bookWords.filter { it.level == level }.map { it.word }.distinct().shuffled(random)
            val fromBank = FallbackWordBank.byLevel[level].orEmpty().filter { it !in bookWordSet }.shuffled(random)
            (fromBook + fromBank).take(quota)
        }.distinct()

        if (picked.size >= TEST_SIZE) return picked.shuffled(random)

        // 레벨 사이에 같은 단어가 겹쳐 모자라는 드문 경우: 남은 단어로 채운다.
        val spare = (bookWords.map { it.word } + FallbackWordBank.all)
            .distinct()
            .filter { it !in picked }
            .shuffled(random)
        return (picked + spare.take(TEST_SIZE - picked.size)).shuffled(random)
    }

    fun estimateLevel(answers: List<WordAnswer>): LevelEstimate {
        require(answers.isNotEmpty()) { "단어 답변이 비어 있습니다." }

        val byLevel = answers.groupBy { it.level }
        val passedLevels = byLevel.keys.sorted().takeWhile { level ->
            val levelAnswers = byLevel.getValue(level)
            levelAnswers.count { it.knows } * 2 >= levelAnswers.size
        }

        val level = passedLevels.lastOrNull()
            ?: return LevelEstimate(
                level = 1,
                explanation = "쉬운 단어도 절반 미만이라 가장 쉬운 레벨 1(${levelName(1)})부터 추천합니다.",
            )
        return LevelEstimate(
            level = level,
            explanation = "레벨 $level 단어까지 절반 이상 알고 있어 레벨 $level(${levelName(level)})로 판정됩니다.",
        )
    }
}
