package dev.sotkai.island;

import org.junit.Test;
import static org.junit.Assert.*;

public class CalculatorTest {
    @Test public void operatorsAndRelativePercent() {
        assertEquals("230", Calculator.evaluate("200+15%"));
        assertEquals("170", Calculator.evaluate("200-15%"));
        assertEquals("1,5", Calculator.evaluate("10×15%"));
        assertEquals("50", Calculator.evaluate("2+6×8"));
        assertEquals("-0,25", Calculator.evaluate("−(6,5-6)÷2"));
        assertEquals("0,3", Calculator.evaluate("0.1+0.2"));
    }

    @Test public void neverExecutesTokensOrAcceptsTrailingJunk() {
        for (String bad : new String[]{"1÷0", "3+()", ".", "2×", "(.5", "3a", "2)3", "sin(70)"}) {
            try {
                Calculator.evaluate(bad);
                fail("accepted " + bad);
            } catch (ArithmeticException | IllegalArgumentException expected) { }
        }
    }
}
