package dev.ward.analysis.frontend.antlr.flow;

import dev.ward.analysis.frontend.antlr.javascript.JavaScriptLexer;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Set;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Blanks the Flow type syntax of a {@code .js} file that carries an {@code @flow} pragma, so the
 * JavaScript parser reads the values. Every removed character becomes a space and line breaks stay,
 * so no offset, line or column of the remaining code moves.
 *
 * <p>The stripper reads the tokens once. A bracket stack tells a parameter list, a parenthesized
 * cast, a class body and an object apart, and {@link FlowTypes} finds where each type ends. Flow
 * syntax it does not know is left in place, and the parser then reports it as a syntax error.
 */
public final class FlowStripper {
  private static final Logger LOG = Logger.getLogger(FlowStripper.class.getName());
  private static final Pattern PRAGMA = Pattern.compile("@flow(?![\\w-])");
  private static final String COMPONENT = "component";
  private static final String COMPONENT_AS_FUNCTION = "function ";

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

  private static final Set<String> STATEMENT_WORDS =
      Set.of("type", "opaque", "interface", "declare", "export", "import", COMPONENT);

  private enum Kind {
    BRACE,
    CLASS,
    PARAMS,
    PAREN,
    CALL,
    OTHER
  }

  /** One open bracket. */
  private static final class Frame {
    private final Kind kind;
    private final boolean arrow;
    private final boolean component;
    private int ternaries;

    Frame(final Kind kind, final boolean arrow, final boolean component) {
      this.kind = kind;
      this.arrow = arrow;
      this.component = component;
    }
  }

  private final char[] out;
  private final FlowTokens tokens;
  private final FlowTypes types;
  private final FlowStatements statements;
  private final boolean[] skipped;
  private final Deque<Frame> frames = new ArrayDeque<>();

  private boolean headerPending;
  private boolean componentPending;
  private boolean classPending;
  private int classDepth;
  private boolean declaring;
  private int declDepth;
  private boolean expectBinding;
  private int annotationAt = -1;

  private FlowStripper(final String text) {
    this.out = text.toCharArray();
    this.tokens = FlowTokens.of(text);
    this.types = new FlowTypes(tokens);
    this.statements = new FlowStatements(tokens, types);
    this.skipped = new boolean[tokens.size()];
    frames.push(new Frame(Kind.BRACE, false, false));
  }

  /**
   * Tells whether the header comments of a file hold an {@code @flow} pragma, which is how Flow
   * itself decides to check a file.
   *
   * @param text the source text
   * @return {@code true} if a comment before the first code carries {@code @flow}
   */
  public static boolean marked(final String text) {
    int at = 0;
    while (true) {
      while (at < text.length() && Character.isWhitespace(text.charAt(at))) {
        at++;
      }
      final int end = headerEnd(text, at);
      if (end < 0) {
        return false;
      }
      if (PRAGMA.matcher(text).region(at, end).find()) {
        return true;
      }
      at = end;
    }
  }

  /** The end of the comment or hashbang line at {@code at}, or -1 when code starts there. */
  private static int headerEnd(final String text, final int at) {
    if (text.startsWith("//", at) || text.startsWith("#!", at)) {
      final int newline = text.indexOf('\n', at);
      return newline < 0 ? text.length() : newline;
    }
    if (text.startsWith("/*", at)) {
      final int close = text.indexOf("*/", at + 2);
      return close < 0 ? text.length() : close + 2;
    }
    return -1;
  }

  /**
   * Returns the text with its Flow type syntax blanked, or the text itself when it is not marked
   * {@code @flow}.
   *
   * @param text the source text
   * @return text of the same length, with the same line breaks
   */
  public static String strip(final String text) {
    if (!marked(text)) {
      return text;
    }
    LOG.fine("stripping Flow type syntax from a file marked @flow");
    final FlowStripper stripper = new FlowStripper(text);
    stripper.run();
    return new String(stripper.out);
  }

  private void run() {
    int at = 0;
    while (at < tokens.size()) {
      at = step(at);
    }
  }

  private int step(final int at) {
    if (STATEMENT_WORDS.contains(tokens.text(at)) && startsStatement(at)) {
      final int next = statementAt(at);
      if (next > 0) {
        return next;
      }
    }
    if (headerPending && !continuesHeader(at)) {
      headerPending = false;
    }
    final int type = tokens.type(at);
    return switch (type) {
      case JavaScriptLexer.OpenParen, JavaScriptLexer.OpenBracket, JavaScriptLexer.OpenBrace, JavaScriptLexer.TemplateStringStartExpression -> open(
          at
      );
      case JavaScriptLexer.CloseParen, JavaScriptLexer.CloseBracket, JavaScriptLexer.CloseBrace, JavaScriptLexer.TemplateCloseBrace -> close(
          at
      );
      case JavaScriptLexer.Colon -> colon(at);
      case JavaScriptLexer.QuestionMark -> question(at);
      case JavaScriptLexer.LessThan -> lessThan(at);
      case JavaScriptLexer.As -> componentAlias(at);
      case JavaScriptLexer.Plus, JavaScriptLexer.Minus -> variance(at);
      case JavaScriptLexer.Comma, JavaScriptLexer.SemiColon -> separator(at);
      default -> word(at);
    };
  }

  private boolean continuesHeader(final int at) {
    return tokens.word(at)
        || tokens.is(at, JavaScriptLexer.Multiply)
        || tokens.is(at, JavaScriptLexer.LessThan)
        || tokens.is(at, JavaScriptLexer.OpenParen);
  }

  private boolean startsStatement(final int at) {
    final int previous = previous(at);
    if (previous < 0) {
      return true;
    }
    final int type = tokens.type(previous);
    return type == JavaScriptLexer.SemiColon
        || type == JavaScriptLexer.OpenBrace
        || type == JavaScriptLexer.CloseBrace
        || tokens.at(at).line() > tokens.at(previous).line();
  }

  private int previous(final int at) {
    int index = at - 1;
    while (index >= 0 && skipped[index]) {
      index--;
    }
    return index;
  }

  private int statementAt(final int at) {
    if (statements.isComponent(at)) {
      final int start = tokens.at(at).start();
      COMPONENT_AS_FUNCTION.getChars(0, COMPONENT.length(), out, start);
      headerPending = true;
      componentPending = true;
      return at + 1;
    }
    final int end = statements.statement(at);
    if (end > 0) {
      blank(at, end);
      return end;
    }
    if (tokens.isText(at, "import")) {
      importSpecifiers(at);
    }
    return -1;
  }

  /** Blanks {@code type X} and {@code typeof X} specifiers of {@code import {...} from}. */
  private void importSpecifiers(final int at) {
    if (!tokens.is(at + 1, JavaScriptLexer.OpenBrace)) {
      return;
    }
    final int close = tokens.partner(at + 1);
    int index = at + 2;
    while (index < close) {
      final boolean typed =
          (tokens.isText(index, "type") || tokens.isText(index, "typeof"))
              && tokens.word(index + 1)
              && !tokens.isText(index + 1, "as");
      index = typed ? blankSpecifier(index) : afterComma(index, close);
    }
  }

  private int blankSpecifier(final int start) {
    int end = start + 2;
    if (tokens.isText(end, "as") && tokens.word(end + 1)) {
      end += 2;
    }
    if (tokens.is(end, JavaScriptLexer.Comma)) {
      end++;
    } else if (tokens.is(start - 1, JavaScriptLexer.Comma)) {
      blank(start - 1, start);
    }
    blank(start, end);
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

  private int open(final int at) {
    final int type = tokens.type(at);
    final Frame frame =
        switch (type) {
          case JavaScriptLexer.OpenParen -> parenFrame(at);
          case JavaScriptLexer.OpenBrace -> braceFrame();
          default -> new Frame(Kind.OTHER, false, false);
        };
    final boolean pattern =
        type == JavaScriptLexer.OpenBrace || type == JavaScriptLexer.OpenBracket;
    if (pattern && declaring && expectBinding && frames.size() == declDepth) {
      annotationAt = tokens.partner(at) + 1;
      expectBinding = false;
    }
    frames.push(frame);
    return at + 1;
  }

  private Frame braceFrame() {
    if (classPending && frames.size() == classDepth) {
      classPending = false;
      return new Frame(Kind.CLASS, false, false);
    }
    return new Frame(Kind.BRACE, false, false);
  }

  private Frame parenFrame(final int at) {
    final int previous = previous(at);
    if (headerPending) {
      final boolean component = componentPending;
      headerPending = false;
      componentPending = false;
      return new Frame(Kind.PARAMS, false, component);
    }
    if (isMethod(at, previous)) {
      return new Frame(Kind.PARAMS, false, false);
    }
    if (!isOperand(previous) && isArrow(at)) {
      return new Frame(Kind.PARAMS, true, false);
    }
    final boolean call = isOperand(previous) || tokens.is(
        previous,
        JavaScriptLexer.QuestionMarkDot
    );
    return new Frame(call ? Kind.CALL : Kind.PAREN, false, false);
  }

  private boolean isOperand(final int index) {
    return index >= 0 && OPERANDS.contains(tokens.type(index));
  }

  /** A method head in a class or object: {@code name(...) {} } or {@code name(...): T {}}. */
  private boolean isMethod(final int at, final int previous) {
    final Kind kind = frames.peek().kind;
    if (previous < 0
        || tokens.type(previous) != JavaScriptLexer.Identifier
        || kind != Kind.CLASS && kind != Kind.BRACE) {
      return false;
    }
    final int after = tokens.partner(at) + 1;
    if (tokens.is(after, JavaScriptLexer.OpenBrace)) {
      return true;
    }
    if (!tokens.is(after, JavaScriptLexer.Colon)) {
      return false;
    }
    final int end = types.type(after + 1, false);
    return end > 0 && tokens.is(types.predicate(end), JavaScriptLexer.OpenBrace);
  }

  /** Tells whether the parentheses at {@code at} are arrow parameters: {@code (...) =>} or with a type. */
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
    final int end = types.type(close + 2, true);
    return end > 0 && tokens.is(types.predicate(end), JavaScriptLexer.ARROW);
  }

  private int close(final int at) {
    if (frames.size() <= 1) {
      return at + 1;
    }
    final Frame frame = frames.pop();
    if (declaring && frames.size() < declDepth) {
      declaring = false;
    }
    return frame.kind == Kind.PARAMS ? afterParameters(at, frame) : at + 1;
  }

  /** Blanks the return type, the predicate and the {@code renders} clause after a parameter list. */
  private int afterParameters(final int close, final Frame frame) {
    final int next = close + 1;
    if (tokens.is(next, JavaScriptLexer.Colon)) {
      final int end = types.type(next + 1, frame.arrow);
      return end > 0 ? blankThrough(next, types.predicate(end)) : next;
    }
    if (frame.component && tokens.isText(next, "renders")) {
      final boolean marker =
          tokens.is(next + 1, JavaScriptLexer.QuestionMark)
              || tokens.is(next + 1, JavaScriptLexer.Multiply);
      final int end = types.type(marker ? next + 2 : next + 1, false);
      return end > 0 ? blankThrough(next, end) : next;
    }
    return next;
  }

  private int blankThrough(final int from, final int end) {
    blank(from, end);
    return end;
  }

  private int colon(final int at) {
    if (at == annotationAt) {
      return annotation(at);
    }
    final int previous = previous(at);
    if (previous >= 0 && tokens.type(previous) == JavaScriptLexer.JsxIdentifier) {
      return at + 1;
    }
    final Frame frame = frames.peek();
    if (frame.ternaries > 0) {
      frame.ternaries--;
      return at + 1;
    }
    final boolean typed =
        frame.kind == Kind.PARAMS
            || frame.kind == Kind.PAREN
            || frame.kind == Kind.CLASS && (tokens.word(previous) || isClosingBracket(previous));
    return typed ? annotation(at) : at + 1;
  }

  private boolean isClosingBracket(final int index) {
    return tokens.is(index, JavaScriptLexer.CloseBracket);
  }

  private int annotation(final int colon) {
    final int end = types.type(colon + 1, false);
    return end > 0 ? blankThrough(colon, end) : colon + 1;
  }

  private int question(final int at) {
    final Frame frame = frames.peek();
    if (frame.kind == Kind.PARAMS && tokens.is(at + 1, JavaScriptLexer.Colon)) {
      blank(at, at + 1);
    } else {
      frame.ternaries++;
    }
    return at + 1;
  }

  private int lessThan(final int at) {
    final int end = types.list(at);
    if (end <= 0) {
      return at + 1;
    }
    final boolean parameters = tokens.is(end, JavaScriptLexer.OpenParen);
    final boolean classHeader = classPending && frames.size() == classDepth;
    if (headerPending || classHeader || parameters) {
      return blankThrough(at, end);
    }
    return at + 1;
  }

  private int componentAlias(final int at) {
    final Frame frame = frames.peek();
    if (frame.kind == Kind.PARAMS && frame.component && previous(at) >= 0) {
      blank(previous(at), at + 1);
    }
    return at + 1;
  }

  /** A {@code +} or {@code -} before a class property name is its variance. */
  private int variance(final int at) {
    final Frame frame = frames.peek();
    if (frame.kind == Kind.CLASS
        && frame.ternaries == 0
        && tokens.word(at + 1)
        && tokens.is(at + 2, JavaScriptLexer.Colon)) {
      blank(at, at + 1);
    }
    return at + 1;
  }

  private int separator(final int at) {
    if (declaring && frames.size() == declDepth) {
      if (tokens.is(at, JavaScriptLexer.Comma)) {
        expectBinding = true;
      } else {
        declaring = false;
      }
    }
    return at + 1;
  }

  private int word(final int at) {
    final boolean member = tokens.is(previous(at), JavaScriptLexer.Dot);
    final int type = tokens.type(at);
    if (member) {
      return at + 1;
    }
    if (type == JavaScriptLexer.Function_) {
      headerPending = true;
    } else if (type == JavaScriptLexer.Class) {
      startClass(at);
    } else if (isDeclaration(type) && startsBinding(at + 1)) {
      declaring = true;
      declDepth = frames.size();
      expectBinding = true;
    } else if (classPending && frames.size() == classDepth && tokens.isText(at, "implements")) {
      return implementsClause(at);
    } else if (declaring && expectBinding && frames.size() == declDepth && tokens.word(at)) {
      annotationAt = at + 1;
      expectBinding = false;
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
      classPending = true;
      classDepth = frames.size();
    }
  }

  /** Blanks {@code implements A, B<T>} up to the class body. */
  private int implementsClause(final int at) {
    int end = types.type(at + 1, false);
    while (end > 0 && tokens.is(end, JavaScriptLexer.Comma)) {
      end = types.type(end + 1, false);
    }
    return end > 0 ? blankThrough(at, end) : at + 1;
  }

  /** Blanks the tokens {@code [from, to)} and keeps every line break. */
  private void blank(final int from, final int to) {
    if (to <= from) {
      return;
    }
    final int start = tokens.at(from).start();
    final int stop = tokens.at(to - 1).stop();
    for (int i = start; i < stop; i++) {
      if (!isLineBreak(out[i])) {
        out[i] = ' ';
      }
    }
    for (int i = from; i < to && i < skipped.length; i++) {
      skipped[i] = true;
    }
  }

  private static boolean isLineBreak(final char c) {
    return c == '\n' || c == '\r' || c == ' ' || c == ' ';
  }
}
