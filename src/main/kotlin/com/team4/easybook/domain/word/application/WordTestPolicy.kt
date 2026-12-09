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
 * - 판정: 점수 합산. 답과 가장 덜 어긋나는 레벨이 추천 레벨이다.
 *   (쉬운 단어를 건너뛰거나 어려운 단어 하나를 우연히 맞혀도 전체 판정이 무너지지 않는다)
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

    /**
     * 점수 합산: 후보 레벨마다 "어긋난 답"의 개수를 세고, 가장 적게 어긋나는 레벨을 고른다.
     * 어긋난 답 = (후보 레벨 이하인데 모른다고 한 단어) + (후보 레벨보다 높은데 안다고 한 단어).
     * 동점이면 높은 레벨을 택한다. 하나도 모르면 레벨 1.
     */
    fun estimateLevel(answers: List<WordAnswer>): LevelEstimate {
        require(answers.isNotEmpty()) { "단어 답변이 비어 있습니다." }

        if (answers.none { it.knows }) {
            return LevelEstimate(
                level = 1,
                explanation = "아는 단어가 없어 가장 쉬운 레벨 1(${levelName(1)})부터 추천합니다.",
            )
        }

        val candidates = answers.map { it.level }.distinct()
        val level = candidates.maxWith(
            compareBy<Int> { -mismatchCount(answers, it) }.thenBy { it }
        )
        val knownCount = answers.count { it.knows }
        return LevelEstimate(
            level = level,
            explanation = "${answers.size}개 중 ${knownCount}개를 알고 있고, 답과 가장 잘 맞는 " +
                "레벨 $level(${levelName(level)})로 판정됩니다.",
        )
    }

    private fun mismatchCount(answers: List<WordAnswer>, level: Int): Int =
        answers.count { (it.level <= level && !it.knows) || (it.level > level && it.knows) }
}
