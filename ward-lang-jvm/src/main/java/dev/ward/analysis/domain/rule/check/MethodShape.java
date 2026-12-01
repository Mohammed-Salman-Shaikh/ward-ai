package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;

/** The name and the number of parameters of a method declaration node. */
final class MethodShape {
  private static final String IDENTIFIER = "identifier";

  private MethodShape() {}

  static String nameOf(final SyntaxNode method) {
    return method.children().stream()
        .filter(part -> IDENTIFIER.equals(part.kind()))
        .findFirst()
        .map(SyntaxWalk::text)
        .orElse("");
  }

  static int arity(final SyntaxNode method) {
    return (int)
        method.children().stream()
            .filter(part -> "formalParameters".equals(part.kind()))
            .flatMap(parts -> SyntaxWalk.descendants(parts).stream())
            .filter(node -> "formalParameter".equals(node.kind()))
            .count();
  }
}
