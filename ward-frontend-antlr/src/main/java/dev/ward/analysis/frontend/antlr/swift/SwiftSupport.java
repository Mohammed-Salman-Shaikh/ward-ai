package dev.ward.analysis.frontend.antlr.swift;

import java.util.BitSet;
import org.antlr.v4.runtime.BufferedTokenStream;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.TokenStream;
import org.antlr.v4.runtime.misc.Interval;

/**
 * Swift-specific predicates for the Swift grammar: operator classification by Unicode range,
 * whitespace around operators, and statement separation. Adapted from the grammars-v4 swift3
 * grammar's support class (BSD-3-Clause, Terence Parr).
 */
public final class SwiftSupport {
  /** Number of 16-bit characters in the whitespace tables. */
  private static final int ASCII_SIZE = 255;

  private static final BitSet LEFT_WS = new BitSet(ASCII_SIZE);
  private static final BitSet RIGHT_WS = new BitSet(ASCII_SIZE);

  static {
    LEFT_WS.set(SwiftParser.WS);
    LEFT_WS.set(SwiftParser.LPAREN);
    LEFT_WS.set(SwiftParser.LBRACK);
    LEFT_WS.set(SwiftParser.LCURLY);
    LEFT_WS.set(SwiftParser.COMMA);
    LEFT_WS.set(SwiftParser.COLON);
    LEFT_WS.set(SwiftParser.SEMI);

    RIGHT_WS.set(SwiftParser.WS);
    RIGHT_WS.set(SwiftParser.RPAREN);
    RIGHT_WS.set(SwiftParser.RBRACK);
    RIGHT_WS.set(SwiftParser.RCURLY);
    RIGHT_WS.set(SwiftParser.COMMA);
    RIGHT_WS.set(SwiftParser.COLON);
    RIGHT_WS.set(SwiftParser.SEMI);
    RIGHT_WS.set(SwiftParser.Line_comment);
    RIGHT_WS.set(SwiftParser.Block_comment);
  }

  /** Prevents instantiation: this class only holds static helpers. */
  private SwiftSupport() {}

  /** Tells whether the token is a single character that can start an operator. */
  public static boolean isOperatorHead(final Token token) {
    return SwiftOperatorCharacters.isHead(token);
  }

  /** Tells whether the token is a single character that can continue an operator. */
  public static boolean isOperatorCharacter(final Token token) {
    return SwiftOperatorCharacters.isCharacter(token);
  }

  /** Tells whether an operator starts at the current position. */
  public static boolean isOpNext(final TokenStream tokens) {
    fillUp(tokens);
    final int stop = getLastOpTokenIndex(tokens);
    return stop != -1;
  }

  private static boolean continuesDotOperator(final Token next) {
    return next.getType() == SwiftParser.DOT || isOperatorCharacter(next);
  }

  /** Finds the stop token index of the next operator; returns -1 if there is no operator. */
  public static int getLastOpTokenIndex(final TokenStream tokens) {
    fillUp(tokens);
    int currentTokenIndex = tokens.index(); // current on-channel lookahead token index
    Token currentToken = tokens.get(currentTokenIndex);

    // operator → dot-operator-head­ dot-operator-characters
    if (currentToken.getType() == SwiftParser.DOT
        && continuesDotOperator(tokens.get(currentTokenIndex + 1))) {
      // dot-operator: a dot followed by dots or operator characters, such as "..", ".~" or ".+."
      currentTokenIndex += 2; // point at token after the dot and its first continuation
      currentToken = tokens.get(currentTokenIndex);

      // dot-operator-character → .­ | operator-character­
      while (currentToken.getType() == SwiftParser.DOT || isOperatorCharacter(currentToken)) {
        currentTokenIndex++;
        currentToken = tokens.get(currentTokenIndex);
      }
      return currentTokenIndex - 1;
    }

    // operator → operator-head­ operator-characters­?
    if (isOperatorHead(currentToken)) {
      while (isOperatorCharacter(currentToken)) {
        currentTokenIndex++;
        currentToken = tokens.get(currentTokenIndex);
      }
      return currentTokenIndex - 1;
    }
    return -1;
  }

  /**
   * "If an operator has whitespace around both sides or around neither side, it is treated as a
   * binary operator. As an example, the + operator in a+b and a + b is treated as a binary
   * operator."
   */
  public static boolean isBinaryOp(final TokenStream tokens) {
    fillUp(tokens);
    final int stop = getLastOpTokenIndex(tokens);
    final int start = tokens.index();
    // a lone `?` is reserved punctuation: the conditional operator, never a binary operator
    if (stop == -1 || stop == start && tokens.get(start).getType() == SwiftParser.QUESTION) {
      return false;
    }

    final Token prevToken = previousToken(tokens, start); // includes hidden-channel tokens
    final Token nextToken = tokens.get(stop + 1);
    final boolean prevIsWS = isLeftOperatorWS(prevToken);
    final boolean nextIsWS = isRightOperatorWS(nextToken);
    return prevIsWS && nextIsWS || !prevIsWS && !nextIsWS;
  }

  /**
   * "If an operator has whitespace on the left side only, it is treated as a prefix unary operator.
   * As an example, the ++ operator in a ++b is treated as a prefix unary operator."
   */
  public static boolean isPrefixOp(final TokenStream tokens) {
    fillUp(tokens);
    final int stop = getLastOpTokenIndex(tokens);
    if (stop == -1) {
      return false;
    }

    final int start = tokens.index();
    final Token prevToken = previousToken(tokens, start); // includes hidden-channel tokens
    final Token nextToken = tokens.get(stop + 1);
    final boolean prevIsWS = isLeftOperatorWS(prevToken);
    final boolean nextIsWS = isRightOperatorWS(nextToken);
    return prevIsWS && !nextIsWS;
  }

  /**
   * "If an operator has whitespace on the right side only, it is treated as a postfix unary
   * operator. As an example, the ++ operator in a++ b is treated as a postfix unary operator."
   *
   * <p>"If an operator has no whitespace on the left but is followed immediately by a dot (.), it
   * is treated as a postfix unary operator. As an example, the ++ operator in a++.b is treated as a
   * postfix unary operator (a++ .b rather than a ++ .b)."
   */
  public static boolean isPostfixOp(final TokenStream tokens) {
    fillUp(tokens);
    final int stop = getLastOpTokenIndex(tokens);
    if (stop == -1) {
      return false;
    }

    final int start = tokens.index();
    final Token prevToken = previousToken(tokens, start); // includes hidden-channel tokens
    final Token nextToken = tokens.get(stop + 1);
    final boolean prevIsWS = isLeftOperatorWS(prevToken);
    final boolean nextIsWS = isRightOperatorWS(nextToken);
    final int next = nextToken.getType();
    // `value?[...]` and `value?.name` continue the expression after the optional chain, and
    // `handler?()` and `handler!()` call it
    return !prevIsWS
        && (nextIsWS
            || next == SwiftParser.DOT
            || next == SwiftParser.LBRACK
            || next == SwiftParser.LPAREN && isChainMark(tokens.get(start), start == stop));
  }

  /** Whether {@code token} is a lone {@code ?} or {@code !}, the marks of an optional chain. */
  private static boolean isChainMark(final Token token, final boolean lone) {
    return lone
        && (token.getType() == SwiftParser.QUESTION || token.getType() == SwiftParser.BANG);
  }

  /** Tells whether the operator at the current position has the given text. */
  public static boolean isOperator(final TokenStream tokens, final String op) {
    fillUp(tokens);
    final int stop = getLastOpTokenIndex(tokens);
    if (stop == -1) {
      return false;
    }

    final int start = tokens.index();
    final String text = tokens.getText(Interval.of(start, stop));
    return text.equals(op);
  }

  /**
   * Tells whether a token counts as whitespace on the left of an operator. The start of the input
   * counts as whitespace, so an operator at the very beginning is a prefix operator.
   */
  public static boolean isLeftOperatorWS(final Token t) {
    return t == null || LEFT_WS.get(t.getType());
  }

  /** Returns the token before {@code start}, or {@code null} at the start of the input. */
  private static Token previousToken(final TokenStream tokens, final int start) {
    return start > 0 ? tokens.get(start - 1) : null;
  }

  /**
   * Tells whether a token counts as whitespace on the right of an operator; the end of input
   * counts.
   */
  public static boolean isRightOperatorWS(final Token t) {
    return t.getType() == Token.EOF || RIGHT_WS.get(t.getType());
  }

  /**
   * Tells whether a newline or a semicolon separates the previous statement from the current one.
   */
  public static boolean isSeparatedStatement(
      final TokenStream tokens,
      final int indexOfPreviousStatement
  ) {
    fillUp(tokens);
    int indexFrom = indexOfPreviousStatement - 1;
    final int indexTo = tokens.index() - 1;

    // Stupid check for new line and semicolon, can be optimized
    if (indexFrom < 0) {
      return true;
    } while (indexFrom >= 0 && tokens.get(indexFrom).getChannel() == Token.HIDDEN_CHANNEL) {
      indexFrom--;
    }
    final String between = tokens.getText(Interval.of(indexFrom, indexTo));
    return between.contains("\n") || between.contains(";");
  }

  /** Reads the stream to its end, so that the lookahead the predicates use is available. */
  public static void fillUp(final TokenStream tokens) {
    // fill() returns at once when the end was already read; LA(k) in a loop walked the whole
    // stream on every predicate, which made a long file take minutes (#567)
    if (tokens instanceof BufferedTokenStream buffered) {
      buffered.fill();
    }
  }
}
