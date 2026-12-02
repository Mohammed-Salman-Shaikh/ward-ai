package dev.ward.analysis.frontend.antlr.flow;

import dev.ward.analysis.frontend.antlr.javascript.JavaScriptLexer;
import java.util.Set;

/**
 * Opens and closes the brackets of the token scan: tells a parameter list, a call, a cast, a class
 * body and an object apart, and blanks what follows a parameter list.
 */
final class FlowBrackets {
  private static final int ROOT_DEPTH = 1;

  /** Token types after which a {@code (} or {@code <} continues an expression. */
  private static final Set<Integer> OPERANDS =
      Set.of(
          JavaScriptLexer.Identifier,
          JavaScriptLexer.CloseParen,
          JavaScriptLexer.CloseBracket,
          JavaScriptLexer.This,
          JavaScriptLexer.Super,
          JavaScriptLexer.MoreThan,
          JavaScriptLexer.As,
          JavaScriptLexer.From,
          JavaScriptLexer.Of,
          JavaScriptLexer.StringLiteral,
          JavaScriptLexer.DecimalLiteral,
          JavaScriptLexer.NullLiteral,
          JavaScriptLexer.BooleanLiteral,
          JavaScriptLexer.BackTick
      );

  private final FlowTokens tokens;
  private final FlowTypes types;
  private final FlowState state;
  private final FlowBlanker blanker;

  FlowBrackets(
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

  int open(final int at) {
    final int type = tokens.type(at);
    final FlowFrame frame =
        switch (type) {
          case JavaScriptLexer.OpenParen -> parenFrame(at);
          case JavaScriptLexer.OpenBrace -> braceFrame(at);
          default -> FlowFrame.of(FlowFrame.Kind.OTHER);
        };
    final boolean pattern =
        type == JavaScriptLexer.OpenBrace || type == JavaScriptLexer.OpenBracket;
    if (pattern && state.declarations().atBinding()) {
      state.declarations().bindingRead(tokens.partner(at) + 1);
    }
    state.frames().push(frame);
    return at + 1;
  }

  int close(final int at) {
    if (state.frames().depth() <= ROOT_DEPTH) {
      return at + 1;
    }
    final FlowFrame frame = state.frames().pop();
    if (state.declarations().declaring() && state.frames().depth() < state.declarations().declDepth()) {
      state.declarations().declaring(false);
    }
    return frame.kind() == FlowFrame.Kind.PARAMS ? afterParameters(at, frame) : at + 1;
  }

  private FlowFrame braceFrame(final int at) {
    if (opensSpecifiers(blanker.previous(at))) {
      return FlowFrame.of(FlowFrame.Kind.SPECIFIERS);
    }
    if (state.headers().atClassHeader()) {
      state.headers().classPending(false);
      return FlowFrame.of(FlowFrame.Kind.CLASS);
    }
    return FlowFrame.of(FlowFrame.Kind.BRACE);
  }

  /** The braces of {@code import {a as b}} and {@code export {a as b}}, where {@code as} renames. */
  private boolean opensSpecifiers(final int previous) {
    return tokens.is(previous, JavaScriptLexer.Import)
        || tokens.is(previous, JavaScriptLexer.Export)
        || tokens.is(previous, JavaScriptLexer.Comma)
        && tokens.is(previous - 2, JavaScriptLexer.Import);
  }

  private FlowFrame parenFrame(final int at) {
    final int previous = blanker.previous(at);
    if (state.headers().headerPending()) {
      final boolean component = state.headers().componentPending();
      state.headers().headerPending(false);
      state.headers().componentPending(false);
      return new FlowFrame(FlowFrame.Kind.PARAMS, false, component);
    }
    if (isMethod(at, previous)) {
      return FlowFrame.of(FlowFrame.Kind.PARAMS);
    }
    if (!isOperand(previous) && isArrow(at)) {
      return new FlowFrame(FlowFrame.Kind.PARAMS, true, false);
    }
    final boolean call =
        isOperand(previous) || tokens.is(previous, JavaScriptLexer.QuestionMarkDot);
    return FlowFrame.of(call ? FlowFrame.Kind.CALL : FlowFrame.Kind.PAREN);
  }

  private boolean isOperand(final int index) {
    return index >= 0 && OPERANDS.contains(tokens.type(index));
  }

  /** A method head in a class or object: {@code name(...) {} }, {@code [key](...): T {}}. */
  private boolean isMethod(final int at, final int previous) {
    final FlowFrame.Kind kind = state.frames().top().kind();
    final boolean named =
        tokens.is(previous, JavaScriptLexer.Identifier)
            || tokens.is(previous, JavaScriptLexer.CloseBracket);
    if (previous < 0 || !named || kind != FlowFrame.Kind.CLASS && kind != FlowFrame.Kind.BRACE) {
      return false;
    }
    final int after = tokens.partner(at) + 1;
    if (tokens.is(after, JavaScriptLexer.OpenBrace)) {
      return true;
    }
    if (!tokens.is(after, JavaScriptLexer.Colon)) {
      return false;
    }
    final int end = types.returnType(after + 1, false);
    return end > 0 && tokens.is(end, JavaScriptLexer.OpenBrace);
  }

  /** Tells whether the parentheses at {@code at} are arrow parameters, with or without a type. */
  private boolean isArrow(final int at) {
    final int close = tokens.partner(at);
    if (close < at) {
      return false;
    }
    if (tokens.is(close + 1, JavaScriptLexer.ARROW)) {
      return true;
    }
    if (!tokens.is(close + 1, JavaScriptLexer.Colon)) {
      return false;
    }
    final int end = types.returnType(close + 2, true);
    return end > 0 && tokens.is(end, JavaScriptLexer.ARROW);
  }

  /** Blanks the return type, the predicate and the {@code renders} clause after a parameters. */
  private int afterParameters(final int close, final FlowFrame frame) {
    final int next = close + 1;
    if (tokens.is(next, JavaScriptLexer.Colon)) {
      final int end = types.returnType(next + 1, frame.arrow());
      return end > 0 ? blanker.blankThrough(next, end) : next;
    }
    if (frame.component() && tokens.isText(next, "renders")) {
      final boolean marker =
          tokens.is(next + 1, JavaScriptLexer.QuestionMark)
              || tokens.is(next + 1, JavaScriptLexer.Multiply);
      final int end = types.type(marker ? next + 2 : next + 1, false);
      return end > 0 ? blanker.blankThrough(next, end) : next;
    }
    return next;
  }
}
