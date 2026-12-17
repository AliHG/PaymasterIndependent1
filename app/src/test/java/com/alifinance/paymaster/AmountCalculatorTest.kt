package com.alifinance.paymaster

import com.alifinance.paymaster.domain.AmountCalculator
import com.alifinance.paymaster.domain.AmountCalculator.DIVIDE
import com.alifinance.paymaster.domain.AmountCalculator.MINUS
import com.alifinance.paymaster.domain.AmountCalculator.PLUS
import com.alifinance.paymaster.domain.AmountCalculator.TIMES
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AmountCalculatorTest {
    private fun eval(s: String) = AmountCalculator.evaluate(s)?.let { AmountCalculator.format(it) }

    @Test fun precedenceAndExactDecimals() {
        assertEquals("15", eval("12${PLUS}3"))
        assertEquals("18", eval("12${PLUS}3${TIMES}2"))
        assertEquals("0.3", eval("0.1${PLUS}0.2"))
        assertEquals("7.5", eval("10${MINUS}5${DIVIDE}2"))
        assertEquals("250.5", eval("250.50"))
        assertEquals("-2", eval("1${MINUS}3"))
    }

    @Test fun divisionKeepsTwelveDigits() {
        assertEquals(BigDecimal("33.333333333333"), AmountCalculator.evaluate("100${DIVIDE}3"))
    }

    @Test fun invalidInputGivesNull() {
        assertNull(AmountCalculator.evaluate(""))
        assertNull(AmountCalculator.evaluate("5${PLUS}"))
        assertNull(AmountCalculator.evaluate("${TIMES}5"))
        assertNull(AmountCalculator.evaluate("5${DIVIDE}0"))
        assertNull(AmountCalculator.evaluate("abc"))
        assertNull(AmountCalculator.evaluate("1..2"))
    }

    @Test fun keypadEditing() {
        var t = ""
        for (k in "0") t = AmountCalculator.press(t, k)
        t = AmountCalculator.press(t, '5')
        assertEquals("5", t) // a leading zero is replaced
        t = AmountCalculator.press(t, '.')
        t = AmountCalculator.press(t, '.')
        assertEquals("5.", t) // one decimal point per number
        t = AmountCalculator.press(t, PLUS)
        assertEquals("5$PLUS", t) // a trailing point is dropped before an operator
        t = AmountCalculator.press(t, TIMES)
        assertEquals("5$TIMES", t) // a second operator replaces the first
        t = AmountCalculator.press(t, '.')
        assertEquals("5${TIMES}0.", t)
        assertEquals("5${TIMES}0", AmountCalculator.backspace(t))
        assertEquals("", AmountCalculator.press("", PLUS))
        assertTrue(AmountCalculator.isExpression("5${PLUS}1"))
        assertFalse(AmountCalculator.isExpression("12.5"))
    }
}
