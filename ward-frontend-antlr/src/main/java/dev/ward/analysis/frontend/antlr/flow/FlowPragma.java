package dev.ward.analysis.frontend.antlr.flow;

import java.util.regex.Pattern;

/** Finds the {@code @flow} pragma in the header comments of a file. */
final class FlowPragma {
  private static final Pattern PRAGMA = Pattern.compile("@flow(?![\\w-])");

  private FlowPragma() {}

  /** Tells whether a comment before the first code carries {@code @flow}. */
  static boolean marked(final String text) {
    int at = 0;
    while (true) {
      while (at < text.length() && Character.isWhitespace(text.charAt(at))) {
        at++;
      }
      final int end = headerEnd(text, at);
      if (end < 0) {
        return false;
      }
      if (PRAGMA.matcher(text).region(at, end).find()) {
        return true;
      }
      at = end;
    }
  }

  /** The end of the comment or hashbang line at {@code at}, or -1 when code starts there. */
  private static int headerEnd(final String text, final int at) {
    if (text.startsWith("//", at) || text.startsWith("#!", at)) {
      final int newline = text.indexOf('\n', at);
      return newline < 0 ? text.length() : newline;
    }
    if (text.startsWith("/*", at)) {
      final int close = text.indexOf("*/", at + 2);
      return close < 0 ? text.length() : close + 2;
    }
    return -1;
  }
}
