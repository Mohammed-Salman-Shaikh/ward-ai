package dev.ward.analysis.frontend.antlr.flow;

import dev.ward.analysis.frontend.antlr.javascript.JavaScriptLexer;

/** Handles the words of the token scan that start a function, a class or a declaration list. */
final class FlowWords {
  private final FlowTokens tokens;
  private final FlowTypes types;
  private final FlowState state;
  private final FlowBlanker blanker;

  FlowWords(
      final FlowTokens tokens,
      final FlowTypes types,
      final FlowState state,
      final FlowBlanker blanker
  ) {
    this.tokens = tokens;
    this.types = types;
    this.state = state;
    this.blanker = blanker;
  }

  int word(final int at) {
    if (tokens.is(blanker.previous(at), JavaScriptLexer.Dot)) {
      return at + 1;
    }
    final int type = tokens.type(at);
    if (type == JavaScriptLexer.Function_) {
      state.headers().headerPending(true);
    } else if (type == JavaScriptLexer.Class) {
      startClass(at);
    } else if (isDeclaration(type) && startsBinding(at + 1)) {
      state.declarations().startDeclaration();
    } else {
      return other(at);
    }
    return at + 1;
  }

  private int other(final int at) {
    if (state.headers().atClassHeader() && tokens.isText(at, "implements")) {
      return implementsClause(at);
    }
    if (state.declarations().atBinding() && tokens.word(at)) {
      state.declarations().bindingRead(at + 1);
    }
    return at + 1;
  }

  private static boolean isDeclaration(final int type) {
    return type == JavaScriptLexer.Const
        || type == JavaScriptLexer.Var
        || type == JavaScriptLexer.StrictLet
        || type == JavaScriptLexer.NonStrictLet;
  }

  private boolean startsBinding(final int at) {
    return tokens.word(at)
        || tokens.is(at, JavaScriptLexer.OpenBrace)
        || tokens.is(at, JavaScriptLexer.OpenBracket);
  }

  private void startClass(final int at) {
    if (tokens.word(at + 1) || tokens.is(at + 1, JavaScriptLexer.OpenBrace)) {
      state.headers().startClass();
    }
  }

  /** Blanks {@code implements A, B<T>} up to the class body. */
  private int implementsClause(final int at) {
    int end = types.type(at + 1, false);
    while (end > 0 && tokens.is(end, JavaScriptLexer.Comma)) {
      end = types.type(end + 1, false);
    }
    return end > 0 ? blanker.blankThrough(at, end) : at + 1;
  }
}
