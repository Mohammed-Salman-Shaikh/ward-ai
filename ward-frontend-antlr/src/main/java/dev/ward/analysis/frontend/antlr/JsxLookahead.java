package dev.ward.analysis.frontend.antlr;

import org.antlr.v4.runtime.IntStream;

/**
 * Looks past a {@code <} to tell a JSX element from a less-than sign or a TypeScript type parameter
 * list. Shared by the TypeScript and JavaScript lexers, which both call it from their predicates.
 */
public final class JsxLookahead {
  private static final int FIRST = 1;
  private static final int GREATER_THAN = '>';
  private static final int COMMA = ',';
  private static final int OPEN_PAREN = '(';
  private static final int CLOSE_PAREN = ')';
  private static final int EOF = -1;
  private static final String EXTENDS = "extends";

  private JsxLookahead() {}

  /**
   * Tells whether the input after a {@code <} starts a JSX element: a tag name, or {@code >} for a
   * fragment. A generic arrow function's type parameters such as {@code <T,>} or {@code <T extends
   * U>} are not JSX.
   *
   * @param input the characters, with the {@code <} already consumed
   * @return {@code true} if a JSX element starts at that {@code <}
   */
  public static boolean startsElement(final IntStream input) {
    final int next = input.LA(FIRST);
    return next == GREATER_THAN || isNameStart(next) && !isTypeParameterList(input);
  }

  /**
   * Tells whether the input after a {@code <} is a Flow type parameter list: a name followed by a
   * bound, a default, a comma or {@code extends}, or a name and {@code >} directly before a
   * parenthesis, as in {@code <T>(x) => x}.
   *
   * @param input the characters, with the {@code <} already consumed
   * @return {@code true} if Flow type parameters start at that {@code <}
   */
  public static boolean startsFlowTypeParameters(final IntStream input) {
    int offset = FIRST;
    while (isNamePart(input.LA(offset))) {
      offset++;
    } while (isSpace(input.LA(offset))) {
      offset++;
    }
    final int next = input.LA(offset);
    if (next == GREATER_THAN) {
      offset++;
      while (isSpace(input.LA(offset))) {
        offset++;
      }
      return input.LA(offset) == OPEN_PAREN && parametersEndInArrow(input, offset);
    }
    return next == ':' || next == '=' || next == COMMA || startsWordAt(input, offset, EXTENDS);
  }

  /**
   * Tells whether the parenthesis at {@code open} closes in front of {@code =>} or a {@code :}
   * return type, as the parameters of a generic arrow function do. JSX text such as {@code
   * <p>(loading)</p>} does not.
   */
  private static boolean parametersEndInArrow(final IntStream input, final int open) {
    int depth = 0;
    int offset = open;
    for (int c = input.LA(offset); c != EOF; c = input.LA(++offset)) {
      depth += c == OPEN_PAREN ? 1 : 0;
      depth -= c == CLOSE_PAREN ? 1 : 0;
      if (depth == 0) {
        break;
      }
    }
    offset++;
    while (isSpace(input.LA(offset))) {
      offset++;
    }
    return input.LA(offset) == ':' || input.LA(offset) == '=' && input.LA(offset + 1) == '>';
  }

  private static boolean isTypeParameterList(final IntStream input) {
    int offset = FIRST;
    while (isNamePart(input.LA(offset))) {
      offset++;
    } while (isSpace(input.LA(offset))) {
      offset++;
    }
    return input.LA(offset) == COMMA || startsWordAt(input, offset, EXTENDS);
  }

  private static boolean startsWordAt(final IntStream input, final int offset, final String word) {
    for (int i = 0; i < word.length(); i++) {
      if (input.LA(offset + i) != word.charAt(i)) {
        return false;
      }
    }
    return !isNamePart(input.LA(offset + word.length()));
  }

  private static boolean isNameStart(final int c) {
    return Character.isLetter(c) || c == '$' || c == '_';
  }

  private static boolean isNamePart(final int c) {
    return isNameStart(c) || Character.isDigit(c) || c == '-';
  }

  private static boolean isSpace(final int c) {
    return c == ' ' || c == '\t' || c == '\n' || c == '\r';
  }
}
