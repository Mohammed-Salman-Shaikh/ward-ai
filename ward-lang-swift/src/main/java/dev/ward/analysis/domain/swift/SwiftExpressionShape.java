package dev.ward.analysis.domain.swift;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The operands and operators of one Swift {@code expression} node, and the numeric literal that an
 * operand is made of when it is nothing else but a literal, with any prefix or postfix operator
 * around it counted in {@link Operand#wrappers()}.
 */
final class SwiftExpressionShape {
  private static final String PREFIX_EXPRESSION = "prefix_expression";
  private static final String POSTFIX_EXPRESSION = "postfix_expression";
  private static final String POSTFIX_OPERATOR = "postfix_operator";
  private static final String PREFIX_OPERATOR = "prefix_operator";
  private static final String NUMERIC = "numeric_literal";
  private static final String NEGATE = "negate_prefix_operator";
  private static final String BINARY = "binary_expression";
  private static final String BINARY_EXPRESSIONS = "binary_expressions";
  private static final String CONDITIONAL = "conditional_operator";
  private static final String ASSIGNMENT = "assignment_operator";
  private static final String BINARY_OPERATOR = "binary_operator";
  private static final Set<String> LITERAL_CHAIN =
      Set.of("primary_expression", "literal_expression", "literal");

  private final List<Operand> operands = new ArrayList<>();
  private final List<String> operators = new ArrayList<>();
  private final List<SyntaxNode> conditionals = new ArrayList<>();

  /** An operand of an expression; {@code literal} is null when it is not a bare numeric literal. */
  record Operand(SyntaxNode node, SyntaxNode literal, int wrappers) {}

  SwiftExpressionShape(final SyntaxNode expression) {
    for (final SyntaxNode child : expression.children()) {
      if (PREFIX_EXPRESSION.equals(child.kind())) {
        operands.add(operand(child));
      } else if (BINARY_EXPRESSIONS.equals(child.kind())) {
        child.children().forEach(this::binary);
      }
    }
  }

  private void binary(final SyntaxNode binary) {
    if (!BINARY.equals(binary.kind())) {
      return;
    }
    final SyntaxNode operand = SwiftTrees.child(binary, PREFIX_EXPRESSION).orElse(null);
    if (operand == null) {
      return;
    }
    operators.add(operatorText(binary));
    operands.add(operand(operand));
    SwiftTrees.child(binary, CONDITIONAL).ifPresent(conditionals::add);
  }

  private static String operatorText(final SyntaxNode binary) {
    if (SwiftTrees.child(binary, CONDITIONAL).isPresent()) {
      return "?:";
    }
    if (SwiftTrees.child(binary, ASSIGNMENT).isPresent()) {
      return "=";
    }
    return SwiftTrees.child(binary, BINARY_OPERATOR).map(SwiftTrees::compact).orElse("");
  }

  private static Operand operand(final SyntaxNode prefix) {
    final List<SyntaxNode> kids = prefix.children();
    if (kids.size() == 2 && PREFIX_OPERATOR.equals(kids.get(0).kind())) {
      return postfix(prefix, kids.get(1), 1);
    }
    return kids.size() == 1 ? postfix(prefix, kids.get(0), 0) : new Operand(prefix, null, 0);
  }

  private static Operand postfix(final SyntaxNode whole, final SyntaxNode node, final int wraps) {
    final List<SyntaxNode> kids = node.children();
    if (POSTFIX_EXPRESSION.equals(node.kind()) && kids.size() == 2
        && POSTFIX_OPERATOR.equals(kids.get(1).kind())) {
      return postfix(whole, kids.get(0), wraps + 1);
    }
    SyntaxNode current = node;
    while (isLiteralChain(current)) {
      current = current.children().get(0);
    }
    if (!NUMERIC.equals(current.kind())) {
      return new Operand(whole, null, 0);
    }
    return new Operand(whole, current, wraps + (SwiftNodes.hasChild(current, NEGATE) ? 1 : 0));
  }

  private static boolean isLiteralChain(final SyntaxNode node) {
    return (LITERAL_CHAIN.contains(node.kind()) || POSTFIX_EXPRESSION.equals(node.kind()))
        && node.children().size() == 1;
  }

  List<Operand> operands() {
    return List.copyOf(operands);
  }

  List<String> operators() {
    return List.copyOf(operators);
  }

  /** The conditional operators, each holding the expression between its question mark and colon. */
  List<SyntaxNode> conditionals() {
    return List.copyOf(conditionals);
  }
}
