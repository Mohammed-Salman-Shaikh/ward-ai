package dev.ward.analysis.frontend.antlr.flow;

import dev.ward.analysis.frontend.antlr.javascript.JavaScriptLexer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.Token;

/**
 * The code tokens of a source text, read by the JavaScript lexer, with the position of every
 * bracket's partner. Comments, whitespace, template text and JSX text are left out, and a run of
 * {@code >} characters is split so that {@code Array<Array<T>>} closes two lists.
 */
final class FlowTokens {
  /** Returned for an index outside the text, so a scan never needs a bounds check. */
  private static final Tok END = new Tok(Token.EOF, "", Integer.MAX_VALUE, Integer.MAX_VALUE, 0);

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

  private static final Set<Integer> OPENERS =
      Set.of(
          JavaScriptLexer.OpenParen,
          JavaScriptLexer.OpenBracket,
          JavaScriptLexer.OpenBrace,
          JavaScriptLexer.TemplateStringStartExpression
      );

  private static final Set<Integer> CLOSERS =
      Set.of(
          JavaScriptLexer.CloseParen,
          JavaScriptLexer.CloseBracket,
          JavaScriptLexer.CloseBrace,
          JavaScriptLexer.TemplateCloseBrace
      );

  /**
   * One code token.
   *
   * @param type the lexer token type
   * @param text the token text
   * @param start the offset of its first character, in UTF-16 units
   * @param stop the offset after its last character, in UTF-16 units
   * @param line the 1-based line it starts on
   */
  record Tok(int type, String text, int start, int stop, int line) {}

  private final List<Tok> tokens;
  private final int[] partner;

  private FlowTokens(final List<Tok> tokens) {
    this.tokens = tokens;
    this.partner = pair(tokens);
  }

  /**
   * Reads the code tokens of a text, with JSX on and Flow type parameter lists kept out of JSX.
   *
   * @param text the source text
   * @return its tokens
   */
  static FlowTokens of(final String text) {
    final JavaScriptLexer lexer = new JavaScriptLexer(CharStreams.fromString(text));
    lexer.removeErrorListeners();
    lexer.setJsx(true);
    lexer.setFlow(true);
    final int[] offsets = codePointOffsets(text);
    final List<Tok> tokens = new ArrayList<>();
    for (Token t = lexer.nextToken(); t.getType() != Token.EOF; t = lexer.nextToken()) {
      if (t.getChannel() == Token.DEFAULT_CHANNEL && !SKIPPED.contains(t.getType())) {
        add(tokens, t, offsets);
      }
    }
    return new FlowTokens(tokens);
  }

  private static void add(final List<Tok> tokens, final Token t, final int[] offsets) {
    final int start = offsets[t.getStartIndex()];
    final int stop = offsets[t.getStopIndex() + 1];
    final String text = t.getText();
    if (!GREATER_RUNS.contains(t.getType())) {
      tokens.add(new Tok(t.getType(), text, start, stop, t.getLine()));
      return;
    }
    for (int i = 0; i < text.length(); i++) {
      final boolean greater = text.charAt(i) == '>';
      tokens.add(
          new Tok(
              greater ? JavaScriptLexer.MoreThan : JavaScriptLexer.Assign,
              text.substring(i, i + 1),
              start + i,
              start + i + 1,
              t.getLine()
          )
      );
    }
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

  private static int[] pair(final List<Tok> tokens) {
    final int[] partner = new int[tokens.size()];
    Arrays.fill(partner, -1);
    final Deque<Integer> open = new ArrayDeque<>();
    for (int i = 0; i < tokens.size(); i++) {
      final int type = tokens.get(i).type();
      if (OPENERS.contains(type)) {
        open.push(i);
      } else if (CLOSERS.contains(type) && !open.isEmpty()) {
        final int opener = open.pop();
        partner[opener] = i;
        partner[i] = opener;
      }
    }
    return partner;
  }

  int size() {
    return tokens.size();
  }

  Tok at(final int index) {
    return index >= 0 && index < tokens.size() ? tokens.get(index) : END;
  }

  int type(final int index) {
    return at(index).type();
  }

  String text(final int index) {
    return at(index).text();
  }

  boolean is(final int index, final int type) {
    return type(index) == type;
  }

  boolean isText(final int index, final String text) {
    return at(index).text().equals(text);
  }

  /** Tells whether the token is a name or a keyword, which a type may start with. */
  boolean word(final int index) {
    final Tok tok = at(index);
    if (tok.text().isEmpty() || tok.type() == JavaScriptLexer.JsxIdentifier) {
      return false;
    }
    final int first = tok.text().codePointAt(0);
    return Character.isLetter(first) || first == '$' || first == '_';
  }

  /** The index of the bracket that closes, or opens, this one; -1 for another token. */
  int partner(final int index) {
    return index >= 0 && index < partner.length ? partner[index] : -1;
  }

  boolean sameLine(final int first, final int second) {
    return at(first).line() == at(second).line();
  }
}
