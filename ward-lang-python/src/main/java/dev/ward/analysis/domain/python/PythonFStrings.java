package dev.ward.analysis.domain.python;

import dev.ward.analysis.domain.ir.AccessKind;
import dev.ward.analysis.domain.ir.Span;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.ir.VariableAccess;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the names an f-string reads. The grammar keeps an f-string as one token, so the replacement
 * fields are scanned as text: a name is an identifier in a field that is not an attribute, not in a
 * quoted string and not a keyword.
 *
 * <p>shortcut: a field is scanned lexically, so a name in a nested f-string is found only when its
 * quotes differ from the outer string's; upgrade by parsing the field with the expression grammar.
 */
final class PythonFStrings {
  private static final Pattern PREFIX = Pattern.compile("^[rRbBuU]*[fF][rRbBuU]*['\"]");
  private static final Pattern ATTRIBUTE = Pattern.compile("\\.[A-Za-z_][A-Za-z0-9_]*");
  private static final int NONE = Integer.MAX_VALUE;
  private static final char OPEN = '{';
  private static final char CLOSE = '}';

  private PythonFStrings() {}

  /** Reports whether the string token is an f-string. */
  static boolean isFString(final String token) {
    return PREFIX.matcher(token).find();
  }

  /**
   * Records a read of each name in the replacement fields of an f-string token, unless excluded.
   */
  static void reads(
      final SyntaxNode token,
      final Set<String> excluded,
      final List<VariableAccess> out
  ) {
    final String text = PythonSyntax.text(token);
    if (!isFString(text)) {
      return;
    }
    for (final Use use : names(text)) {
      if (!excluded.contains(use.name())) {
        final Span span = PythonSpans.within(token.span(), text, use.from(), use.to());
        out.add(new VariableAccess(use.name(), AccessKind.READ, span, span));
      }
    }
  }

  /**
   * The calls the replacement fields of the f-string token make: a name, attributes and an opening
   * parenthesis, such as {@code hashlib.md5(}.
   */
  static List<Call> calls(final String token) {
    final List<Call> calls = new ArrayList<>();
    for (final Use use : names(token)) {
      int end = use.to();
      Matcher attribute = ATTRIBUTE.matcher(token).region(end, token.length());
      while (attribute.lookingAt()) {
        end = attribute.end();
        attribute = ATTRIBUTE.matcher(token).region(end, token.length());
      }
      if (end < token.length() && token.charAt(end) == '(') {
        calls.add(
            new Call(token.substring(use.from(), end), use.from(), end, arguments(token, end))
        );
      }
    }
    return calls;
  }

  /**
   * The arguments of the call whose opening parenthesis is at {@code open}: the text between
   * top-level commas up to the matching parenthesis, as ranges of the token text.
   */
  private static List<Range> arguments(final String token, final int open) {
    final List<Range> found = new ArrayList<>();
    int depth = 0;
    int from = open + 1;
    int index = open;
    while (index < token.length()) {
      final char current = token.charAt(index);
      if (isQuote(current)) {
        index = skipString(token, index);
        continue;
      }
      depth += "([{".indexOf(current) >= 0 ? 1 : 0;
      depth -= ")]}".indexOf(current) >= 0 ? 1 : 0;
      if (depth == 0 || depth == 1 && current == ',') {
        addArgument(token, from, index, found);
        from = index + 1;
      }
      if (depth == 0) {
        return found;
      }
      index++;
    }
    return List.of();
  }

  private static void addArgument(
      final String token,
      final int from,
      final int to,
      final List<Range> found
  ) {
    if (!token.substring(from, to).isBlank()) {
      found.add(new Range(from, to));
    }
  }

  /** The names the replacement fields of the f-string token read, in order. */
  static List<Use> names(final String token) {
    final List<Use> uses = new ArrayList<>();
    int index = 0;
    while (index < token.length()) {
      final char current = token.charAt(index);
      if (current == OPEN && index + 1 < token.length() && token.charAt(index + 1) == OPEN) {
        index += 2;
      } else if (current == OPEN) {
        index = field(token, index + 1, uses);
      } else {
        index++;
      }
    }
    return uses;
  }

  /** Scans one field from just after its opening brace; returns the index after its closing. */
  private static int field(final String token, final int start, final List<Use> uses) {
    int depth = 1;
    int index = start;
    int expressionEnd = NONE;
    while (index < token.length() && depth > 0) {
      final char current = token.charAt(index);
      if (isQuote(current)) {
        index = skipString(token, index);
        continue;
      }
      depth += depthChange(current);
      if (depth == 1 && expressionEnd == NONE && isSpecStart(token, index)) {
        expressionEnd = index;
      }
      index++;
    }
    final int end = index - 1;
    PythonFStringNames.identifiers(token, start, Math.min(expressionEnd, end), uses);
    if (expressionEnd < end) {
      nestedFields(token, expressionEnd, end, uses);
    }
    return index;
  }

  private static boolean isQuote(final char current) {
    return current == '\'' || current == '"';
  }

  private static int depthChange(final char current) {
    if (current == OPEN) {
      return 1;
    }
    return current == CLOSE ? -1 : 0;
  }

  /** A format spec may hold replacement fields of its own, such as {@code {x:>{width}}}. */
  private static void nestedFields(
      final String token,
      final int from,
      final int to,
      final List<Use> uses
  ) {
    int index = from;
    while (index < to) {
      index = token.charAt(index) == OPEN ? field(token, index + 1, uses) : index + 1;
    }
  }

  /** A {@code :} or {@code !} outside brackets ends the expression; {@code !=} does not. */
  private static boolean isSpecStart(final String token, final int index) {
    final char current = token.charAt(index);
    final boolean notEqual =
        current == '!' && index + 1 < token.length() && token.charAt(index + 1) == '=';
    return (current == ':' || current == '!') && !notEqual && bracketDepth(token, index) == 0;
  }

  private static int bracketDepth(final String token, final int end) {
    int depth = 0;
    final int field = token.lastIndexOf(OPEN, end);
    for (int index = field + 1; index < end; index++) {
      final char current = token.charAt(index);
      depth += "([".indexOf(current) >= 0 ? 1 : 0;
      depth -= ")]".indexOf(current) >= 0 ? 1 : 0;
    }
    return depth;
  }

  private static int skipString(final String token, final int open) {
    final char quote = token.charAt(open);
    int index = open + 1;
    while (index < token.length() && token.charAt(index) != quote) {
      index++;
    }
    return index + 1;
  }

  /** A name read in an f-string, with where it starts and ends in the token text. */
  record Use(String name, int from, int to) {}

  /** A range of the token text. */
  record Range(int from, int to) {}

  /**
   * A call in an f-string: its callee as written, where the callee is in the token text, and its
   * arguments; an unclosed call has none.
   */
  record Call(String callee, int from, int to, List<Range> arguments) {
    Call {
      arguments = List.copyOf(arguments);
    }
  }
}
