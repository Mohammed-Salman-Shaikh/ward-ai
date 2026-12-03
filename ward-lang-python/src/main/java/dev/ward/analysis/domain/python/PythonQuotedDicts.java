package dev.ward.analysis.domain.python;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Tells whether a dict that a function binds once to quoted values only ever grows safely: every
 * mutation is a subscript assignment with a string-literal key and a quoted or fixed value, such
 * as {@code options["unique"] = "true"}. Any other use that may add a raw value, such as an index
 * with another key, a method call on the dict, an augmented assignment, or passing the dict to a
 * call, makes it unsafe. Reading it with {@code items}, {@code keys} or {@code values} is safe.
 */
final class PythonQuotedDicts {
  private static final Pattern KEY = Pattern.compile(PythonSanitizedLocals.STRING);
  private static final Pattern VALUE =
      Pattern.compile(
          "(?:" + PythonSanitizedLocals.QUOTE + "|" + PythonSanitizedLocals.STRING + ")"
      );
  private static final Set<String> BEFORE_ARGUMENT = Set.of("(", ",");
  private static final Set<String> AFTER_ARGUMENT = Set.of(")", ",");
  private static final Set<String> READ_METHODS = Set.of("items", "keys", "values");
  private static final Set<String> COMPARISONS = Set.of("==", "!=", "<=", ">=");
  private static final String EXPR_STMT = "expr_stmt";
  private static final String EQUALS = "=";
  private static final String MEMBER = ".";
  private static final String OPEN_INDEX = "[";
  private static final String CLOSE_INDEX = "]";
  private static final int SUBSCRIPT_TARGET = 4;
  private static final int ASSIGNMENT_PARTS = 3;
  private static final int KEY_POSITION = 2;
  private static final int READ_METHOD_OFFSET = 2;
  private static final int REBINDS_PER_WRITE = 2;

  private PythonQuotedDicts() {}

  /**
   * The number of safe subscript assignments to each name under {@code scope}, a statement
   * {@code name["key"] = value} whose value, as {@code resolve} reads it, is quoted or fixed.
   */
  static Map<String, Integer> safeWrites(
      final SyntaxNode scope,
      final Function<SyntaxNode,
      String> resolve
  ) {
    final Map<String, Integer> counts = new HashMap<>();
    collect(scope, resolve, counts);
    return counts;
  }

  private static void collect(
      final SyntaxNode node,
      final Function<SyntaxNode,
      String> resolve,
      final Map<String,
      Integer> counts
  ) {
    final List<SyntaxNode> parts = node.children();
    if (EXPR_STMT.equals(node.kind())
        && parts.size() == ASSIGNMENT_PARTS
        && EQUALS.equals(PythonSyntax.text(parts.get(1)))) {
      final List<String> target = PythonLiteralCollections.words(parts.get(0));
      if (isLiteralKey(target) && VALUE.matcher(resolve.apply(parts.get(2))).matches()) {
        counts.merge(target.get(0), 1, Integer::sum);
      }
    }
    parts.forEach(child -> collect(child, resolve, counts));
  }

  private static boolean isLiteralKey(final List<String> target) {
    return target.size() == SUBSCRIPT_TARGET
        && OPEN_INDEX.equals(target.get(1))
        && CLOSE_INDEX.equals(target.get(SUBSCRIPT_TARGET - 1))
        && KEY.matcher(target.get(KEY_POSITION)).matches();
  }

  /**
   * Whether the body binds {@code name} once and otherwise only grows it by {@code safe} safe
   * subscript assignments; {@code bound} is how often the body binds the name, as counted by
   * {@link PythonLiteralCollections#bindings}, which counts each subscript assignment as a rebind.
   */
  static boolean growsSafely(
      final List<String> words,
      final String name,
      final int bound,
      final int safe
  ) {
    return bound == 1 + REBINDS_PER_WRITE * safe
        && indexed(words, name) == safe
        && !changed(words, name);
  }

  private static int indexed(final List<String> words, final String name) {
    int count = 0;
    for (int index = 0; index + 1 < words.size(); index++) {
      if (name.equals(words.get(index)) && OPEN_INDEX.equals(words.get(index + 1))) {
        count++;
      }
    }
    return count;
  }

  /** Whether the body calls a method on the name, passes it on, or changes it in place. */
  private static boolean changed(final List<String> words, final String name) {
    for (int index = 0; index < words.size(); index++) {
      if (name.equals(words.get(index)) && touched(words, index)) {
        return true;
      }
    }
    return false;
  }

  private static boolean touched(final List<String> words, final int index) {
    final String before = index > 0 ? words.get(index - 1) : "";
    final String after = index + 1 < words.size() ? words.get(index + 1) : "";
    final boolean augmented =
        after.length() > 1 && after.endsWith(EQUALS) && !COMPARISONS.contains(after);
    final String method = index + READ_METHOD_OFFSET < words.size()
        ? words.get(index + READ_METHOD_OFFSET)
        : "";
    final boolean mutating = MEMBER.equals(after) && !READ_METHODS.contains(method);
    return mutating
        || augmented
        || BEFORE_ARGUMENT.contains(before) && AFTER_ARGUMENT.contains(after);
  }
}
