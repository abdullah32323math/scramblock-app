package com.scramblock.app.unlock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class HardUninstallTest {
    private val passage = "brumo taVek sorna"

    @Test fun rightLettersOneAtATime() {
        var typed = ""
        for (c in passage) {
            val (keep, why) = checkHardTyping(passage, typed + c)
            assertNull(why); typed = keep
        }
        assertEquals(passage, typed)
    }

    @Test fun wholeWordFromTheKeyboardIsFine() {
        val (keep, why) = checkHardTyping(passage, "brumo taVek")
        assertNull(why); assertEquals("brumo taVek", keep)
    }

    @Test fun wrongLetterRestarts() {
        val (keep, why) = checkHardTyping(passage, "brux")
        assertEquals("", keep); assertTrue(why!!.contains("wrong character"))
    }

    @Test fun wrongCaseRestartsAndSaysCapitalsCount() {
        val (keep, why) = checkHardTyping(passage, "brumo tav")
        assertEquals("", keep); assertTrue(why!!.contains("Capitals count"))
    }

    @Test fun missingSpaceRestarts() {
        val (keep, why) = checkHardTyping(passage, "brumot")
        assertEquals("", keep); assertTrue(why!!.contains("space"))
    }

    @Test fun extraSpaceRestarts() {
        val (keep, why) = checkHardTyping(passage, "bru m")
        assertEquals("", keep); assertTrue(why!!.contains("space"))
    }

    @Test fun deletingCorrectLettersIsFine() {
        val (keep, why) = checkHardTyping(passage, "brum")
        assertNull(why); assertEquals("brum", keep)
    }

    @Test fun curlyApostropheCountsAsPlain() {
        val p = "tav'ek sor!"
        val (keep, why) = checkHardTyping(p, "tav\u2019e")
        assertNull(why); assertEquals("tav'e", keep)
    }

    @Test fun wrongMarkSaysWhichWasNeeded() {
        val (keep, why) = checkHardTyping("sorna! kesto", "sorna?")
        assertEquals("", keep); assertTrue(why!!.contains("\"!\""))
    }

    @Test fun doubleSpaceFullStopIsExplained() {
        val (keep, why) = checkHardTyping("sorna kesto", "sorna. ")
        assertEquals("", keep); assertTrue(why!!.contains("full stop"))
    }

    @Test fun textHasTheRightShape() {
        for (n in listOf(6, 15, 30)) repeat(300) { seed ->
            val t = newHardUninstallText(n, Random(seed))
            assertEquals(n, t.split(' ').size)
            assertTrue(!t.contains("  ") && t == t.trim())
            assertTrue(t.none { it == 'I' || it == 'L' || it.isDigit() })
            assertTrue(t.contains('\'') && t.contains('!') && t.contains('?'))
            assertTrue(t.any { it.isUpperCase() } && t.any { it.isLowerCase() })
            // Marks never start a word, and ! or ? only end one.
            for (w in t.split(' ')) {
                assertTrue(w.first().isLetter())
                assertTrue(w.dropLast(1).none { it == '!' || it == '?' })
                assertTrue(w.count { it == '\'' } <= 1)
            }
            // Every character is one that plain typing accepts.
            var typed = ""
            for (c in t) { val (k, why) = checkHardTyping(t, typed + c); assertNull(why); typed = k }
            assertEquals(t, typed)
        }
    }
}
