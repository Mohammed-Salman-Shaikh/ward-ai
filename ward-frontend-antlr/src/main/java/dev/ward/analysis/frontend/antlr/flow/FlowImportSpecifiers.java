package dev.ward.analysis.frontend.antlr.flow;

import dev.ward.analysis.frontend.antlr.javascript.JavaScriptLexer;

/** Blanks the {@code type X} and {@code typeof X} specifiers of {@code import {...} from}. */
final class FlowImportSpecifiers {
  private final FlowTokens tokens;
  private final FlowBlanker blanker;

  FlowImportSpecifiers(final FlowTokens tokens, final FlowBlanker blanker) {
    this.tokens = tokens;
    this.blanker = blanker;
  }

  /** Blanks the typed specifiers of the {@code import} at {@code at}, if it has braces. */
  void blank(final int at) {
    final int open = braces(at);
    if (open < 0) {
      return;
    }
    final int close = tokens.partner(open);
    int index = open + 1;
    while (index < close) {
      final boolean typed =
          (tokens.isText(index, "type") || tokens.isText(index, "typeof"))
              && tokens.word(index + 1)
              && !tokens.isText(index + 1, "as");
      index = typed ? blankSpecifier(index) : afterComma(index, close);
    }
  }

  /** The index of the brace of {@code import {...}} or of {@code import Name, {...}}, or -1. */
  private int braces(final int at) {
    if (tokens.is(at + 1, JavaScriptLexer.OpenBrace)) {
      return at + 1;
    }
    final int comma = at + 2;
    final boolean afterDefault =
        tokens.word(at + 1)
            && tokens.is(comma, JavaScriptLexer.Comma)
            && tokens.is(comma + 1, JavaScriptLexer.OpenBrace);
    return afterDefault ? comma + 1 : -1;
  }

  private int blankSpecifier(final int start) {
    int end = start + 2;
    if (tokens.isText(end, "as") && tokens.word(end + 1)) {
      end += 2;
    }
    if (tokens.is(end, JavaScriptLexer.Comma)) {
      end++;
    } else if (tokens.is(start - 1, JavaScriptLexer.Comma)) {
      blanker.blank(start - 1, start);
    }
    blanker.blank(start, end);
    return end;
  }

  private int afterComma(final int from, final int close) {
    int index = from;
    while (index < close && !tokens.is(index, JavaScriptLexer.Comma)) {
      final int partner = tokens.partner(index);
      index = partner > index ? partner : index;
      index++;
    }
    return index + 1;
  }
}
