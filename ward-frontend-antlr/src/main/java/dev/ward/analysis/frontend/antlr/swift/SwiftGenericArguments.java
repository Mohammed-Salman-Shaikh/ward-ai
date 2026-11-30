package dev.ward.analysis.frontend.antlr.swift;

import java.util.Set;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.TokenStream;

/**
 * Tells whether the {@code <} at the next token opens generic arguments, as in {@code
 * TestObserver<Bool, Never>()}, by the rule of the Swift compiler: the tokens up to the matching
 * {@code >} can be types, and a token that cannot continue a comparison follows it. The scan stays
 * on the line of the {@code <}, so its cost is bounded by the line.
 */
final class SwiftGenericArguments {
  /** The punctuation that a list of types may hold besides names and nested angle brackets. */
  private static final Set<Integer> TYPE_PUNCTUATION =
      Set.of(
          SwiftParser.DOT,
          SwiftParser.COMMA,
          SwiftParser.LBRACK,
          SwiftParser.RBRACK,
          SwiftParser.LPAREN,
          SwiftParser.RPAREN,
          SwiftParser.COLON,
          SwiftParser.QUESTION,
          SwiftParser.BANG
      );

  /** The tokens after the {@code >} that make the angle brackets generic arguments. */
  private static final Set<Integer> FOLLOWERS =
      Set.of(
          SwiftParser.LPAREN,
          SwiftParser.DOT,
          SwiftParser.RPAREN,
          SwiftParser.RBRACK,
          SwiftParser.RCURLY,
          SwiftParser.COMMA,
          SwiftParser.SEMI,
          SwiftParser.COLON,
          Token.EOF
      );

  /** The offset of the first token after the {@code <}. */
  private static final int FIRST_INSIDE = 2;

  private SwiftGenericArguments() {}

  /**
   * Whether the next token is a {@code <}, attached to the name before it, that opens generic
   * arguments.
   *
   * @param tokens the tokens, positioned at the {@code <}
   * @return {@code true} when the angle brackets hold generic arguments
   */
  static boolean opens(final TokenStream tokens) {
    final Token open = tokens.LT(1);
    if (open.getType() != SwiftParser.LT || !SwiftLookahead.isAttached(tokens)) {
      return false;
    }
    final int close = matchingClose(tokens, open.getLine());
    return close > 0 && follows(tokens.LT(close + 1), open.getLine());
  }

  /** Returns the offset of the {@code >} that closes the {@code <}, or 0 when none can. */
  private static int matchingClose(final TokenStream tokens, final int line) {
    int depth = 1;
    int offset = FIRST_INSIDE;
    while (true) {
      final Token token = tokens.LT(offset);
      if (token.getType() == Token.EOF || token.getLine() != line) {
        return 0;
      }
      depth += nesting(tokens, offset);
      if (depth == 0) {
        return offset;
      }
      if (isArrow(tokens, offset)) {
        offset++;
      } else if (depth > 0 && !canBeInType(tokens, offset)) {
        return 0;
      }
      offset++;
    }
  }

  /** The change of depth at the token: one more at {@code <}, one less at {@code >}. */
  private static int nesting(final TokenStream tokens, final int offset) {
    final int type = tokens.LT(offset).getType();
    if (type == SwiftParser.LT) {
      return 1;
    }
    return type == SwiftParser.GT ? -1 : 0;
  }

  /** Whether the tokens at {@code offset} are the {@code ->} of a function type. */
  private static boolean isArrow(final TokenStream tokens, final int offset) {
    return tokens.LT(offset).getType() == SwiftParser.SUB
        && tokens.LT(offset + 1).getType() == SwiftParser.GT;
  }

  private static boolean canBeInType(final TokenStream tokens, final int offset) {
    final Token token = tokens.LT(offset);
    final int type = token.getType();
    if (type == SwiftParser.LT || type == SwiftParser.GT || TYPE_PUNCTUATION.contains(type)) {
      return true;
    }
    if (type == SwiftParser.AND) {
      return tokens.LT(offset + 1).getType() != SwiftParser.AND;
    }
    return isWord(token.getText());
  }

  private static boolean isWord(final String text) {
    final char first = text.charAt(0);
    return Character.isLetter(first) || first == '_' || first == '`';
  }

  private static boolean follows(final Token next, final int line) {
    return FOLLOWERS.contains(next.getType()) || next.getLine() != line;
  }
}
