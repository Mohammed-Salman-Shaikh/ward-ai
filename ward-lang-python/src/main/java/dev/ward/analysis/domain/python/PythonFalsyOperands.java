package dev.ward.analysis.domain.python;

import dev.ward.analysis.domain.python.PythonTokens.Range;
import java.util.List;

/**
 * Tells whether a name is falsy whenever a condition is false: the condition is the name, or a
 * group (in parentheses or not) of {@code or} operands one of which is that. A condition that
 * needs the name to be false only together with another operand, such as {@code name and other},
 * does not imply it.
 */
final class PythonFalsyOperands {
  private static final String OR = "or";
  /** The token count of a condition that is one name. */
  private static final int ONE_TOKEN = 1;

  private PythonFalsyOperands() {}

  /** Whether {@code name} is falsy whenever the condition in {@code range} is false. */
  static boolean impliedBy(final List<String> tokens, final Range range, final String name) {
    final Range whole = PythonTokens.unwrapped(tokens, range);
    if (whole.to() - whole.from() == ONE_TOKEN) {
      return name.equals(tokens.get(whole.from()));
    }
    final List<Range> operands = PythonTokens.split(tokens, whole, OR);
    return operands.size() > 1
        && operands.stream().anyMatch(operand -> impliedBy(tokens, operand, name));
  }
}
