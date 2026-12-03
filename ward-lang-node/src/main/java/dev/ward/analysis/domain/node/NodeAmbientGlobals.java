package dev.ward.analysis.domain.node;

import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.port.ParseResult;
import dev.ward.analysis.domain.port.ProjectContext;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The names that the ambient declarations of a {@code .d.ts} file put in the global scope. */
final class NodeAmbientGlobals {
  private static final String VARIABLE = "variableStatement";
  private static final String NAMESPACE = "namespaceDeclaration";
  private static final String VARIABLE_DECLARATION = "variableDeclaration";

  private NodeAmbientGlobals() {}

  static Set<String> ambient(final ProjectContext project, final SourceUnit unit) {
    final ParseResult parsed = project.frontend().parse(unit);
    return parsed.diagnostics().isEmpty() ? ambient(parsed.tree()) : Set.of();
  }

  /**
   * The names a declaration file puts in the global scope: all its top-level declarations when it
   * has no import or export, and those inside its {@code declare global} blocks.
   */
  static Set<String> ambient(final SyntaxNode program) {
    final List<SyntaxNode> statements = NodeFlowSyntax.statements(program);
    final boolean module =
        statements.stream()
            .map(NodeAmbientGlobals::first)
            .anyMatch(
                node ->
                    node != null
                        && ("importStatement".equals(node.kind())
                            || "exportStatement".equals(node.kind()))
            );
    final Set<String> names = new HashSet<>();
    for (final SyntaxNode statement : statements) {
      final SyntaxNode node = first(statement);
      if (node != null && NAMESPACE.equals(node.kind()) && isGlobalBlock(node)) {
        NodeFlowSyntax.statements(node).forEach(inner -> declared(inner, names));
      } else if (!module) {
        declared(statement, names);
      }
    }
    return names;
  }

  private static SyntaxNode first(final SyntaxNode statement) {
    final List<SyntaxNode> parts = NodeFlowSyntax.parts(statement);
    return parts.isEmpty() ? null : parts.get(0);
  }

  private static boolean isGlobalBlock(final SyntaxNode namespace) {
    return NodeFlowSyntax.parts(namespace).stream()
        .anyMatch(part -> "global".equals(NodeFlowSyntax.text(part)));
  }

  /** The name a top-level statement declares: a variable, function, class, type or namespace. */
  private static void declared(final SyntaxNode statement, final Set<String> names) {
    final SyntaxNode node = first(statement);
    if (node == null) {
      return;
    }
    final List<SyntaxNode> parts = NodeFlowSyntax.parts(node);
    if (VARIABLE.equals(node.kind())) {
      variables(node, names);
    } else if (node.kind().endsWith("Declaration") && !NAMESPACE.equals(node.kind())) {
      addIdentifier(NodeFlowSyntax.firstOf(parts, "identifier"), names);
    } else if (NAMESPACE.equals(node.kind())) {
      // `declare module 'x'` has no namespace name: its members are not global.
      final SyntaxNode name = NodeFlowSyntax.firstOf(parts, "namespaceName");
      addIdentifier(name == null ? null : NodeFlowSyntax.firstIdentifier(name), names);
    }
  }

  private static void variables(final SyntaxNode statement, final Set<String> names) {
    for (final SyntaxNode part : statement.children()) {
      if (VARIABLE_DECLARATION.equals(part.kind())) {
        addIdentifier(NodeFlowSyntax.firstIdentifier(part), names);
      } else {
        variables(part, names);
      }
    }
  }

  private static void addIdentifier(final SyntaxNode identifier, final Set<String> names) {
    if (identifier != null) {
      final String text = NodeFlowSyntax.text(identifier);
      if (!text.isEmpty()) {
        names.add(text);
      }
    }
  }
}
