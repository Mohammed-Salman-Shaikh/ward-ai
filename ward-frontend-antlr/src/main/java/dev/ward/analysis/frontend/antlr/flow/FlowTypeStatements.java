package dev.ward.analysis.frontend.antlr.flow;

import dev.ward.analysis.frontend.antlr.javascript.JavaScriptLexer;

/** The Flow statements that declare a type: aliases, opaque types and interfaces. */
final class FlowTypeStatements {
  private static final int NONE = -1;
  private static final String TYPE = "type";

  private final FlowTokens tokens;
  private final FlowTypes types;

  FlowTypeStatements(final FlowTokens tokens, final FlowTypes types) {
    this.tokens = tokens;
    this.types = types;
  }

  /** {@code type A = T}, {@code type {A} from 'x'}, {@code opaque type A: S = T}, interfaces. */
  int typeStatement(final int from, final boolean exported) {
    return switch (tokens.text(from)) {
      case TYPE -> alias(from, exported);
      case "opaque" -> tokens.isText(from + 1, TYPE) ? opaque(from + 1) : NONE;
      default -> tokens.word(from + 1) ? interfaceBody(from + 1) : NONE;
    };
  }

  private int alias(final int from, final boolean exported) {
    final int next = from + 1;
    if (exported && tokens.is(next, JavaScriptLexer.OpenBrace)) {
      return reExport(tokens.partner(next) + 1);
    }
    if (exported && tokens.is(next, JavaScriptLexer.Multiply)) {
      return reExport(next + 1);
    }
    if (!tokens.word(next) || !tokens.sameLine(from, next)) {
      return NONE;
    }
    final int afterParams = tokens.is(next + 1, JavaScriptLexer.LessThan)
        ? types.list(next + 1)
        : next + 1;
    return tokens.is(afterParams, JavaScriptLexer.Assign)
        ? types.type(afterParams + 1, false)
        : NONE;
  }

  int reExport(final int after) {
    return tokens.isText(after, "from") && tokens.is(after + 1, JavaScriptLexer.StringLiteral)
        ? after + 2
        : after;
  }

  private int opaque(final int typeKeyword) {
    final int name = typeKeyword + 1;
    if (!tokens.word(name)) {
      return NONE;
    }
    int next = tokens.is(name + 1, JavaScriptLexer.LessThan) ? types.list(name + 1) : name + 1;
    if (next > 0 && tokens.is(next, JavaScriptLexer.Colon)) {
      next = types.type(next + 1, false);
    }
    if (next > 0 && tokens.is(next, JavaScriptLexer.Assign)) {
      next = types.type(next + 1, false);
    }
    return next;
  }

  private int interfaceBody(final int name) {
    int next = tokens.is(name + 1, JavaScriptLexer.LessThan) ? types.list(name + 1) : name + 1;
    if (next > 0 && tokens.is(next, JavaScriptLexer.Extends)) {
      next = types.type(next + 1, false);
      while (next > 0 && tokens.is(next, JavaScriptLexer.Comma)) {
        next = types.type(next + 1, false);
      }
    }
    return next > 0 && tokens.is(next, JavaScriptLexer.OpenBrace) ? tokens.partner(next) + 1 : NONE;
  }
}
