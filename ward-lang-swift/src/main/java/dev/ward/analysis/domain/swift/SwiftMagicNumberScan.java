package dev.ward.analysis.domain.swift;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/** One walk over the tree of a file for {@link SwiftNoMagicNumbersCheck}. */
final class SwiftMagicNumberScan {
  private static final String EXPRESSION = "expression";
  private static final String NUMERIC = "numeric_literal";
  private static final String INITIALIZER = "initializer";
  private static final String DEFAULT_ARGUMENT = "default_argument_clause";
  private static final String CONDITIONAL = "conditional_operator";
  private static final String VALUE_MARKER = "{value}";
  private static final Set<String> SHIFTS = Set.of("<<", ">>");
  private static final Set<String> RANGES = Set.of("...", "..<");

  private final Set<Double> allowed;
  private final String message;
  private final Map<String, Predicate<SyntaxNode>> skipped;
  private final List<RuleMatch> matches = new ArrayList<>();
  private final SwiftScanPath path = new SwiftScanPath();

  SwiftMagicNumberScan(
      final Set<Double> allowed,
      final String message,
      final SwiftTestSuites suites
  ) {
    this.allowed = Set.copyOf(allowed);
    this.message = message;
    this.skipped =
        Map.of(
            "class_declaration",
            node -> suites.isTestClass(node) || SwiftTestSuites.isSuite(node),
            "struct_declaration",
            SwiftTestSuites::isSuite,
            "enum_declaration",
            SwiftTestSuites::isSuite,
            "extension_declaration",
            suites::extendsTestClass,
            "function_declaration",
            SwiftTestSuites::isTest,
            "pattern_initializer",
            SwiftMagicNumberSkips::isLiteralTuple,
            "raw_value_assignment",
            node -> true,
            "compilation_condition",
            node -> true,
            "postfix_expression",
            SwiftMagicNumberSkips::isPreview
        );
  }

  List<RuleMatch> run(final SyntaxNode root) {
    walk(root);
    return List.copyOf(matches);
  }

  private void walk(final SyntaxNode node) {
    if (skipped.getOrDefault(node.kind(), other -> false).test(node)) {
      return;
    }
    path.enter(node);
    if (EXPRESSION.equals(node.kind())) {
      expression(node);
    } else if (NUMERIC.equals(node.kind())) {
      report(node, false);
    } else {
      node.children().forEach(this::walk);
    }
    path.leave();
  }

  private void expression(final SyntaxNode node) {
    final SwiftExpressionShape shape = new SwiftExpressionShape(node);
    final SwiftOperatorFold fold = new SwiftOperatorFold(shape.operators());
    final List<SwiftExpressionShape.Operand> operands = shape.operands();
    for (int index = 0; index < operands.size(); index++) {
      final SwiftExpressionShape.Operand operand = operands.get(index);
      if (operand.literal() == null) {
        walk(operand.node());
      } else {
        report(operand.literal(), exempt(operand, index, shape, fold));
      }
    }
    shape.conditionals().forEach(this::walk);
  }

  /** Whether the literal operand is one that the rule allows by its place. */
  private boolean exempt(
      final SwiftExpressionShape.Operand operand,
      final int index,
      final SwiftExpressionShape shape,
      final SwiftOperatorFold fold
  ) {
    final boolean single = shape.operands().size() == 1;
    final String operator = fold.operatorOf(index);
    return initializerValue(operand, single, operator, fold.belongsToRoot(index))
        || shiftOperand(operand, operator, fold.belongsToRoot(index))
        || single && operand.wrappers() == 0 && SwiftColorComponents.isComponent(path);
  }

  /** A literal that is the whole value of an initializer, or an operand of a range that is. */
  private boolean initializerValue(
      final SwiftExpressionShape.Operand operand,
      final boolean single,
      final String operator,
      final boolean atRoot
  ) {
    if (!path.isKind(1, INITIALIZER) && !path.isKind(1, DEFAULT_ARGUMENT)) {
      return false;
    }
    if (single) {
      return operand.wrappers() <= 1;
    }
    return operand.wrappers() == 0 && atRoot && RANGES.contains(operator);
  }

  /** A literal beside a shift operator, unless the shift is part of a larger expression. */
  private boolean shiftOperand(
      final SwiftExpressionShape.Operand operand,
      final String operator,
      final boolean atRoot
  ) {
    return operand.wrappers() == 0
        && atRoot
        && SHIFTS.contains(operator)
        && !path.isKind(1, CONDITIONAL);
  }

  private void report(final SyntaxNode literal, final boolean exempt) {
    final String text = SwiftTrees.compact(literal.children().get(literal.children().size() - 1));
    if (!exempt && SwiftMagicNumbers.isMagic(text, allowed)) {
      matches.add(SwiftTrees.at(literal, message.replace(VALUE_MARKER, text)));
    }
  }
}
