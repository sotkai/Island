package dev.sotkai.island;

import java.math.BigDecimal;
import java.math.MathContext;

/** Four operations, grouping and calculator-style percentages. Never evaluates user code. */
final class Calculator {
    private static final MathContext PRECISION = MathContext.DECIMAL64;
    private final String input;
    private int pos;

    private Calculator(String expression) {
        input = expression.replace(',', '.').replace('×', '*').replace('÷', '/').replace('−', '-');
    }

    static String evaluate(String expression) {
        if (expression.isEmpty() || expression.length() > 100) throw new IllegalArgumentException();
        Calculator parser = new Calculator(expression);
        BigDecimal value = parser.sum();
        if (parser.pos != parser.input.length()) throw new IllegalArgumentException();
        String result = value.stripTrailingZeros().toPlainString();
        if (result.length() > 80) throw new ArithmeticException();
        return result.replace('.', ',');
    }

    private boolean take(char expected) {
        if (pos >= input.length() || input.charAt(pos) != expected) return false;
        pos++;
        return true;
    }

    private BigDecimal sum() {
        BigDecimal value = product(null);
        while (pos < input.length()) {
            if (take('+')) value = value.add(product(value), PRECISION);
            else if (take('-')) value = value.subtract(product(value), PRECISION);
            else break;
        }
        return value;
    }

    private BigDecimal product(BigDecimal base) {
        BigDecimal value = atom(base);
        while (pos < input.length()) {
            if (take('*')) value = value.multiply(atom(null), PRECISION);
            else if (take('/')) value = value.divide(atom(null), PRECISION);
            else break;
        }
        return value;
    }

    private BigDecimal atom(BigDecimal base) {
        boolean negative = take('-');
        BigDecimal value;
        if (take('(')) {
            value = sum();
            if (!take(')')) throw new IllegalArgumentException();
        } else {
            int start = pos;
            while (pos < input.length() && (Character.isDigit(input.charAt(pos))
                    || input.charAt(pos) == '.')) pos++;
            if (pos == start) throw new IllegalArgumentException();
            value = new BigDecimal(input.substring(start, pos), PRECISION);
        }
        if (take('%')) {
            value = value.movePointLeft(2);
            if (base != null) value = value.multiply(base, PRECISION);
        }
        return negative ? value.negate() : value;
    }
}
