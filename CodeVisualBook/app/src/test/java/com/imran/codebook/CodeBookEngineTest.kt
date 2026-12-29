package com.imran.codebook

import com.imran.codebook.data.BookRepository
import com.imran.codebook.engine.CodeExperimentEngine
import com.imran.codebook.model.AnimKind
import com.imran.codebook.model.LangId
import com.imran.codebook.model.MixOperator
import com.imran.codebook.model.MixValueType
import com.imran.codebook.model.MixVerdict
import com.imran.codebook.model.ProgressState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeBookEngineTest {

    @Test
    fun curriculumCoversAll8LanguagesAnd56VisualPages() {
        assertEquals(8, BookRepository.allLanguages.size)
        assertEquals(56, BookRepository.allPages.size)
        BookRepository.allLanguages.forEach { lang ->
            val pages = BookRepository.pagesFor(lang)
            assertEquals("${lang.title} should have 7 chapters", 7, pages.size)
            assertTrue(pages.all { it.visualStepsHi.isNotEmpty() && it.presets.isNotEmpty() && it.codeSnippet.isNotBlank() })
        }
        // Every single animation kind is actively used across the curriculum
        val usedAnims = BookRepository.allPages.map { it.animKind }.toSet()
        assertEquals(AnimKind.entries.size, usedAnims.size)
    }

    @Test
    fun pythonStrictTypingAndStringRepeatAndErrors() {
        val strPlusInt = CodeExperimentEngine.evaluate(LangId.PYTHON, "5", MixValueType.STRING, MixOperator.PLUS, "5", MixValueType.INT)
        assertEquals(MixVerdict.ERROR, strPlusInt.verdict)

        val repeat = CodeExperimentEngine.evaluate(LangId.PYTHON, "Hi", MixValueType.STRING, MixOperator.MULTIPLY, "3", MixValueType.INT)
        assertEquals(MixVerdict.SUCCESS, repeat.verdict)
        assertEquals("\"HiHiHi\"", repeat.outputValue)

        val divZero = CodeExperimentEngine.evaluate(LangId.PYTHON, "10", MixValueType.INT, MixOperator.DIVIDE, "0", MixValueType.INT)
        assertEquals(MixVerdict.ERROR, divZero.verdict)

        val oob = CodeExperimentEngine.evaluate(LangId.PYTHON, "[1,2,3]", MixValueType.LIST, MixOperator.INDEX, "9", MixValueType.INT)
        assertEquals(MixVerdict.ERROR, oob.verdict)
    }

    @Test
    fun javascriptCoercionEqualityAndInfinity() {
        val strPlusInt = CodeExperimentEngine.evaluate(LangId.JAVASCRIPT, "5", MixValueType.STRING, MixOperator.PLUS, "5", MixValueType.INT)
        assertEquals(MixVerdict.WARNING, strPlusInt.verdict)
        assertEquals("\"55\"", strPlusInt.outputValue)

        val strMinusInt = CodeExperimentEngine.evaluate(LangId.JAVASCRIPT, "5", MixValueType.STRING, MixOperator.MINUS, "2", MixValueType.INT)
        assertEquals(MixVerdict.WARNING, strMinusInt.verdict)
        assertEquals("3", strMinusInt.outputValue)

        val looseEq = CodeExperimentEngine.evaluate(LangId.JAVASCRIPT, "5", MixValueType.INT, MixOperator.EQ, "5", MixValueType.STRING)
        assertEquals(MixVerdict.WARNING, looseEq.verdict)

        val strictEq = CodeExperimentEngine.evaluate(LangId.JAVASCRIPT, "5", MixValueType.INT, MixOperator.STRICT_EQ, "5", MixValueType.STRING)
        assertEquals(MixVerdict.SUCCESS, strictEq.verdict)
        assertEquals("false", strictEq.outputValue)

        val divZero = CodeExperimentEngine.evaluate(LangId.JAVASCRIPT, "10", MixValueType.INT, MixOperator.DIVIDE, "0", MixValueType.INT)
        assertEquals(MixVerdict.WARNING, divZero.verdict)
        assertEquals("Infinity", divZero.outputValue)
    }

    @Test
    fun kotlinJavaCppSqlAndProgressRules() {
        val ktNull = CodeExperimentEngine.evaluate(LangId.KOTLIN, "null", MixValueType.NULL, MixOperator.METHOD_LEN, "", MixValueType.STRING)
        assertEquals(MixVerdict.ERROR, ktNull.verdict)

        val jvTrunc = CodeExperimentEngine.evaluate(LangId.JAVA, "5", MixValueType.INT, MixOperator.DIVIDE, "2", MixValueType.INT)
        assertEquals(MixVerdict.WARNING, jvTrunc.verdict)
        assertEquals("2", jvTrunc.outputValue)

        val cppAscii = CodeExperimentEngine.evaluate(LangId.CPP, "A", MixValueType.CHAR, MixOperator.PLUS, "1", MixValueType.INT)
        assertEquals(MixVerdict.SUCCESS, cppAscii.verdict)
        assertTrue(cppAscii.outputValue.contains("'B'"))

        val cppOverflow = CodeExperimentEngine.evaluate(LangId.CPP, "[10,20,30]", MixValueType.LIST, MixOperator.INDEX, "5", MixValueType.INT)
        assertEquals(MixVerdict.ERROR, cppOverflow.verdict)
        assertTrue(cppOverflow.outputValue.contains("OVERFLOW"))

        val sqlNull = CodeExperimentEngine.evaluate(LangId.SQL, "null", MixValueType.NULL, MixOperator.EQ, "null", MixValueType.NULL)
        assertEquals(MixVerdict.WARNING, sqlNull.verdict)

        val prog = ProgressState(
            readPageIds = setOf("py_1", "py_2"),
            experimentsRun = 5,
            errorsDiscovered = 2,
            uniqueCombos = setOf("a", "b", "c")
        )
        assertEquals(2 * 25 + 5 * 10 + 2 * 15 + 3 * 5, prog.xp)
    }
}
