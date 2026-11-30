package dev.ward.analysis.frontend.antlr.swift;

import java.util.BitSet;
import org.antlr.v4.runtime.Token;

/**
 * The Unicode operator-head and operator-character sets of the Swift grammar, for {@link
 * SwiftSupport}. Adapted from the grammars-v4 swift3 grammar's support class (BSD-3-Clause, Terence
 * Parr).
 */
final class SwiftOperatorCharacters {
  /** Number of code points in the Basic Multilingual Plane, the size of the operator bitsets. */
  private static final int BMP_SIZE = 0x10000;

  /** Operator-head characters that are ASCII symbols. */
  private static final String OPERATOR_HEAD_CHARS = "/=-+!*%<>&|^~?";

  /**
   * Operator-head code point ranges as inclusive (first, last) pairs, from the Swift grammar's
   * {@code operator-head} rule.
   */
  private static final int[] OPERATOR_HEAD_RANGES = {
      0x00A1,
      0x00A7,
      0x00A9,
      0x00A9,
      0x00AB,
      0x00AB,
      0x00AC,
      0x00AC,
      0x00AE,
      0x00AE,
      0x00B0,
      0x00B1,
      0x00B6,
      0x00B6,
      0x00BB,
      0x00BB,
      0x00BF,
      0x00BF,
      0x00D7,
      0x00D7,
      0x00F7,
      0x00F7,
      0x2016,
      0x2017,
      0x2020,
      0x2027,
      0x2030,
      0x203E,
      0x2041,
      0x2053,
      0x2055,
      0x205E,
      0x2190,
      0x23FF,
      0x2500,
      0x2775,
      0x2794,
      0x2BFF,
      0x2E00,
      0x2E7F,
      0x3001,
      0x3003,
      0x3008,
      0x3030,
  };

  /**
   * Operator-character code point ranges as inclusive (first, last) pairs. The operator-head
   * characters are included separately. The Unicode ranges above U+FFFF are not included, because
   * Java characters are 16 bits wide.
   */
  private static final int[] OPERATOR_CHARACTER_RANGES = {
      0x0300,
      0x036F,
      0x1DC0,
      0x1DFF,
      0x20D0,
      0x20FF,
      0xFE00,
      0xFE0F,
      0xFE20,
      0xFE2F,
  };

  private static final BitSet OPERATOR_HEAD = new BitSet(BMP_SIZE);
  private static final BitSet OPERATOR_CHARACTER;
  static {
    for (final char c : OPERATOR_HEAD_CHARS.toCharArray()) {
      OPERATOR_HEAD.set(c);
    }
    setRanges(OPERATOR_HEAD, OPERATOR_HEAD_RANGES);

    // operator-character includes every operator-head
    OPERATOR_CHARACTER = (BitSet)OPERATOR_HEAD.clone();
    setRanges(OPERATOR_CHARACTER, OPERATOR_CHARACTER_RANGES);
  }

  private SwiftOperatorCharacters() {}

  /** Sets every code point from each inclusive (first, last) pair. */
  private static void setRanges(final BitSet set, final int... ranges) {
    for (int i = 0; i < ranges.length; i += 2) {
      set.set(ranges[i], ranges[i + 1] + 1);
    }
  }

  /** Tells whether the token is a single character that can start an operator. */
  static boolean isHead(final Token token) {
    return isCharacterFromSet(token, OPERATOR_HEAD);
  }

  /** Tells whether the token is a single character that can continue an operator. */
  static boolean isCharacter(final Token token) {
    return isCharacterFromSet(token, OPERATOR_CHARACTER);
  }

  private static boolean isCharacterFromSet(final Token token, final BitSet bitSet) {
    if (token.getType() == Token.EOF) {
      return false;
    }
    final String text = token.getText();
    final int codepoint = text.codePointAt(0);
    // a token of more than one character is not a single operator character
    return Character.charCount(codepoint) == text.length() && bitSet.get(codepoint);
  }
}
