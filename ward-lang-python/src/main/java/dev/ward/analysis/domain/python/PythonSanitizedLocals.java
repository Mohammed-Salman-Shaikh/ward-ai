package dev.ward.analysis.domain.python;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Finds the local names of a function that it binds exactly once, by a plain assignment, to an
 * identifier quoted by {@code quote_name} or to a join of such quoted items, so that a query that
 * formats the name is read as one that formats the quoted identifier. A name that the function
 * binds again, in any branch or by an augmented assignment, or takes as a parameter, is left out.
 */
final class PythonSanitizedLocals {
  private static final String QUOTE =
      "(?:[\\w.]*\\.ops|self|schema_editor|[\\w.]*\\.schema_editor)\\.quote_name\\([\\w.]+\\)";
  private static final Pattern SANITIZED =
      Pattern.compile(
          "(?:" + QUOTE + "|\"[^\"]*\"\\.join\\(\\[?" + QUOTE + "for\\w+in[\\w.]+\\]?\\))"
      );
  private static final String QUOTED = "schema_editor.quote_name(x)";
  private static final String EXPR_STMT = "expr_stmt";
  private static final int PARTS = 3;

  private PythonSanitizedLocals() {}

  /**
   * The names that {@code function} binds once to a quoted identifier, each with an expression
   * that stands for the quoted value.
   *
   * @param function the function definition
   * @param aliases the callee aliases in force in its body
   * @param imports the names that the file imports
   */
  static Map<String, String> of(
      final SyntaxNode function,
      final Map<String,
      String> aliases,
      final Map<String,
      String> imports
  ) {
    final SyntaxNode scope = PythonCalleeAliases.prune(function, function);
    final Map<String, Integer> bound = PythonLiteralCollections.bindings(scope);
    final Set<String> parameters = new HashSet<>();
    PythonParameters.of(function, List.of()).accesses().forEach(a -> parameters.add(a.name()));
    final Map<String, String> found = new HashMap<>();
    collect(scope, aliases, imports, found);
    found.keySet().removeIf(name -> bound.getOrDefault(name, 0) != 1 || parameters.contains(name));
    return found;
  }

  private static void collect(
      final SyntaxNode node,
      final Map<String,
      String> aliases,
      final Map<String,
      String> imports,
      final Map<String,
      String> found
  ) {
    final List<SyntaxNode> parts = node.children();
    if (EXPR_STMT.equals(node.kind())
        && parts.size() == PARTS
        && "=".equals(PythonSyntax.text(parts.get(1)))) {
      final List<String> target = PythonLiteralCollections.words(parts.get(0));
      final String value = AliasedTextCheck.resolved(parts.get(2), aliases, Map.of(), imports);
      if (target.size() == 1 && SANITIZED.matcher(value).matches()) {
        found.put(target.get(0), QUOTED);
      }
    }
    parts.forEach(child -> collect(child, aliases, imports, found));
  }
}
