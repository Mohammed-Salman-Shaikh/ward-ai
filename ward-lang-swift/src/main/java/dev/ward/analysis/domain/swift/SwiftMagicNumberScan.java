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
  private static final String ARGUMENT = "function_call_argument";
  private static final String TUPLE_ELEMENT = "tuple_element";
  private static final String VALUE_MARKER = "{value}";
  private static final Set<String> SHIFTS = Set.of("<<", ">>");
  private static final Set<String> RANGES = Set.of("...", "..<");
  private static final Set<String> UI_COLOR_LABELS =
      Set.of(
          "white",
          "alpha",
          "red",
          "displayP3Red",
          "green",
          "blue",
          "hue",
          "saturation",
          "brightness",
          "cgColor",
          "ciColor",
          "resource",
          "patternImage"
      );
  private static final Set<String> COLOR_LITERAL_LABELS = Set.of("red", "green", "blue", "alpha");
  private static final Set<String> PLAIN_LITERALS =
      Set.of(NUMERIC, "string_literal", "boolean_literal");
  private static final int CALL_DEPTH = 4;
  private static final int LITERAL_TUPLE_DEPTH = 6;

  private final Set<Double> allowed;
  private final String message;
  private final Map<String, Predicate<SyntaxNode>> skipped;
  private final List<RuleMatch> matches = new ArrayList<>();
  private final List<SyntaxNode> path = new ArrayList<>();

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
            SwiftMagicNumberScan::isLiteralTuple,
            "raw_value_assignment",
            node -> true,
            "compilation_condition",
            node -> true,
            "postfix_expression",
            SwiftMagicNumberScan::isPreview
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
    path.add(node);
    if (EXPRESSION.equals(node.kind())) {
      expression(node);
    } else if (NUMERIC.equals(node.kind())) {
      report(node, false);
    } else {
      node.children().forEach(this::walk);
    }
    path.remove(path.size() - 1);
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
        || single && operand.wrappers() == 0 && colorComponent();
  }

  /** A literal that is the whole value of an initializer, or an operand of a range that is. */
  private boolean initializerValue(
      final SwiftExpressionShape.Operand operand,
      final boolean single,
      final String operator,
      final boolean atRoot
  ) {
    if (!isKind(1, INITIALIZER) && !isKind(1, DEFAULT_ARGUMENT)) {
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
        && !isKind(1, CONDITIONAL);
  }

  /** The argument of a color initializer that names a component. */
  private boolean colorComponent() {
    return uiColorArgument() || colorLiteralComponent();
  }

  private boolean uiColorArgument() {
    if (!isKind(1, ARGUMENT) || !isKind(CALL_DEPTH, "postfix_expression")) {
      return false;
    }
    final SyntaxNode call = ancestor(CALL_DEPTH);
    final String callee = SwiftTrees.compact(call.children().get(0));
    return UI_COLOR_LABELS.contains(label(ancestor(1)))
        && ("UIColor".equals(callee) || "UIColor.init".equals(callee));
  }

  private boolean colorLiteralComponent() {
    if (!isKind(1, TUPLE_ELEMENT) || !isKind(LITERAL_TUPLE_DEPTH, EXPRESSION)) {
      return false;
    }
    final SyntaxNode first = ancestor(LITERAL_TUPLE_DEPTH).children().get(0);
    return "error".equals(first.kind())
        && "#colorLiteral".equals(first.fields().get("text"))
        && COLOR_LITERAL_LABELS.contains(label(ancestor(1)));
  }

  private static String label(final SyntaxNode argument) {
    return SwiftTrees.child(argument, "label_identifier").map(SwiftTrees::compact).orElse("");
  }

  /** The ancestor {@code up} levels above the expression being read; 0 is that expression. */
  private SyntaxNode ancestor(final int up) {
    final int index = path.size() - 1 - up;
    return index >= 0 ? path.get(index) : path.get(0);
  }

  private boolean isKind(final int up, final String kind) {
    return path.size() > up && kind.equals(path.get(path.size() - 1 - up).kind());
  }

  private void report(final SyntaxNode literal, final boolean exempt) {
    final String text = SwiftTrees.compact(literal.children().get(literal.children().size() - 1));
    if (!exempt && SwiftMagicNumbers.isMagic(text, allowed)) {
      matches.add(SwiftTrees.at(literal, message.replace(VALUE_MARKER, text)));
    }
  }

  /** A binding whose value is a tuple of plain literals, like {@code let (low, high) = (1, 9)}. */
  private static boolean isLiteralTuple(final SyntaxNode binding) {
    final SyntaxNode value =
        SwiftTrees.child(binding, INITIALIZER)
            .flatMap(initializer -> SwiftTrees.child(initializer, EXPRESSION))
            .orElse(null);
    final SyntaxNode tuple = value == null ? null : descend(value, "tuple_expression");
    return tuple != null
        && SwiftTrees.descendants(tuple, TUPLE_ELEMENT).stream()
            .allMatch(SwiftMagicNumberScan::isPlainLiteral);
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

  /** Whether the call is a {@code #Preview} macro expansion. */
  private static boolean isPreview(final SyntaxNode node) {
    SyntaxNode current = node;
    while ("postfix_expression".equals(current.kind()) && !current.children().isEmpty()) {
      current = current.children().get(0);
    }
    final List<SyntaxNode> kids = current.children();
    return "primary_expression".equals(current.kind())
        && kids.size() > 1
        && "#".equals(kids.get(0).fields().get("text"))
        && "Preview".equals(SwiftTrees.compact(kids.get(1)));
  }
}
