package dev.ward.analysis.frontend.antlr.flow;

import dev.ward.analysis.frontend.antlr.javascript.JavaScriptLexer;

/**
 * Finds where a Flow type ends. A type is never built: the stripper only needs the index of the
 * token after it, or -1 when the tokens are not a type.
 */
final class FlowTypes {
  private static final int NONE = -1;
  private static final int TYPE_ARGUMENT_STEP = 1;

  private final FlowTokens tokens;

  FlowTypes(final FlowTokens tokens) {
    this.tokens = tokens;
  }

  /**
   * Returns the index after the type that starts at {@code from}.
   *
   * @param from the index of the first token of the type
   * @param bare {@code true} when {@code A => B} must not be read as a function type, because the
   *     {@code =>} belongs to an arrow function whose return type this is
   * @return the index after the type, or -1
   */
  int type(final int from, final boolean bare) {
    int next = tokens.is(from, JavaScriptLexer.BitOr) ? from + 1 : from;
    next = intersection(next, bare);
    while (next > 0 && tokens.is(next, JavaScriptLexer.BitOr)) {
      next = intersection(next + 1, bare);
    }
    return next;
  }

  /**
   * Returns the index after the list {@code <...>} that starts at {@code from}: type arguments, or
   * type parameters with variance, bounds and defaults.
   *
   * @param from the index of the {@code <}
   * @return the index after the {@code >}, or -1
   */
  int list(final int from) {
    if (!tokens.is(from, JavaScriptLexer.LessThan)) {
      return NONE;
    }
    int next = from + 1;
    while (next > 0 && !tokens.is(next, JavaScriptLexer.MoreThan)) {
      next = listItem(next);
      if (next > 0 && tokens.is(next, JavaScriptLexer.Comma)) {
        next++;
      } else if (next > 0 && !tokens.is(next, JavaScriptLexer.MoreThan)) {
        return NONE;
      }
    }
    return next > 0 ? next + TYPE_ARGUMENT_STEP : NONE;
  }

  /**
   * Returns the index after a predicate {@code %checks} or {@code %checks(...)} at {@code from}, or
   * {@code from} itself when there is none.
   *
   * @param from the index after a return type
   * @return the index after the predicate
   */
  int predicate(final int from) {
    if (!tokens.is(from, JavaScriptLexer.Modulus) || !tokens.isText(from + 1, "checks")) {
      return from;
    }
    final int after = from + 2;
    return tokens.is(after, JavaScriptLexer.OpenParen) && tokens.partner(after) > 0
        ? tokens.partner(after) + 1
        : after;
  }

  private int listItem(final int from) {
    int next = from;
    if (tokens.is(next, JavaScriptLexer.Plus) || tokens.is(next, JavaScriptLexer.Minus)) {
      next++;
    }
    next = type(next, false);
    if (next > 0 && tokens.is(next, JavaScriptLexer.Colon)) {
      next = type(next + 1, false);
    }
    if (next > 0 && tokens.is(next, JavaScriptLexer.Assign)) {
      next = type(next + 1, false);
    }
    return next;
  }

  private int intersection(final int from, final boolean bare) {
    int next = from;
    if (tokens.is(next, JavaScriptLexer.BitAnd)) {
      next++;
    }
    next = prefix(next, bare);
    while (next > 0 && tokens.is(next, JavaScriptLexer.BitAnd)) {
      next = prefix(next + 1, bare);
    }
    return next;
  }

  private int prefix(final int from, final boolean bare) {
    if (tokens.is(from, JavaScriptLexer.QuestionMark)) {
      return prefix(from + 1, bare);
    }
    return postfix(from, bare);
  }

  private int postfix(final int from, final boolean bare) {
    int next = primary(from, bare);
    while (next > 0
        && tokens.is(next, JavaScriptLexer.OpenBracket)
        && tokens.sameLine(next - 1, next)) {
      next = tokens.is(next + 1, JavaScriptLexer.CloseBracket) ? next + 2 : after(next);
    }
    return next;
  }

  private int primary(final int from, final boolean bare) {
    final int type = tokens.type(from);
    return switch (type) {
      case JavaScriptLexer.OpenParen -> parenthesized(from);
      case JavaScriptLexer.LessThan -> genericFunction(from);
      case JavaScriptLexer.OpenBrace, JavaScriptLexer.OpenBracket -> after(from);
      case JavaScriptLexer.Multiply -> from + 1;
      case JavaScriptLexer.Minus -> literal(from + 1);
      default -> named(from, bare);
    };
  }

  private int after(final int open) {
    final int close = tokens.partner(open);
    return close > open ? close + 1 : NONE;
  }

  private int literal(final int from) {
    return isLiteral(from) ? from + 1 : NONE;
  }

  private boolean isLiteral(final int index) {
    final int type = tokens.type(index);
    return type == JavaScriptLexer.StringLiteral
        || type == JavaScriptLexer.DecimalLiteral
        || type == JavaScriptLexer.HexIntegerLiteral
        || type == JavaScriptLexer.OctalIntegerLiteral
        || type == JavaScriptLexer.BinaryIntegerLiteral
        || type == JavaScriptLexer.BigDecimalIntegerLiteral;
  }

  private int parenthesized(final int open) {
    final int close = tokens.partner(open);
    if (close < open) {
      return NONE;
    }
    if (tokens.is(close + 1, JavaScriptLexer.ARROW)) {
      return type(close + 2, false);
    }
    return type(open + 1, false) == close ? close + 1 : NONE;
  }

  private int genericFunction(final int from) {
    final int params = list(from);
    final int close = params > 0 ? tokens.partner(params) : NONE;
    if (!tokens.is(params, JavaScriptLexer.OpenParen) || close < 0) {
      return NONE;
    }
    return tokens.is(close + 1, JavaScriptLexer.ARROW) ? type(close + 2, false) : NONE;
  }

  private int named(final int from, final boolean bare) {
    if (isLiteral(from)) {
      return from + 1;
    }
    if (!tokens.word(from)) {
      return NONE;
    }
    if (tokens.isText(from, "interface") && tokens.is(from + 1, JavaScriptLexer.OpenBrace)) {
      return after(from + 1);
    }
    int next = from + 1;
    if (tokens.isText(from, "typeof") && tokens.word(next)) {
      next++;
    } while (tokens.is(next, JavaScriptLexer.Dot) && tokens.word(next + 1)) {
      next += 2;
    }
    if (tokens.is(next, JavaScriptLexer.LessThan) && tokens.sameLine(next - 1, next)) {
      next = list(next);
    }
    if (next > 0 && !bare && tokens.is(next, JavaScriptLexer.ARROW)) {
      return type(next + 1, false);
    }
    return next;
  }
}
