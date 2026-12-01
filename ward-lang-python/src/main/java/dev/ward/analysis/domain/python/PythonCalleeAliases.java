package dev.ward.analysis.domain.python;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Finds the names that a file binds once to a dotted name that is not called, such as {@code qn =
 * connection.ops.quote_name}, so that a call {@code qn(x)} is the call of the name it stands for.
 * The binding is followed, not the spelling: a name that the file binds in another way, or that a
 * body takes as a parameter, is not an alias.
 *
 * <p>shortcut: a name that the file binds in more than one place is dropped, never kept, as for
 * the fixed collections; upgrade when the scope analysis can answer which binding a name refers to.
 */
final class PythonCalleeAliases {
  private static final String EXPR_STMT = "expr_stmt";
  private static final String EQUALS = "=";
  private static final String DOT = ".";
  private static final int PARTS = 3;
  private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_]\\w*");
  private static final Pattern DOTTED = Pattern.compile("[A-Za-z_]\\w*(?:\\.[A-Za-z_]\\w*)+");

  private PythonCalleeAliases() {}

  /** What a call stands for: the called name and the qualifier it is called on. */
  record Callee(String name, String qualifier) {}

  /** The names that {@code tree} binds once to a dotted name, with that dotted name. */
  static Map<String, String> of(final SyntaxNode tree) {
    final Map<String, String> aliases = new HashMap<>();
    collect(tree, aliases);
    final Map<String, Integer> bound = PythonLiteralCollections.bindings(tree);
    aliases.keySet().removeIf(name -> bound.getOrDefault(name, 0) != 1);
    return aliases;
  }

  /**
   * The callee that a call of a plain name stands for: the name it is an alias of when the file
   * binds it once to a dotted name and no import binds it, and the call as written otherwise.
   */
  static Callee resolve(
      final Callee written,
      final Map<String,
      String> aliases,
      final Map<String,
      String> imports
  ) {
    final String target = written.qualifier().isEmpty() ? aliases.get(written.name()) : null;
    if (target == null || imports.containsKey(written.name())) {
      return written;
    }
    final int dot = target.lastIndexOf(DOT);
    return new Callee(target.substring(dot + 1), target.substring(0, dot));
  }

  private static void collect(final SyntaxNode node, final Map<String, String> aliases) {
    if (EXPR_STMT.equals(node.kind())) {
      final List<SyntaxNode> parts = node.children();
      if (parts.size() == PARTS && EQUALS.equals(PythonSyntax.text(parts.get(1)))) {
        bind(PythonLiteralCollections.words(parts.get(0)), parts.get(2), aliases);
      }
    }
    node.children().forEach(child -> collect(child, aliases));
  }

  private static void bind(
      final List<String> target,
      final SyntaxNode value,
      final Map<String,
      String> aliases
  ) {
    final String dotted = String.join("", PythonLiteralCollections.words(value));
    if (target.size() == 1
        && IDENTIFIER.matcher(target.get(0)).matches()
        && DOTTED.matcher(dotted).matches()) {
      aliases.put(target.get(0), dotted);
    }
  }
}
