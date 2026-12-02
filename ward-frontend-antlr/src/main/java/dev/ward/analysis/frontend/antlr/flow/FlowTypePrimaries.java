package dev.ward.analysis.frontend.antlr.flow;

import dev.ward.analysis.frontend.antlr.javascript.JavaScriptLexer;

/** The single-token and bracketed types of {@link FlowTypes}: names, literals, groups, objects. */
final class FlowTypePrimaries {
  private static final int NONE = -1;

  private final FlowTokens tokens;
  private final FlowTypes types;

  FlowTypePrimaries(final FlowTokens tokens, final FlowTypes types) {
    this.tokens = tokens;
    this.types = types;
  }

  int primary(final int from, final boolean bare) {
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

  int after(final int open) {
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
      return types.type(close + 2, false);
    }
    return types.type(open + 1, false) == close ? close + 1 : NONE;
  }

  private int genericFunction(final int from) {
    final int params = tokens.is(from, JavaScriptLexer.LessThan) ? types.list(from) : from;
    final int close = params > 0 ? tokens.partner(params) : NONE;
    if (!tokens.is(params, JavaScriptLexer.OpenParen) || close < 0) {
      return NONE;
    }
    return tokens.is(close + 1, JavaScriptLexer.ARROW) ? types.type(close + 2, false) : NONE;
  }

  private int named(final int from, final boolean bare) {
    if (isLiteral(from)) {
      return from + 1;
    }
    if (!tokens.word(from)) {
      return NONE;
    }
    final int special = keyword(from);
    if (special != NONE) {
      return special;
    }
    final int next = arguments(qualifiedEnd(from));
    if (next > 0 && !bare && tokens.is(next, JavaScriptLexer.ARROW)) {
      return types.type(next + 1, false);
    }
    return next;
  }

  /** The types that start with a contextual word: {@code interface}, {@code component}, ... */
  private int keyword(final int from) {
    final boolean open =
        tokens.is(from + 1, JavaScriptLexer.OpenParen)
            || tokens.is(from + 1, JavaScriptLexer.LessThan);
    if (tokens.isText(from, "interface")) {
      return inlineInterface(from + 1);
    }
    if (tokens.isText(from, "component") && open) {
      return componentType(from + 1);
    }
    if (tokens.isText(from, "hook") && open) {
      return genericFunction(from + 1);
    }
    if (tokens.isText(from, "infer") && tokens.word(from + 1)) {
      return from + 2;
    }
    return NONE;
  }

  /** The body of {@code interface {...}} or {@code interface extends A, B {...}}. */
  private int inlineInterface(final int from) {
    int next = from;
    if (tokens.is(next, JavaScriptLexer.Extends)) {
      next = types.type(next + 1, false);
      while (next > 0 && tokens.is(next, JavaScriptLexer.Comma)) {
        next = types.type(next + 1, false);
      }
    }
    return next > 0 && tokens.is(next, JavaScriptLexer.OpenBrace) ? after(next) : NONE;
  }

  /** {@code component(...props: P) renders T}, with optional type parameters. */
  private int componentType(final int from) {
    final int params = tokens.is(from, JavaScriptLexer.LessThan) ? types.list(from) : from;
    if (params < 0 || !tokens.is(params, JavaScriptLexer.OpenParen)) {
      return NONE;
    }
    final int close = tokens.partner(params);
    if (close < 0) {
      return NONE;
    }
    final int renders = close + 1;
    if (!tokens.isText(renders, "renders")) {
      return renders;
    }
    final boolean marker =
        tokens.is(renders + 1, JavaScriptLexer.QuestionMark)
            || tokens.is(renders + 1, JavaScriptLexer.Multiply);
    return types.type(marker ? renders + 2 : renders + 1, false);
  }

  private int qualifiedEnd(final int from) {
    int next = from + 1;
    if (tokens.isText(from, "typeof") && tokens.word(next)) {
      next++;
    } while (tokens.is(next, JavaScriptLexer.Dot) && tokens.word(next + 1)) {
      next += 2;
    }
    return next;
  }

  private int arguments(final int next) {
    return tokens.is(next, JavaScriptLexer.LessThan) && tokens.sameLine(next - 1, next)
        ? types.list(next)
        : next;
  }
}
