package dev.ward.analysis.frontend.antlr.flow;

import dev.ward.analysis.frontend.antlr.javascript.JavaScriptLexer;

/** The types of {@link FlowTypes} that start with a contextual word or a function signature. */
final class FlowKeywordTypes {
  private static final int NONE = -1;

  private final FlowTokens tokens;
  private final FlowTypes types;

  FlowKeywordTypes(final FlowTokens tokens, final FlowTypes types) {
    this.tokens = tokens;
    this.types = types;
  }

  /** The index after the bracket that closes the one at {@code open}, or -1. */
  int after(final int open) {
    final int close = tokens.partner(open);
    return close > open ? close + 1 : NONE;
  }

  /** A generic function type {@code <T>(x: T) => R}, or one without type parameters. */
  int genericFunction(final int from) {
    final int params = tokens.is(from, JavaScriptLexer.LessThan) ? types.list(from) : from;
    final int close = params > 0 ? tokens.partner(params) : NONE;
    if (!tokens.is(params, JavaScriptLexer.OpenParen) || close < 0) {
      return NONE;
    }
    return tokens.is(close + 1, JavaScriptLexer.ARROW) ? types.type(close + 2, false) : NONE;
  }

  /** The types that start with a contextual word: {@code interface}, {@code component}, ... */
  int keyword(final int from) {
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
}
