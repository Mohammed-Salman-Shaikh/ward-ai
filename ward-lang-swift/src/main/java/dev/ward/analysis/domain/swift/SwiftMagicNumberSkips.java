package dev.ward.analysis.domain.swift;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.List;
import java.util.Set;

/** The nodes whose numbers {@link SwiftMagicNumberScan} skips whole, by their shape. */
final class SwiftMagicNumberSkips {
  private static final String EXPRESSION = "expression";
  private static final String NUMERIC = "numeric_literal";
  private static final String POSTFIX_EXPRESSION = "postfix_expression";
  private static final Set<String> PLAIN_LITERALS =
      Set.of(NUMERIC, "string_literal", "boolean_literal");

  private SwiftMagicNumberSkips() {}

  /** A binding whose value is a tuple of plain literals, like {@code let (low, high) = (1, 9)}. */
  static boolean isLiteralTuple(final SyntaxNode binding) {
    final SyntaxNode value =
        SwiftTrees.child(binding, "initializer")
            .flatMap(initializer -> SwiftTrees.child(initializer, EXPRESSION))
            .orElse(null);
    final SyntaxNode tuple = value == null ? null : descend(value, "tuple_expression");
    return tuple != null
        && SwiftTrees.descendants(tuple, "tuple_element").stream()
            .allMatch(SwiftMagicNumberSkips::isPlainLiteral);
  }

  /** Whether the call is a {@code #Preview} macro expansion. */
  static boolean isPreview(final SyntaxNode node) {
    SyntaxNode current = node;
    while (POSTFIX_EXPRESSION.equals(current.kind()) && !current.children().isEmpty()) {
      current = current.children().get(0);
    }
    final List<SyntaxNode> kids = current.children();
    return "primary_expression".equals(current.kind())
        && kids.size() > 1
        && "#".equals(kids.get(0).fields().get("text"))
        && "Preview".equals(SwiftTrees.compact(kids.get(1)));
  }

  private static boolean isPlainLiteral(final SyntaxNode element) {
    final SyntaxNode value = SwiftTrees.child(element, EXPRESSION).orElse(null);
    if (value == null) {
      return false;
    }
    SyntaxNode literal = value;
    while (literal.children().size() == 1 && !PLAIN_LITERALS.contains(literal.kind())) {
      literal = literal.children().get(0);
    }
    return PLAIN_LITERALS.contains(literal.kind())
        && (!NUMERIC.equals(literal.kind()) || literal.children().size() == 1);
  }

  /** Follows single children down from {@code node} until {@code kind} or a node that branches. */
  private static SyntaxNode descend(final SyntaxNode node, final String kind) {
    SyntaxNode current = node;
    while (current.children().size() == 1 && !kind.equals(current.kind())) {
      current = current.children().get(0);
    }
    return kind.equals(current.kind()) ? current : null;
  }
}
