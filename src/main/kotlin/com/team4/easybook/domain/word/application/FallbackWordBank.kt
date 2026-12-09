package com.team4.easybook.domain.word.application

/**
 * 책에서 뽑은 단어가 부족한 레벨을 채우는 공통 단어 은행.
 *
 * 레벨 기준은 AI 서버(difficulty_levels)와 같다.
 * 1: 동화책 수준(초등 저학년) ... 4: 고등학생/일반 성인, 5: 전문가/학술.
 * 예전 프론트가 고정으로 보내던 9개 단어(한탄, 부귀, 폐단 ...)도 여기서 레벨을 찾을 수 있게 포함한다.
 */
object FallbackWordBank {
    val byLevel: Map<Int, List<String>> = mapOf(
        1 to listOf("구름", "친구", "학교", "사과", "뛰다", "예쁘다", "먹다"),
        2 to listOf("환경", "건강", "발명", "도서관", "약속", "정직", "관찰", "습관"),
        3 to listOf("경제", "광합성", "역사", "문화", "한탄", "파멸", "비유", "갈등"),
        4 to listOf("자본주의", "생태계", "헌법", "철학", "부귀", "폐단", "고뇌", "권세", "읊조리다", "모순"),
        5 to listOf("형이상학", "변증법", "실존주의", "인식론", "어폐", "각설하다", "지양", "관조"),
    )

    val all: List<String> = byLevel.values.flatten()

    private val levelByWord: Map<String, Int> =
        byLevel.flatMap { (level, words) -> words.map { it to level } }.toMap()

    fun levelOf(word: String): Int? = levelByWord[word]
}
