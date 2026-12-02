package dev.ward.analysis.frontend.antlr.flow;

import dev.ward.analysis.frontend.antlr.javascript.JavaScriptLexer;

/** The single-token and bracketed types of {@link FlowTypes}: names, literals, groups, objects. */
final class FlowTypePrimaries {
  private static final int NONE = -1;

  private final FlowTokens tokens;
  private final FlowTypes types;
  private final FlowKeywordTypes keywords;

  FlowTypePrimaries(final FlowTokens tokens, final FlowTypes types) {
    this.tokens = tokens;
    this.types = types;
    this.keywords = new FlowKeywordTypes(tokens, types);
  }

  int primary(final int from, final boolean bare) {
    final int type = tokens.type(from);
    return switch (type) {
      case JavaScriptLexer.OpenParen -> parenthesized(from, bare);
      case JavaScriptLexer.LessThan -> keywords.genericFunction(from);
      case JavaScriptLexer.OpenBrace, JavaScriptLexer.OpenBracket -> after(from);
      case JavaScriptLexer.Multiply -> from + 1;
      case JavaScriptLexer.Minus -> literal(from + 1);
      default -> named(from, bare);
    };
  }

  int after(final int open) {
    return keywords.after(open);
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

  /**
   * A group, or the parameters of a function type. In {@code bare} mode the {@code =>} after a
   * group belongs to an arrow function whose return type is this group.
   */
  private int parenthesized(final int open, final boolean bare) {
    final int close = tokens.partner(open);
    if (close < open) {
      return NONE;
    }
    final boolean group = types.type(open + 1, false) == close;
    if (tokens.is(close + 1, JavaScriptLexer.ARROW) && !(bare && group)) {
      return types.type(close + 2, false);
    }
    return group ? close + 1 : NONE;
  }

  private int named(final int from, final boolean bare) {
    if (isLiteral(from)) {
      return from + 1;
    }
    if (!tokens.word(from)) {
      return NONE;
    }
    final int special = keywords.keyword(from);
    if (special != NONE) {
      return special;
    }
    final int next = arguments(qualifiedEnd(from));
    if (next > 0 && !bare && tokens.is(next, JavaScriptLexer.ARROW)) {
      return types.type(next + 1, false);
    }
    return next;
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
