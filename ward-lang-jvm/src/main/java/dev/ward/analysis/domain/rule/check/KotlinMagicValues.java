package dev.ward.analysis.domain.rule.check;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Set;

/** Reads the value of a Kotlin numeric literal, for {@link KotlinMagicNumberCheck}. */
final class KotlinMagicValues {
  private static final Set<BigDecimal> IGNORED =
      Set.of(BigDecimal.valueOf(-1), BigDecimal.ZERO, BigDecimal.ONE, BigDecimal.valueOf(2));
  private static final String HEX = "0x";
  private static final String BINARY = "0b";
  private static final String UNDERSCORE = "_";
  private static final String SUFFIXES = "lLfFdD";
  private static final int PREFIX_LENGTH = 2;
  private static final int RADIX_HEX = 16;
  private static final int RADIX_BINARY = 2;
  private static final String MINUS = "-";

  private KotlinMagicValues() {}

  /** Whether the literal text is a number other than -1, 0, 1 and 2. */
  static boolean isMagic(final String text) {
    final BigDecimal value = value(text);
    return value != null && !IGNORED.contains(value.stripTrailingZeros());
  }

  /** Returns the numeric value of a literal with its sign, or null when its form is unknown. */
  private static BigDecimal value(final String literal) {
    if (literal.startsWith(MINUS)) {
      final BigDecimal magnitude = value(literal.substring(MINUS.length()));
      return magnitude == null ? null : magnitude.negate();
    }
    final String text = literal.replace(UNDERSCORE, "");
    try {
      if (text.regionMatches(true, 0, HEX, 0, PREFIX_LENGTH)) {
        return integer(text.substring(PREFIX_LENGTH), RADIX_HEX);
      }
      if (text.regionMatches(true, 0, BINARY, 0, PREFIX_LENGTH)) {
        return integer(text.substring(PREFIX_LENGTH), RADIX_BINARY);
      }
      return new BigDecimal(stripSuffix(text));
    } catch (NumberFormatException malformed) {
      return null;
    }
  }

  /** Parses the digits of a hexadecimal or binary literal, whose letters are not suffixes. */
  private static BigDecimal integer(final String digits, final int radix) {
    final String body =
        digits.endsWith("L") || digits.endsWith("l")
            ? digits.substring(0, digits.length() - 1)
            : digits;
    return new BigDecimal(new BigInteger(body, radix));
  }

  private static String stripSuffix(final String text) {
    final int last = text.length() - 1;
    return last >= 0 && SUFFIXES.indexOf(text.charAt(last)) >= 0 ? text.substring(0, last) : text;
  }
}
