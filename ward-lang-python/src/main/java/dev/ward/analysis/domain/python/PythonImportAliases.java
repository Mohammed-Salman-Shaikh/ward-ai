package dev.ward.analysis.domain.python;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Maps the names that the {@code import} statements of a file bind to what they stand for: {@code
 * import subprocess as sp} binds {@code sp} to {@code subprocess}, and {@code from os import
 * system} binds {@code system} to {@code os.system}. Relative imports are left out unless the path
 * of the file is given, because the module they name is not a library name; with the path they
 * stand for the project module they reach, so {@code from .outcomes import fail} in {@code
 * pkg/a.py} binds {@code fail} to {@code pkg.outcomes.fail}.
 */
public final class PythonImportAliases {
  private static final String DOTTED_NAME = "dotted_name";
  private static final String IMPORT = "import";
  private static final String DOT = ".";

  private PythonImportAliases() {}

  /** Reads every import statement under {@code tree}, whatever scope it is in. */
  static Map<String, String> of(final SyntaxNode tree) {
    return read(tree, Optional.empty());
  }

  /**
   * Reads every import statement under {@code tree}, whatever scope it is in, and resolves the
   * relative ones against the project-relative {@code path} of the file.
   *
   * @param tree the syntax tree of the file
   * @param path the path of the file from the project root, with {@code /} separators
   * @return what each bound name stands for
   */
  public static Map<String, String> of(final SyntaxNode tree, final String path) {
    return read(tree, Optional.of(path));
  }

  private static Map<String, String> read(final SyntaxNode tree, final Optional<String> path) {
    final Map<String, String> aliases = new HashMap<>();
    collect(tree, aliases, path);
    return Map.copyOf(aliases);
  }

  private static void collect(
      final SyntaxNode node,
      final Map<String,
      String> aliases,
      final Optional<String> path
  ) {
    switch (node.kind()) {
      case "import_name" -> importName(node, aliases);
      case "import_from" -> importFrom(node, aliases, path);
      default -> node.children().forEach(child -> collect(child, aliases, path));
    }
  }

  private static void importName(final SyntaxNode statement, final Map<String, String> aliases) {
    for (final SyntaxNode names : PythonSyntax.children(statement, "dotted_as_names")) {
      for (final SyntaxNode alias : PythonSyntax.children(names, "dotted_as_name")) {
        final String module =
            PythonSyntax.dottedName(PythonSyntax.children(alias, DOTTED_NAME).get(0));
        final List<SyntaxNode> bound = PythonSyntax.children(alias, PythonNames.NAME);
        if (bound.isEmpty()) {
          aliases.put(root(module), root(module));
        } else {
          aliases.put(PythonNames.identifier(bound.get(0)), module);
        }
      }
    }
  }

  private static void importFrom(
      final SyntaxNode statement,
      final Map<String,
      String> aliases,
      final Optional<String> path
  ) {
    final String written = fromModule(statement);
    final Optional<String> resolved =
        written.startsWith(DOT) && path.isEmpty()
            ? Optional.empty()
            : PythonRelativeModules.absolute(written, path.orElse(""));
    if (resolved.isEmpty()) {
      return;
    }
    final String module = resolved.get();
    for (final SyntaxNode names : PythonSyntax.children(statement, "import_as_names")) {
      for (final SyntaxNode alias : PythonSyntax.children(names, "import_as_name")) {
        final List<SyntaxNode> parts = PythonSyntax.children(alias, PythonNames.NAME);
        final String member = PythonNames.identifier(parts.get(0));
        aliases.put(
            PythonNames.identifier(parts.get(parts.size() - 1)),
            module.isEmpty() ? member : module + DOT + member
        );
      }
    }
  }

  private static String fromModule(final SyntaxNode statement) {
    final StringBuilder module = new StringBuilder();
    for (final SyntaxNode child : statement.children()) {
      final String text = PythonSyntax.text(child);
      if (text.startsWith(DOT)) {
        module.append(text);
      } else if (DOTTED_NAME.equals(child.kind())) {
        module.append(PythonSyntax.dottedName(child));
      } else if (IMPORT.equals(text)) {
        break;
      }
    }
    return module.toString();
  }

  private static String root(final String dotted) {
    final int dot = dotted.indexOf(DOT);
    return dot < 0 ? dotted : dotted.substring(0, dot);
  }
}
