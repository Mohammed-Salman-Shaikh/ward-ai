package dev.ward.analysis.domain.python;

import java.util.List;
import java.util.Set;

/** Finds where a statement gives a plain name a new value. */
final class PythonAssignedNames {
  private static final Set<String> COMPARISONS = Set.of("==", "!=", "<=", ">=");

  private PythonAssignedNames() {}

  /** Whether the tokens give {@code name} a new value: an assignment, an {@code as} or a {@code for}. */
  static boolean assigns(final List<String> tokens, final String name) {
    for (int index = 0; index < tokens.size(); index++) {
      if (name.equals(tokens.get(index)) && assignedAt(tokens, index)) {
        return true;
      }
    }
    return false;
  }

  private static boolean assignedAt(final List<String> tokens, final int index) {
    final String before = index > 0 ? tokens.get(index - 1) : "";
    final String next = index + 1 < tokens.size() ? tokens.get(index + 1) : "";
    final boolean attribute = ".".equals(before);
    final boolean assignment = next.endsWith("=") && !COMPARISONS.contains(next);
    return !attribute && (assignment || "as".equals(before) || "for".equals(before));
  }
}
