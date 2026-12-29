package com.imran.codebook.data

import com.imran.codebook.model.ChapterPage
import com.imran.codebook.model.LangId

object BookRepository {
    val allLanguages: List<LangId> = LangId.entries
    val allPages: List<ChapterPage> = CurriculumPart1.pages + CurriculumPart2.pages

    fun pagesFor(lang: LangId): List<ChapterPage> = allPages.filter { it.lang == lang }

    fun findPage(id: String): ChapterPage? = allPages.firstOrNull { it.id == id }

    fun search(query: String): List<ChapterPage> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return allPages
        return allPages.filter {
            it.titleHi.lowercase().contains(q) ||
                it.titleEn.lowercase().contains(q) ||
                it.lang.title.lowercase().contains(q) ||
                it.summaryHi.lowercase().contains(q) ||
                it.codeSnippet.lowercase().contains(q)
        }
    }
}
