package dev.ward.analysis.domain.python;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Tells whether the tokens of an assigned value are fixed by the program, so that a fallback
 * {@code if not check(x): x = <value>} leaves {@code x} safe on both paths: a string or number, a
 * dotted name whose root the body does not bind, or a call of such a name over literals only.
 *
 * <p>shortcut: a dotted name is trusted when the body does not bind its root and it names no
 * request member; upgrade when the taint sources of the language are available here.
 */
final class PythonFallbackValues {
  private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_]\\w*");
  private static final Pattern LITERAL =
      Pattern.compile("(?:[rRbBuU]{0,2}(?:'[^{]*'|\"[^{]*\")|\\d[\\w.]*)");
  private static final Set<String> PUNCTUATION = Set.of("[", "]", "(", ")", ",", "-");
  private static final Set<String> REQUEST_WORDS =
      Set.of("request", "args", "form", "json", "GET", "POST", "environ", "argv", "headers");
  private static final String OPEN = "(";
  private static final String CLOSE = ")";
  private static final String EQUALS = "=";
  private static final String DOT = ".";
  private static final String EXPRESSION_STATEMENT = "expr_stmt";
  /** A plain assignment: the target, the {@code =} and the value. */
  private static final int ASSIGNMENT_PARTS = 3;

  private PythonFallbackValues() {}

  /** Whether every statement of the branch that assigns {@code name} sets it to a fixed value. */
  static boolean fallsBack(final SyntaxNode branch, final String name, final Set<String> bound) {
    final List<SyntaxNode> assigning =
        PythonStatementLeaves.leaves(branch).stream()
            .filter(leaf -> PythonAssignedNames.assigns(PythonLiteralCollections.words(leaf), name))
            .toList();
    return !assigning.isEmpty()
        && assigning.stream().allMatch(leaf -> setsFixed(leaf, name, bound));
  }

  private static boolean setsFixed(
      final SyntaxNode leaf,
      final String name,
      final Set<String> bound
  ) {
    final List<SyntaxNode> parts = leaf.children();
    return EXPRESSION_STATEMENT.equals(leaf.kind())
        && parts.size() == ASSIGNMENT_PARTS
        && EQUALS.equals(PythonSyntax.text(parts.get(1)))
        && List.of(name).equals(PythonLiteralCollections.words(parts.get(0)))
        && isFixed(PythonLiteralCollections.words(parts.get(2)), bound);
  }

  /** Whether {@code tokens} are a fixed value, given the names that the body binds. */
  static boolean isFixed(final List<String> tokens, final Set<String> bound) {
    if (tokens.size() == 1 && LITERAL.matcher(tokens.get(0)).matches()) {
      return true;
    }
    final int open = tokens.indexOf(OPEN);
    final List<String> callee = open < 0 ? tokens : tokens.subList(0, open);
    return isDottedName(callee, bound)
        && (open < 0 || isLiteralCall(tokens.subList(open, tokens.size())));
  }

  private static boolean isDottedName(final List<String> tokens, final Set<String> bound) {
    if (tokens.isEmpty() || tokens.size() % 2 == 0 || bound.contains(tokens.get(0))) {
      return false;
    }
    for (int index = 0; index < tokens.size(); index++) {
      if (!isNamePart(tokens.get(index), index % 2 == 0)) {
        return false;
      }
    }
    return true;
  }

  private static boolean isNamePart(final String token, final boolean name) {
    return name
        ? IDENTIFIER.matcher(token).matches() && !REQUEST_WORDS.contains(token)
        : DOT.equals(token);
  }

  /** The arguments of a call, from its opening parenthesis: literals, with keyword names. */
  private static boolean isLiteralCall(final List<String> tokens) {
    boolean literal = false;
    for (int index = 0; index < tokens.size(); index++) {
      final String token = tokens.get(index);
      if (LITERAL.matcher(token).matches()) {
        literal = true;
      } else if (!isFiller(tokens, index)) {
        return false;
      }
    }
    return literal && CLOSE.equals(tokens.get(tokens.size() - 1));
  }

  private static boolean isFiller(final List<String> tokens, final int index) {
    final String token = tokens.get(index);
    final boolean keyword =
        index + 1 < tokens.size()
            && EQUALS.equals(tokens.get(index + 1))
            && IDENTIFIER.matcher(token).matches();
    return PUNCTUATION.contains(token) || EQUALS.equals(token) || keyword;
  }
}
