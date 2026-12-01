package dev.ward.analysis.frontend.antlr.flow;

import dev.ward.analysis.frontend.antlr.javascript.JavaScriptLexer;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.Token;

/** Reads the code tokens of a source text with the JavaScript lexer, in Flow mode. */
final class FlowTokenReader {
  private static final Set<Integer> SKIPPED =
      Set.of(
          JavaScriptLexer.TemplateStringAtom,
          JavaScriptLexer.TemplateStringEscapeAtom,
          JavaScriptLexer.JsxText,
          JavaScriptLexer.HashBangLine
      );

  private static final Set<Integer> GREATER_RUNS =
      Set.of(
          JavaScriptLexer.RightShiftArithmetic,
          JavaScriptLexer.RightShiftLogical,
          JavaScriptLexer.GreaterThanEquals,
          JavaScriptLexer.RightShiftArithmeticAssign,
          JavaScriptLexer.RightShiftLogicalAssign
      );

  private FlowTokenReader() {}

  /** Reads the tokens, with JSX on and Flow type parameter lists kept out of JSX. */
  static List<FlowTokens.Tok> read(final String text) {
    final JavaScriptLexer lexer = new JavaScriptLexer(CharStreams.fromString(text));
    lexer.removeErrorListeners();
    lexer.setJsx(true);
    lexer.setFlow(true);
    final int[] offsets = codePointOffsets(text);
    final List<FlowTokens.Tok> tokens = new ArrayList<>();
    for (Token t = lexer.nextToken(); t.getType() != Token.EOF; t = lexer.nextToken()) {
      if (t.getChannel() == Token.DEFAULT_CHANNEL && !SKIPPED.contains(t.getType())) {
        add(offsets, tokens, t);
      }
    }
    return tokens;
  }

  private static void add(final int[] offsets, final List<FlowTokens.Tok> tokens, final Token t) {
    final int start = offsets[t.getStartIndex()];
    final int stop = offsets[t.getStopIndex() + 1];
    final String text = t.getText();
    if (!GREATER_RUNS.contains(t.getType())) {
      tokens.add(new FlowTokens.Tok(t.getType(), text, start, stop, t.getLine()));
      return;
    }
    for (int i = 0; i < text.length(); i++) {
      tokens.add(split(text, i, start, t.getLine()));
    }
  }

  private static FlowTokens.Tok split(
      final String text,
      final int i,
      final int start,
      final int line
  ) {
    final boolean greater = text.charAt(i) == '>';
    return new FlowTokens.Tok(
        greater ? JavaScriptLexer.MoreThan : JavaScriptLexer.Assign,
        text.substring(i, i + 1),
        start + i,
        start + i + 1,
        line
    );
  }

  /** Maps a code point index, which the lexer reports, to a UTF-16 offset. */
  private static int[] codePointOffsets(final String text) {
    final int points = text.codePointCount(0, text.length());
    final int[] offsets = new int[points + 1];
    int offset = 0;
    for (int i = 0; i < points; i++) {
      offsets[i] = offset;
      offset += Character.charCount(text.codePointAt(offset));
    }
    offsets[points] = offset;
    return offsets;
  }
}
