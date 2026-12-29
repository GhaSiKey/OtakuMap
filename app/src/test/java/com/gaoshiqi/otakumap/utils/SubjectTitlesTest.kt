package com.gaoshiqi.otakumap.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class SubjectTitlesTest {
    @Test
    fun keepsDistinctNamesInOriginalOrderAndPreservesInternalSpaces() {
        assertEquals(SubjectTitles("A B", "译名"), subjectTitles(" A B\n", "　译名 "))
    }

    @Test
    fun dropsMissingBlankAndDuplicateTranslations() {
        for (translation in listOf(null, "", " \t　", "原名", " 原名　")) {
            assertEquals(SubjectTitles("原名", null), subjectTitles("　原名 ", translation))
        }
    }

    @Test
    fun fallsBackToTranslationOnlyOnceOrLeavesPrimaryForLocalizedFallback() {
        for (original in listOf(null, "", "　\n")) {
            assertEquals(SubjectTitles("译名", null), subjectTitles(original, " 译名 "))
            assertEquals(SubjectTitles("", null), subjectTitles(original, null))
        }
    }
}
