package dev.ward.analysis.frontend.antlr.flow;

/**
 * The output text of {@link FlowStripper}: blanks token ranges, keeps every line break, and
 * remembers which tokens are gone.
 */
final class FlowBlanker {
  private final char[] out;
  private final FlowTokens tokens;
  private final boolean[] skipped;

  FlowBlanker(final String text, final FlowTokens tokens) {
    this.out = text.toCharArray();
    this.tokens = tokens;
    this.skipped = new boolean[tokens.size()];
  }

  /** The text with everything blanked so far. */
  String result() {
    return new String(out);
  }

  /** Writes {@code replacement} over the characters that start at {@code start}. */
  void overwrite(final int start, final String replacement) {
    replacement.getChars(0, replacement.length(), out, start);
  }

  /** Tells whether the character at {@code offset} is a space or a tab, so it can be replaced. */
  boolean isBlank(final int offset) {
    return offset >= 0 && offset < out.length && (out[offset] == ' ' || out[offset] == '\t');
  }

  /** The index of the closest token before {@code at} that was not blanked, or -1. */
  int previous(final int at) {
    int index = at - 1;
    while (index >= 0 && skipped[index]) {
      index--;
    }
    return index;
  }

  /** Blanks the tokens {@code [from, to)} and keeps every line break. */
  void blank(final int from, final int to) {
    if (to <= from) {
      return;
    }
    final int start = tokens.at(from).start();
    final int stop = tokens.at(to - 1).stop();
    for (int i = start; i < stop; i++) {
      if (!isLineBreak(out[i])) {
        out[i] = ' ';
      }
    }
    for (int i = from; i < to && i < skipped.length; i++) {
      skipped[i] = true;
    }
  }

  /** Blanks the tokens {@code [from, end)} and returns {@code end}. */
  int blankThrough(final int from, final int end) {
    blank(from, end);
    return end;
  }

  private static boolean isLineBreak(final char c) {
    return c == '\n' || c == '\r' || c == ' ' || c == ' ';
  }
}
