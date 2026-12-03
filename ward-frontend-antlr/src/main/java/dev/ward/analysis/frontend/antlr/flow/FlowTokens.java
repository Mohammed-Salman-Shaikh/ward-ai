package dev.ward.analysis.frontend.antlr.flow;

import dev.ward.analysis.frontend.antlr.javascript.JavaScriptLexer;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import org.antlr.v4.runtime.Token;

/**
 * The code tokens of a source text, read by the JavaScript lexer, with the position of every
 * bracket's partner. Comments, whitespace, template text and JSX text are left out, and a run of
 * {@code >} characters is split so that {@code Array<Array<T>>} closes two lists.
 */
final class FlowTokens {
  static final Set<Integer> OPENERS =
      Set.of(
          JavaScriptLexer.OpenParen,
          JavaScriptLexer.OpenBracket,
          JavaScriptLexer.OpenBrace,
          JavaScriptLexer.TemplateStringStartExpression
      );

  static final Set<Integer> CLOSERS =
      Set.of(
          JavaScriptLexer.CloseParen,
          JavaScriptLexer.CloseBracket,
          JavaScriptLexer.CloseBrace,
          JavaScriptLexer.TemplateCloseBrace
      );

  /** Returned for an index outside the text, so a scan never needs a bounds check. */
  private static final Tok END = new Tok(Token.EOF, "", Integer.MAX_VALUE, Integer.MAX_VALUE, 0);

  private final List<Tok> tokens;
  private final int[] pairs;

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

  private FlowTokens(final List<Tok> tokens) {
    this.tokens = tokens;
    this.pairs = pair(tokens);
  }

  /**
   * Reads the code tokens of a text, with JSX on and Flow type parameter lists kept out of JSX.
   *
   * @param text the source text
   * @return its tokens
   */
  static FlowTokens of(final String text) {
    return new FlowTokens(FlowTokenReader.read(text));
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
    return index >= 0 && index < pairs.length ? pairs[index] : -1;
  }

  boolean sameLine(final int first, final int second) {
    return at(first).line() == at(second).line();
  }
}
