package dev.ward.analysis.domain.python;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Reads the bases of the classes of a file, as the dotted names its class headers write. */
final class PythonClassBases {
  private static final Pattern DOTTED = Pattern.compile("[A-Za-z_]\\w*(\\.[A-Za-z_]\\w*)*");
  private static final String CLASSDEF = "classdef";
  private static final String DECORATED = "decorated";
  private static final String BLOCK = "block";
  private static final String OPEN = "(";
  private static final String CLOSE = ")";

  private PythonClassBases() {}

  /** The bases of every class under {@code tree}, nested ones included, by class name. */
  static Map<String, List<String>> all(final SyntaxNode tree) {
    final Map<String, List<String>> bases = new LinkedHashMap<>();
    collect(tree, bases);
    return bases;
  }

  /** The bases of the classes defined directly in the module {@code tree}, by class name. */
  static Map<String, List<String>> topLevel(final SyntaxNode tree) {
    final Map<String, List<String>> bases = new LinkedHashMap<>();
    for (final SyntaxNode statement : PythonExports.topLevelStatements(tree)) {
      final SyntaxNode definition =
          DECORATED.equals(statement.kind())
              ? PythonSyntax.firstOfKind(statement, CLASSDEF).orElse(statement)
              : statement;
      if (CLASSDEF.equals(definition.kind())) {
        add(definition, bases);
      }
    }
    return bases;
  }

  private static void collect(final SyntaxNode node, final Map<String, List<String>> bases) {
    if (CLASSDEF.equals(node.kind())) {
      add(node, bases);
    }
    node.children().forEach(child -> collect(child, bases));
  }

  private static void add(final SyntaxNode definition, final Map<String, List<String>> bases) {
    PythonSyntax.firstOfKind(definition, PythonNames.NAME)
        .map(name -> PythonSyntax.text(PythonSyntax.tokens(name).get(0)))
        .ifPresent(name -> bases.put(name, baseTexts(definition)));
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
