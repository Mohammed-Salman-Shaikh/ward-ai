package dev.ward.analysis.domain.python;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The names that end a path when a body calls them.
 *
 * @param local the names of the functions of the file, or of its test case receiver, that never
 *     return, such as {@code fail} or {@code self.fail}
 * @param callables the dotted names of the functions of the project's files that are annotated
 *     {@code NoReturn} or {@code Never}, such as {@code pkg.outcomes.fail}
 * @param testCases the names of the classes of the file that derive from {@code unittest.TestCase},
 *     whose {@code self.fail()} and {@code self.skipTest()} never return
 * @param imports what the names bound by the imports of the file stand for, with the relative
 *     imports resolved to the project module they reach
 */
record PythonNeverFacts(
    Set<String> local,
    Set<String> callables,
    Set<String> testCases,
    Map<String,
    String> imports
) {
  /** Copies the collections. */
  PythonNeverFacts {
    local = Set.copyOf(local);
    callables = Set.copyOf(callables);
    testCases = Set.copyOf(testCases);
    imports = Map.copyOf(imports);
  }

  /** The same facts for a body that also never returns from a call of {@code names}. */
  PythonNeverFacts plusLocal(final Set<String> names) {
    final Set<String> all = new HashSet<>(local);
    all.addAll(names);
    return new PythonNeverFacts(all, callables, testCases, imports);
  }
}
