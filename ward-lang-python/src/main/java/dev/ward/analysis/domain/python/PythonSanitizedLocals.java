package dev.ward.analysis.domain.python;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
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
  private static final String QUOTE =
      "(?:[\\w.]*\\.ops|schema_editor|[\\w.]*\\.schema_editor)\\.quote_name\\([\\w.]+\\)";
  private static final String STRING = "(?:\"[^\"]*\"|'[^']*')";
  private static final String ENTRY = STRING + ":(?:" + QUOTE + "|" + STRING + "),?";
  private static final Pattern SANITIZED =
      Pattern.compile(
          "(?:" + QUOTE + "|\"[^\"]*\"\\.join\\(\\[?" + QUOTE + "for\\w+in[\\w.]+\\]?\\))"
      );
  private static final Pattern DICT = Pattern.compile("\\{(?:" + ENTRY + ")+\\}");
  private static final String QUOTED = "schema_editor.quote_name(x)";
  private static final String QUOTED_DICT = "{\"k\":" + QUOTED + "}";
  private static final String EXPR_STMT = "expr_stmt";
  private static final Set<String> BEFORE_ARGUMENT = Set.of("(", ",");
  private static final Set<String> AFTER_ARGUMENT = Set.of(")", ",");
  private static final String MEMBER = ".";
  private static final String INDEX = "[";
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
    final Predicate<String> bindsOnce =
        name -> bound.getOrDefault(name, 0) == 1 && !parameters.contains(name);
    boolean grew = true;
    while (grew) {
      final int known = found.size();
      collect(scope, found, reading, bindsOnce, words);
      grew = found.size() != known;
    }
    return found;
  }

  /** What reads an assigned value: the aliases, the imports and whether {@code self} quotes. */
  private record Reading(
      Map<String,
      String> aliases,
      Map<String,
      String> imports,
      boolean editor
  ) {}

  private static void collect(
      final SyntaxNode node,
      final Map<String,
      String> found,
      final Reading reading,
      final Predicate<String> bindsOnce,
      final List<String> words
  ) {
    final List<SyntaxNode> parts = node.children();
    if (EXPR_STMT.equals(node.kind())
        && parts.size() == PARTS
        && "=".equals(PythonSyntax.text(parts.get(1)))) {
      final List<String> target = PythonLiteralCollections.words(parts.get(0));
      if (target.size() == 1 && bindsOnce.test(target.get(0))) {
        classify(target.get(0), parts.get(2), found, reading, words);
      }
    }
    parts.forEach(child -> collect(child, found, reading, bindsOnce, words));
  }

  private static void classify(
      final String name,
      final SyntaxNode value,
      final Map<String,
      String> found,
      final Reading reading,
      final List<String> words
  ) {
    final String text =
        AliasedTextCheck.resolved(
            value,
            new AliasedTextCheck.Scope(reading.aliases(), found, reading.editor()),
            reading.imports()
        );
    if (SANITIZED.matcher(text).matches()) {
      found.put(name, QUOTED);
    } else if (DICT.matcher(text).matches() && !changed(words, name)) {
      found.put(name, QUOTED_DICT);
    }
  }

  /** Whether the body indexes the name, calls a method on it, or passes it as an argument. */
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
    return MEMBER.equals(after)
        || INDEX.equals(after)
        || BEFORE_ARGUMENT.contains(before) && AFTER_ARGUMENT.contains(after);
  }
}
