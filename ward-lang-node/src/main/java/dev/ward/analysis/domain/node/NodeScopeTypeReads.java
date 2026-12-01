package dev.ward.analysis.domain.node;

import dev.ward.analysis.domain.ir.SyntaxNode;

/** Reads the type names, {@code typeof} queries and built-in types of TypeScript. */
final class NodeScopeTypeReads {
  private final NodeScopeExpressions walk;

  NodeScopeTypeReads(final NodeScopeExpressions walk) {
    this.walk = walk;
  }

  /** Handles a type name: the first identifier, which is the type or the namespace, is read. */
  void typeName(final SyntaxNode node) {
    final SyntaxNode name = NodeScopeNames.nameOf(NodeFlowSyntax.parts(node).get(0));
    if (name != null) {
      walk.read(name);
    }
  }

  /** Handles {@code typeof x} in a type position. */
  void typeQuery(final SyntaxNode node) {
    NodeLeaves.of(node).stream()
        .filter(NodeScopeNames::isName)
        .filter(leaf -> !"typeof".equals(NodeFlowSyntax.text(leaf)))
        .findFirst()
        .ifPresent(walk::read);
  }

  /**
   * Handles a built-in type such as {@code any}, read wherever a type can appear, including a cast.
   */
  void predefinedType(final SyntaxNode node) {
    NodeLeaves.of(node).stream()
        .findFirst()
        .filter(NodeScopeNames::isName)
        .filter(leaf -> !"unique".equals(NodeFlowSyntax.text(leaf)))
        .ifPresent(walk::read);
  }
}
