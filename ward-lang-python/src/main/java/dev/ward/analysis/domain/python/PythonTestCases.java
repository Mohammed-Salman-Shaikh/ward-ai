package dev.ward.analysis.domain.python;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Finds the classes of a file that derive from {@code unittest.TestCase}, directly through its
 * imports, through another class of the same file, or through a class that another file of the
 * project is known to derive from it.
 */
final class PythonTestCases {
  /** The names of the standard-library test case classes. */
  static final Set<String> ROOTS =
      Set.of(
          "unittest.TestCase",
          "unittest.case.TestCase",
          "unittest.IsolatedAsyncioTestCase",
          "unittest.async_case.IsolatedAsyncioTestCase"
      );

  private PythonTestCases() {}

  /**
   * The names of the classes under {@code tree} that derive from a test case.
   *
   * @param tree the syntax tree of the file
   * @param imports what the names bound by the imports of the file stand for
   * @param project the dotted names of the classes of the project that derive from a test case
   */
  static Set<String> of(
      final SyntaxNode tree,
      final Map<String,
      String> imports,
      final Set<String> project
  ) {
    final Map<String, List<String>> bases = PythonClassBases.all(tree);
    final Set<String> cases = new HashSet<>();
    boolean grew = true;
    while (grew) {
      final int before = cases.size();
      bases.forEach(
          (name, parents) -> {
            if (parents.stream().anyMatch(parent -> derives(parent, imports, cases, project))) {
              cases.add(name);
            }
          }
      );
      grew = cases.size() > before;
    }
    return cases;
  }

  private static boolean derives(
      final String base,
      final Map<String,
      String> imports,
      final Set<String> known,
      final Set<String> project
  ) {
    return known.contains(base)
        || PythonNoReturnCalls.resolve(base, imports)
            .filter(name -> ROOTS.contains(name) || project.contains(name))
            .isPresent();
  }
}
