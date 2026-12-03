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
 * identifier quoted by {@code quote_name}, to a join of such quoted items, or to a dict display
 * whose values are quoted identifiers or fixed strings, so that a query that formats the name is
 * read as one that formats quoted identifiers. A name that the function binds again, in any
 * branch or by an augmented assignment, or takes as a parameter, is left out; so is a dict that
 * the function indexes, calls a method on, or passes on, since any of those may add a raw value.
 *
 * <p>shortcut: a dict that is passed to a call is dropped even when the call only reads it;
 * upgrade when the scope analysis can tell which calls mutate.
 */
final class PythonSanitizedLocals {
  static final String QUOTE =
      "(?:[\\w.]*\\.ops|schema_editor|[\\w.]*\\.schema_editor)\\.quote_name\\([\\w.]+\\)";
  static final String STRING = "(?:\"[^\"]*\"|'[^']*')";
  static final String QUOTED = "schema_editor.quote_name(x)";
  static final String QUOTED_DICT = "{\"k\":" + QUOTED + "}";
  private static final String ENTRY = STRING + ":(?:" + QUOTE + "|" + STRING + "),?";
  private static final Pattern SANITIZED =
      Pattern.compile(
          "(?:" + QUOTE + "|\"[^\"]*\"\\.join\\(\\[?" + QUOTE + "for\\w+in[\\w.]+\\]?\\))"
      );
  private static final Pattern DICT = Pattern.compile("\\{(?:" + ENTRY + ")+\\}");
  private static final String EXPR_STMT = "expr_stmt";
  private static final int PARTS = 3;

  private PythonSanitizedLocals() {}

  /**
   * The names that {@code function} binds once to a quoted value, each with an expression that
   * stands for it.
   *
   * @param function the function definition
   * @param aliases the callee aliases in force in its body
   * @param imports the names that the file imports
   * @param editor whether the function belongs to a schema editor, whose {@code self} quotes
   */
  static Map<String, String> of(
      final SyntaxNode function,
      final Map<String,
      String> aliases,
      final Map<String,
      String> imports,
      final boolean editor
  ) {
    final SyntaxNode scope = PythonCalleeAliases.prune(function, function);
    final Map<String, Integer> bound = PythonLiteralCollections.bindings(scope);
    final List<String> words = PythonLiteralCollections.words(scope);
    final Set<String> parameters = new HashSet<>();
    PythonParameters.of(function, List.of()).accesses().forEach(a -> parameters.add(a.name()));
    final Map<String, String> found = new HashMap<>();
    final Reading reading = new Reading(aliases, imports, editor);
    final Facts facts = new Facts(bound, parameters, words);
    boolean grew = true;
    while (grew) {
      final int known = found.size();
      pass(scope, found, reading, facts);
      grew = found.size() != known;
    }
    return found;
  }

  /** What the body says about its names: how often it binds them, its parameters and its words. */
  private record Facts(Map<String, Integer> bound, Set<String> parameters, List<String> words) {}

  /** One reading of the body, with the safe subscript assignments that the locals found allow. */
  private record Pass(
      Map<String,
      String> found,
      Map<String,
      Integer> safe,
      Reading reading,
      Facts facts
  ) {}

  private static void pass(
      final SyntaxNode scope,
      final Map<String,
      String> found,
      final Reading reading,
      final Facts facts
  ) {
    final Map<String, Integer> safe =
        PythonQuotedDicts.safeWrites(scope, value -> read(value, found, reading));
    collect(scope, new Pass(found, safe, reading, facts));
  }

  private static String read(
      final SyntaxNode value,
      final Map<String,
      String> found,
      final Reading reading
  ) {
    return AliasedTextCheck.resolved(
        value,
        new AliasedTextCheck.Scope(reading.aliases(), found, reading.editor()),
        reading.imports()
    );
  }

  /** What reads an assigned value: the aliases, the imports and whether {@code self} quotes. */
  private record Reading(
      Map<String,
      String> aliases,
      Map<String,
      String> imports,
      boolean editor
  ) {}

  private static void collect(final SyntaxNode node, final Pass pass) {
    final List<SyntaxNode> parts = node.children();
    if (EXPR_STMT.equals(node.kind())
        && parts.size() == PARTS
        && "=".equals(PythonSyntax.text(parts.get(1)))) {
      final List<String> target = PythonLiteralCollections.words(parts.get(0));
      if (target.size() == 1 && !pass.facts().parameters().contains(target.get(0))) {
        classify(target.get(0), parts.get(2), pass);
      }
    }
    parts.forEach(child -> collect(child, pass));
  }

  private static void classify(final String name, final SyntaxNode value, final Pass pass) {
    final String text = read(value, pass.found(), pass.reading());
    final int bound = pass.facts().bound().getOrDefault(name, 0);
    if (bound == 1 && SANITIZED.matcher(text).matches()) {
      pass.found().put(name, QUOTED);
    } else if (DICT.matcher(text).matches()
        && PythonQuotedDicts.growsSafely(
            pass.facts().words(),
            name,
            bound,
            pass.safe().getOrDefault(name, 0)
        )) {
      pass.found().put(name, QUOTED_DICT);
    }
  }
}
