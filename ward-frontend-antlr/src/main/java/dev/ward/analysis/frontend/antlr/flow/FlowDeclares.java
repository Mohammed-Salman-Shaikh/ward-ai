package dev.ward.analysis.frontend.antlr.flow;

import dev.ward.analysis.frontend.antlr.javascript.JavaScriptLexer;
import java.util.Set;

/** The Flow {@code declare} statements: variables, functions, classes, modules and exports. */
final class FlowDeclares {
  private static final int NONE = -1;
  private static final String TYPE = "type";
  private static final Set<String> DECLARE_KINDS =
      Set.of(
          "var",
          "let",
          "const",
          "function",
          "class",
          "module",
          "export",
          TYPE,
          "opaque",
          "interface"
      );

  private final FlowTokens tokens;
  private final FlowTypes types;
  private final FlowTypeStatements typeStatements;

  FlowDeclares(
      final FlowTokens tokens,
      final FlowTypes types,
      final FlowTypeStatements typeStatements
  ) {
    this.tokens = tokens;
    this.types = types;
    this.typeStatements = typeStatements;
  }

  int declare(final int from) {
    if (!DECLARE_KINDS.contains(tokens.text(from + 1))) {
      return NONE;
    }
    int next = from + 1;
    if (tokens.isText(next, "export")) {
      next++;
      if (tokens.is(next, JavaScriptLexer.Default)) {
        next++;
      }
    }
    return declared(next);
  }

  private int declared(final int from) {
    return switch (tokens.text(from)) {
      case "var", "let", "const" -> variable(from);
      case "function" -> function(from);
      case "class" -> braced(from);
      case "module" -> module(from);
      case TYPE, "opaque", "interface" -> typeStatements.typeStatement(from, false);
      case "{", "*" -> tokens.is(from, JavaScriptLexer.OpenBrace)
          ? typeStatements.reExport(tokens.partner(from) + 1)
          : NONE;
      default -> types.type(from, false);
    };
  }

  private int variable(final int from) {
    final int name = from + 1;
    final int colon = name + 1;
    return tokens.word(name) && tokens.is(colon, JavaScriptLexer.Colon)
        ? types.type(colon + 1, false)
        : NONE;
  }

  private int function(final int from) {
    int next = from + 2;
    if (!tokens.word(from + 1)) {
      return NONE;
    }
    if (tokens.is(next, JavaScriptLexer.LessThan)) {
      next = types.list(next);
    }
    final int close = tokens.is(next, JavaScriptLexer.OpenParen) ? tokens.partner(next) : NONE;
    if (close < 0) {
      return NONE;
    }
    if (!tokens.is(close + 1, JavaScriptLexer.Colon)) {
      return close + 1;
    }
    final int end = types.type(close + 2, false);
    return end > 0 ? types.predicate(end) : NONE;
  }

  /** A class or interface-like body: everything up to the matching brace of the first {@code {}. */
  private int braced(final int from) {
    int next = from + 1;
    while (next < tokens.size() && !tokens.is(next, JavaScriptLexer.OpenBrace)) {
      final int jump = tokens.partner(next) > next ? tokens.partner(next) : next;
      next = jump + 1;
      if (tokens.is(next, JavaScriptLexer.SemiColon)) {
        return NONE;
      }
    }
    return tokens.is(next, JavaScriptLexer.OpenBrace) ? tokens.partner(next) + 1 : NONE;
  }

  private int module(final int from) {
    final int dot = from + 1;
    final int exports = dot + 1;
    final int colon = exports + 1;
    if (tokens.is(dot, JavaScriptLexer.Dot) && tokens.isText(exports, "exports")) {
      return tokens.is(colon, JavaScriptLexer.Colon) ? types.type(colon + 1, false) : NONE;
    }
    return braced(from);
  }
}
