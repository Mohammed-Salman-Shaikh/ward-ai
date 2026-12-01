package dev.ward.analysis.frontend.antlr.flow;

import dev.ward.analysis.frontend.antlr.javascript.JavaScriptLexer;
import java.util.Set;

/**
 * Finds the statements that only exist in Flow: type aliases, opaque types, interfaces, {@code
 * declare} forms and type-only imports and exports. Each method returns the index after the
 * statement, or -1 when the tokens are not that statement.
 */
final class FlowStatements {
  private static final int NONE = -1;
  private static final Set<String> DECLARE_KINDS =
      Set.of(
          "var",
          "let",
          "const",
          "function",
          "class",
          "module",
          "export",
          "type",
          "opaque",
          "interface"
      );

  private final FlowTokens tokens;
  private final FlowTypes types;

  FlowStatements(final FlowTokens tokens, final FlowTypes types) {
    this.tokens = tokens;
    this.types = types;
  }

  /** Tells whether a Flow-only statement starts at {@code from}, and where it ends. */
  int statement(final int from) {
    final int end =
        switch (tokens.text(from)) {
          case "type", "opaque", "interface" -> typeStatement(from, false);
          case "declare" -> declare(from);
          case "export" -> exportedType(from);
          case "import" -> typeImport(from);
          default -> NONE;
        };
    if (end <= 0) {
      return NONE;
    }
    return tokens.is(end, JavaScriptLexer.SemiColon) ? end + 1 : end;
  }

  /** Tells whether the {@code component} declaration header starts at {@code from}. */
  boolean isComponent(final int from) {
    return tokens.isText(from, "component")
        && tokens.word(from + 1)
        && (tokens.is(from + 2, JavaScriptLexer.OpenParen)
            || tokens.is(from + 2, JavaScriptLexer.LessThan));
  }

  private int exportedType(final int from) {
    final int kind = from + 1;
    final boolean typeLike =
        tokens.isText(kind, "type") && !tokens.is(kind + 1, JavaScriptLexer.Assign)
            || tokens.isText(kind, "opaque") && tokens.isText(kind + 1, "type")
            || tokens.isText(kind, "interface") && tokens.word(kind + 1);
    return typeLike ? typeStatement(kind, true) : NONE;
  }

  /** {@code type A = T}, {@code type {A} from 'x'}, {@code opaque type A: S = T}, interfaces. */
  private int typeStatement(final int from, final boolean exported) {
    return switch (tokens.text(from)) {
      case "type" -> alias(from, exported);
      case "opaque" -> tokens.isText(from + 1, "type") ? opaque(from + 1) : NONE;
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
    final int afterParams = tokens.is(next + 1, JavaScriptLexer.LessThan) ? types.list(
        next + 1
    ) : next + 1;
    return tokens.is(afterParams, JavaScriptLexer.Assign) ? types.type(
        afterParams + 1,
        false
    ) : NONE;
  }

  private int reExport(final int after) {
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

  private int declare(final int from) {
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
      case "type", "opaque", "interface" -> typeStatement(from, false);
      case "{", "*" -> tokens.is(from, JavaScriptLexer.OpenBrace) ? reExport(
          tokens.partner(from) + 1
      ) : NONE;
      default -> types.type(from, false);
    };
  }

  private int variable(final int from) {
    return tokens.word(from + 1) && tokens.is(from + 2, JavaScriptLexer.Colon)
        ? types.type(from + 3, false)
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
    if (tokens.is(from + 1, JavaScriptLexer.Dot) && tokens.isText(from + 2, "exports")) {
      return tokens.is(from + 3, JavaScriptLexer.Colon) ? types.type(from + 4, false) : NONE;
    }
    return braced(from);
  }

  /** {@code import type ...} and {@code import typeof ...}, through the module string. */
  private int typeImport(final int from) {
    final int kind = from + 1;
    final boolean typeOnly = tokens.isText(kind, "type") || tokens.isText(kind, "typeof");
    final boolean defaultNamedType =
        tokens.isText(kind + 1, "from") && tokens.is(kind + 2, JavaScriptLexer.StringLiteral);
    if (!typeOnly || defaultNamedType) {
      return NONE;
    }
    int next = kind + 1;
    while (next < tokens.size() && !tokens.is(next, JavaScriptLexer.StringLiteral)) {
      next++;
    }
    return next < tokens.size() ? next + 1 : NONE;
  }
}
