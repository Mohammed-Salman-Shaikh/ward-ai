package dev.ward.analysis.frontend.antlr.flow;

import dev.ward.analysis.frontend.antlr.javascript.JavaScriptLexer;

/** Handles the punctuation of the token scan that starts or ends Flow syntax: {@code : ? < + -}. */
final class FlowMarks {
  private final FlowTokens tokens;
  private final FlowTypes types;
  private final FlowState state;
  private final FlowBlanker blanker;

  FlowMarks(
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

  int colon(final int at) {
    if (at == state.declarations().annotationAt()) {
      return annotation(at);
    }
    final int previous = blanker.previous(at);
    if (previous >= 0 && tokens.type(previous) == JavaScriptLexer.JsxIdentifier) {
      return at + 1;
    }
    final FlowFrame frame = state.frames().top();
    if (frame.ternaries() > 0) {
      frame.closeTernary();
      return at + 1;
    }
    final boolean typed =
        frame.kind() == FlowFrame.Kind.PARAMS
            || frame.kind() == FlowFrame.Kind.PAREN
            || frame.kind() == FlowFrame.Kind.CLASS
            && (tokens.word(previous) || tokens.is(previous, JavaScriptLexer.CloseBracket));
    return typed ? annotation(at) : at + 1;
  }

  int question(final int at) {
    final FlowFrame frame = state.frames().top();
    if (frame.kind() == FlowFrame.Kind.PARAMS && tokens.is(at + 1, JavaScriptLexer.Colon)) {
      blanker.blank(at, at + 1);
    } else {
      frame.openTernary();
    }
    return at + 1;
  }

  int lessThan(final int at) {
    final int end = types.list(at);
    if (end <= 0) {
      return at + 1;
    }
    final boolean parameters = tokens.is(end, JavaScriptLexer.OpenParen);
    if (state.headers().headerPending() || state.headers().atClassHeader() || parameters) {
      return blanker.blankThrough(at, end);
    }
    return at + 1;
  }

  /** {@code as} renames a component prop, is a cast after a value, and renames in specifiers. */
  int as(final int at) {
    final FlowFrame frame = state.frames().top();
    final int previous = blanker.previous(at);
    if (previous < 0 || frame.kind() == FlowFrame.Kind.SPECIFIERS) {
      return at + 1;
    }
    if (frame.kind() == FlowFrame.Kind.PARAMS && frame.component()) {
      blanker.blank(previous, at + 1);
      return at + 1;
    }
    final int end = tokens.is(previous, JavaScriptLexer.Multiply) ? -1 : types.type(at + 1, false);
    if (end > 0) {
      parenthesize(previous, at);
    }
    return end > 0 ? blanker.blankThrough(at, end) : at + 1;
  }

  /**
   * Keeps a cast visible as a non-name expression, like the parentheses of {@code (x: T)}: a name
   * or member path before {@code as} gets a {@code (} and {@code )} in the blanks around it, when
   * both exist. Without them the cast would leave a bare {@code x}, and {@code x = x as T} would
   * read as a self-assignment.
   */
  private void parenthesize(final int last, final int as) {
    if (!tokens.is(last, JavaScriptLexer.Identifier)) {
      return;
    }
    int first = last;
    while (tokens.is(first - 1, JavaScriptLexer.Dot) && tokens.word(first - 2)) {
      first -= 2;
    }
    final int open = tokens.at(first).start() - 1;
    final int close = tokens.at(last).stop();
    if (close < tokens.at(as).start() && blanker.isBlank(open) && blanker.isBlank(close)) {
      blanker.overwrite(open, "(");
      blanker.overwrite(close, ")");
    }
  }

  /** A {@code +} or {@code -} before a class property name is its variance. */
  int variance(final int at) {
    final FlowFrame frame = state.frames().top();
    if (frame.kind() == FlowFrame.Kind.CLASS
        && frame.ternaries() == 0
        && tokens.word(at + 1)
        && tokens.is(at + 2, JavaScriptLexer.Colon)) {
      blanker.blank(at, at + 1);
    }
    return at + 1;
  }

  int separator(final int at) {
    if (state.declarations().inDeclarationList()) {
      if (tokens.is(at, JavaScriptLexer.Comma)) {
        state.declarations().expectBinding(true);
      } else {
        state.declarations().declaring(false);
      }
    }
    return at + 1;
  }

  private int annotation(final int colon) {
    final int end = types.type(colon + 1, false);
    return end > 0 ? blanker.blankThrough(colon, end) : colon + 1;
  }
}
