package dev.ward.analysis.domain.swift;

import java.util.Locale;
import java.util.Set;

/** Reads the value of a Swift numeric literal the way {@code Double(_:)} does. */
final class SwiftMagicNumbers {
  private static final int HEX_RADIX = 16;
  private static final String HEX_PREFIX = "0x";

  private SwiftMagicNumbers() {}

  /**
   * Returns whether the literal is a number that is not in {@code allowed}. A binary or octal
   * literal, which {@code Double(_:)} cannot read, is never reported.
   *
   * @param text the literal as written, without a sign
   * @param allowed the numbers that are never reported
   */
  static boolean isMagic(final String text, final Set<Double> allowed) {
    final Double value = value(text.replace("_", "").toLowerCase(Locale.ROOT));
    return value != null && !allowed.contains(value);
  }

  private static Double value(final String text) {
    try {
      if (text.startsWith(HEX_PREFIX) && !text.contains("p")) {
        return (double) Long.parseUnsignedLong(text.substring(HEX_PREFIX.length()), HEX_RADIX);
      }
      return text.startsWith("0b") || text.startsWith("0o") ? null : Double.valueOf(text);
    } catch (NumberFormatException unreadable) {
      return null;
    }
  }
}
