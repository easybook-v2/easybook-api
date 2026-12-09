package com.team4.easybook.domain.word.application

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.random.Random

class WordTestPolicyTest {

    private fun richPool(): List<LeveledWord> =
        (1..5).flatMap { level -> (1..6).map { LeveledWord("책단어${level}번${it}", level) } }

    private fun levelOf(word: String, pool: List<LeveledWord>): Int =
        pool.first { it.word == word }.level

    // ---- 단어 선택 ----

    @Test
    fun `책 단어가 충분하면 레벨별 정해진 개수만큼 책 단어에서 9개를 고른다`() {
        val pool = richPool()

        val words = WordTestPolicy.selectTestWords(pool, Random(1))

        assertEquals(WordTestPolicy.TEST_SIZE, words.size)
        assertEquals(words.size, words.toSet().size)
        val countByLevel = words.groupingBy { levelOf(it, pool) }.eachCount()
        assertEquals(mapOf(1 to 2, 2 to 2, 3 to 2, 4 to 2, 5 to 1), countByLevel)
    }

    @Test
    fun `책에 없는 레벨은 공통 단어 은행으로 채워서 항상 9개를 만든다`() {
        val pool = richPool().filter { it.level <= 2 }

        val words = WordTestPolicy.selectTestWords(pool, Random(1))

        assertEquals(WordTestPolicy.TEST_SIZE, words.size)
        assertEquals(words.size, words.toSet().size)
        val fromBank = words.mapNotNull { FallbackWordBank.levelOf(it) }
        assertEquals(5, fromBank.size)
        assertEquals(listOf(3, 3, 4, 4, 5), fromBank.sorted())
    }

    @Test
    fun `책 단어가 하나도 없으면 공통 단어 은행에서만 고른다`() {
        val words = WordTestPolicy.selectTestWords(emptyList(), Random(1))

        assertEquals(WordTestPolicy.TEST_SIZE, words.size)
        assertTrue(words.all { FallbackWordBank.levelOf(it) != null })
    }

    @Test
    fun `책 단어가 레벨 개수보다 적으면 모자란 만큼만 은행에서 채운다`() {
        val pool = listOf(LeveledWord("책단어", 3))

        val words = WordTestPolicy.selectTestWords(pool, Random(1))

        assertEquals(WordTestPolicy.TEST_SIZE, words.size)
        assertTrue("책단어" in words)
        assertEquals(1, words.count { it == "책단어" })
    }

    @Test
    fun `책에 있는 단어는 은행의 다른 레벨 자리에 다시 뽑지 않는다`() {
        // "한탄"은 은행에서는 레벨 3이지만 이 책에서는 레벨 1로 저장돼 있다.
        val pool = listOf(LeveledWord("한탄", 1))

        for (seed in 0..49) {
            val words = WordTestPolicy.selectTestWords(pool, Random(seed))

            assertEquals(WordTestPolicy.TEST_SIZE, words.size)
            val level3FromBank = words.count { it != "한탄" && FallbackWordBank.levelOf(it) == 3 }
            assertEquals(2, level3FromBank, "시드 $seed: 레벨 3 자리가 은행 단어로 채워져야 합니다")
        }
    }

    @Test
    fun `같은 시드면 같은 단어를 같은 순서로 고른다`() {
        val pool = richPool()

        assertEquals(
            WordTestPolicy.selectTestWords(pool, Random(42)),
            WordTestPolicy.selectTestWords(pool, Random(42)),
        )
    }

    @Test
    fun `입력 목록을 바꾸지 않는다`() {
        val pool = richPool()
        val snapshot = pool.toList()

        WordTestPolicy.selectTestWords(pool, Random(7))

        assertEquals(snapshot, pool)
    }

    // ---- 레벨 판정 ----

    private fun answers(vararg entries: Triple<Int, Int, Int>): List<WordAnswer> =
        // Triple(level, askedCount, knownCount)
        entries.flatMap { (level, asked, known) ->
            (1..asked).map { WordAnswer("w${level}_$it", it <= known, level) }
        }

    @Test
    fun `아무것도 모르면 레벨 1`() {
        val estimate = WordTestPolicy.estimateLevel(
            answers(Triple(1, 2, 0), Triple(2, 2, 0), Triple(3, 2, 0), Triple(4, 2, 0), Triple(5, 1, 0))
        )

        assertEquals(1, estimate.level)
    }

    @Test
    fun `전부 알면 레벨 5`() {
        val estimate = WordTestPolicy.estimateLevel(
            answers(Triple(1, 2, 2), Triple(2, 2, 2), Triple(3, 2, 2), Triple(4, 2, 2), Triple(5, 1, 1))
        )

        assertEquals(5, estimate.level)
    }

    @Test
    fun `쉬운 단어까지만 알면 거기까지로 판정한다`() {
        val estimate = WordTestPolicy.estimateLevel(
            answers(Triple(1, 2, 2), Triple(2, 2, 2), Triple(3, 2, 0), Triple(4, 2, 0), Triple(5, 1, 0))
        )

        assertEquals(2, estimate.level)
    }

    @Test
    fun `레벨별로 절반씩 알면 동점이라 높은 쪽으로 판정한다`() {
        val estimate = WordTestPolicy.estimateLevel(
            answers(Triple(1, 2, 2), Triple(2, 2, 1), Triple(3, 2, 1), Triple(4, 2, 0), Triple(5, 1, 0))
        )

        assertEquals(3, estimate.level)
    }

    @Test
    fun `쉬운 단어를 건너뛰고 어려운 단어를 많이 알면 점수가 높은 쪽으로 판정한다`() {
        // 예전 규칙은 레벨 3에서 멈춰 2로 판정했다. 9개 중 6개를 아는 사람이다.
        val estimate = WordTestPolicy.estimateLevel(
            answers(Triple(1, 2, 2), Triple(2, 2, 1), Triple(3, 2, 0), Triple(4, 2, 2), Triple(5, 1, 1))
        )

        assertEquals(5, estimate.level)
    }

    @Test
    fun `어려운 단어 하나만 우연히 알아도 올리지 않는다`() {
        val estimate = WordTestPolicy.estimateLevel(
            answers(Triple(1, 2, 2), Triple(2, 2, 2), Triple(3, 2, 0), Triple(4, 2, 0), Triple(5, 1, 1))
        )

        assertEquals(2, estimate.level)
    }

    @Test
    fun `레벨 4 단어 하나만 알면 근거가 부족해 레벨 1로 판정한다`() {
        val estimate = WordTestPolicy.estimateLevel(
            answers(Triple(1, 2, 0), Triple(2, 2, 0), Triple(3, 2, 0), Triple(4, 2, 1), Triple(5, 1, 0))
        )

        assertEquals(1, estimate.level)
    }

    @Test
    fun `쉬운 단어를 하나도 모르면 어려운 단어를 알아도 레벨 1로 판정한다`() {
        val estimate = WordTestPolicy.estimateLevel(
            answers(Triple(1, 2, 0), Triple(2, 2, 0), Triple(3, 2, 0), Triple(4, 2, 2), Triple(5, 1, 1))
        )

        assertEquals(1, estimate.level)
    }

    @Test
    fun `같은 답이면 항상 같은 레벨로 판정한다`() {
        val input = answers(Triple(1, 2, 2), Triple(2, 2, 1), Triple(3, 2, 1), Triple(4, 2, 1), Triple(5, 1, 0))

        assertEquals(WordTestPolicy.estimateLevel(input), WordTestPolicy.estimateLevel(input.reversed()))
    }

    @Test
    fun `출제되지 않은 레벨은 건너뛴다`() {
        val estimate = WordTestPolicy.estimateLevel(
            answers(Triple(1, 2, 2), Triple(3, 2, 2), Triple(5, 1, 1))
        )

        assertEquals(5, estimate.level)
    }

    @Test
    fun `판정 설명에 레벨과 레벨 이름이 들어간다`() {
        val estimate = WordTestPolicy.estimateLevel(
            answers(Triple(1, 2, 2), Triple(2, 2, 2), Triple(3, 2, 0))
        )

        assertEquals(
            "6개 단어 중 4개를 알고 계셔서 ${WordTestPolicy.levelName(2)}의 글이 가장 잘 맞습니다.",
            estimate.explanation,
        )
    }

    @Test
    fun `답변이 비어 있으면 거부한다`() {
        assertThrows<IllegalArgumentException> { WordTestPolicy.estimateLevel(emptyList()) }
    }

    // ---- 공통 단어 은행 ----

    @Test
    fun `공통 단어 은행은 모든 레벨에 단어가 충분하고 서로 겹치지 않는다`() {
        for (level in 1..5) {
            val words = FallbackWordBank.byLevel.getValue(level)
            assertTrue(words.size >= 4, "레벨 $level 단어가 부족합니다: ${words.size}")
        }
        val all = FallbackWordBank.byLevel.values.flatten()
        assertEquals(all.size, all.toSet().size)
    }

    @Test
    fun `기존 프론트의 고정 단어 9개도 은행에서 레벨을 찾을 수 있다`() {
        val legacy = listOf("한탄", "부귀", "폐단", "고뇌", "파멸", "읊조리다", "어폐", "권세", "각설하다")

        assertTrue(legacy.all { FallbackWordBank.levelOf(it) != null })
    }
}
