package dev.ward.analysis.frontend.antlr.flow;

import dev.ward.analysis.frontend.antlr.javascript.JavaScriptLexer;

/**
 * Finds the statements that only exist in Flow: type aliases, opaque types, interfaces, {@code
 * declare} forms and type-only imports and exports. Each method returns the index after the
 * statement, or -1 when the tokens are not that statement.
 */
final class FlowStatements {
  private static final int NONE = -1;
  private static final String TYPE = "type";

  private final FlowTokens tokens;
  private final FlowTypeStatements typeStatements;
  private final FlowDeclares declares;

  FlowStatements(final FlowTokens tokens, final FlowTypes types) {
    this.tokens = tokens;
    this.typeStatements = new FlowTypeStatements(tokens, types);
    this.declares = new FlowDeclares(tokens, types, typeStatements);
  }

  /** Tells whether a Flow-only statement starts at {@code from}, and where it ends. */
  int statement(final int from) {
    final int end =
        switch (tokens.text(from)) {
          case TYPE, "opaque", "interface" -> typeStatements.typeStatement(from, false);
          case "declare" -> declares.declare(from);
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

  /** Tells whether the {@code hook} declaration header starts at {@code from}. */
  boolean isHook(final int from) {
    return tokens.isText(from, "hook")
        && tokens.word(from + 1)
        && tokens.sameLine(from, from + 1)
        && (tokens.is(from + 2, JavaScriptLexer.OpenParen)
            || tokens.is(from + 2, JavaScriptLexer.LessThan));
  }

  private int exportedType(final int from) {
    final int kind = from + 1;
    final boolean typeLike =
        tokens.isText(kind, TYPE) && !tokens.is(kind + 1, JavaScriptLexer.Assign)
            || tokens.isText(kind, "opaque") && tokens.isText(kind + 1, TYPE)
            || tokens.isText(kind, "interface") && tokens.word(kind + 1);
    return typeLike ? typeStatements.typeStatement(kind, true) : NONE;
  }

  /** {@code import type ...} and {@code import typeof ...}, through the module string. */
  private int typeImport(final int from) {
    final int kind = from + 1;
    final boolean typeOnly = tokens.isText(kind, TYPE) || tokens.isText(kind, "typeof");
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
