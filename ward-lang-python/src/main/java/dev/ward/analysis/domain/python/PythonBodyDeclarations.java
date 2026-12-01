package dev.ward.analysis.domain.python;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.HashSet;
import java.util.Set;

/** What a Python body declares {@code global} or {@code nonlocal}, and whether it star-imports. */
final class PythonBodyDeclarations {
  private static final String FUNCDEF = "funcdef";
  private static final String CLASSDEF = "classdef";
  private static final String IMPORT_FROM = "import_from";
  private static final String STAR = "*";
  private static final String GLOBAL = "global";
  private static final String NONLOCAL = "nonlocal";
  private static final String IDENTIFIER = "[A-Za-z_]\\w*";
  private static final Set<String> DECLARATIONS = Set.of("global_stmt", "nonlocal_stmt");

  private PythonBodyDeclarations() {}

  /** The names a body declares {@code global} or {@code nonlocal}, which are not its own locals. */
  static Set<String> declaredNames(final SyntaxNode node) {
    final Set<String> names = new HashSet<>();
    collectDeclared(node, names);
    return names;
  }

  private static void collectDeclared(final SyntaxNode node, final Set<String> names) {
    if (FUNCDEF.equals(node.kind()) || CLASSDEF.equals(node.kind())) {
      return;
    }
    if (DECLARATIONS.contains(node.kind())) {
      for (final SyntaxNode token : PythonSyntax.tokens(node)) {
        final String text = PythonSyntax.text(token);
        if (text.matches(IDENTIFIER) && !GLOBAL.equals(text) && !NONLOCAL.equals(text)) {
          names.add(text);
        }
      }
      return;
    }
    for (final SyntaxNode child : node.children()) {
      collectDeclared(child, names);
    }
  }

  /** Reports whether a star import appears under {@code node}, which makes its names unknown. */
  static boolean hasStarImport(final SyntaxNode node) {
    return IMPORT_FROM.equals(node.kind())
        && node.children().stream().anyMatch(child -> STAR.equals(PythonSyntax.text(child)))
        || node.children().stream().anyMatch(PythonBodyDeclarations::hasStarImport);
  }
}
