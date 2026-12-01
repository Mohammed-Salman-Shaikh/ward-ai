package dev.ward.analysis.domain.python;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Finds the classes of a file that derive from {@code unittest.TestCase}, directly through its
 * imports or through another class of the same file. A base from another file is not followed.
 */
final class PythonTestCases {
  private static final Set<String> TEST_CASES =
      Set.of(
          "unittest.TestCase",
          "unittest.case.TestCase",
          "unittest.IsolatedAsyncioTestCase",
          "unittest.async_case.IsolatedAsyncioTestCase"
      );
  private static final Pattern DOTTED = Pattern.compile("[A-Za-z_]\\w*(\\.[A-Za-z_]\\w*)*");
  private static final String CLASSDEF = "classdef";
  private static final String BLOCK = "block";
  private static final String OPEN = "(";
  private static final String CLOSE = ")";

  private PythonTestCases() {}

  /** The names of the classes under {@code tree} that derive from a test case. */
  static Set<String> of(final SyntaxNode tree, final Map<String, String> imports) {
    final Map<String, List<String>> bases = new HashMap<>();
    collect(tree, bases);
    final Set<String> cases = new HashSet<>();
    boolean grew = true;
    while (grew) {
      final int before = cases.size();
      bases.forEach(
          (name, parents) -> {
            if (parents.stream().anyMatch(parent -> derives(parent, imports, cases))) {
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
      final Set<String> known
  ) {
    return known.contains(base)
        || PythonNoReturnCalls.resolve(base, imports).filter(TEST_CASES::contains).isPresent();
  }

  private static void collect(final SyntaxNode node, final Map<String, List<String>> bases) {
    if (CLASSDEF.equals(node.kind())) {
      PythonSyntax.firstOfKind(node, PythonNames.NAME)
          .map(name -> PythonSyntax.text(PythonSyntax.tokens(name).get(0)))
          .ifPresent(name -> bases.put(name, baseTexts(node)));
    }
    node.children().forEach(child -> collect(child, bases));
  }

  /** The texts of the bases in the parentheses of a class header, keyword arguments left out. */
  private static List<String> baseTexts(final SyntaxNode definition) {
    final List<String> tokens =
        definition.children().stream()
            .filter(child -> !BLOCK.equals(child.kind()))
            .flatMap(child -> PythonSyntax.tokens(child).stream())
            .map(PythonSyntax::text)
            .toList();
    final int open = tokens.indexOf(OPEN);
    final int close = tokens.lastIndexOf(CLOSE);
    if (open < 0 || close < open) {
      return List.of();
    }
    return List.of(String.join("", tokens.subList(open + 1, close)).split(",")).stream()
        .filter(text -> DOTTED.matcher(text).matches())
        .toList();
  }
}
