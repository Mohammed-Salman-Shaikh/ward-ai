package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Reports a function whose blocks nest deeper than {@code max}, as detekt's {@code
 * NestedBlockDepth} does. An {@code if}, {@code when}, loop, {@code try} and the lambda of {@code
 * run}, {@code let}, {@code apply}, {@code with}, {@code use} or {@code forEach} each add one
 * level. An {@code else if} adds none, and neither does an {@code if} that is the unbraced body of
 * another {@code if} or a loop. As detekt does, a call to any other function is not entered.
 * Functions declared inside the function add to its depth and are also reported on their own.
 */
public final class KotlinNestingDepthCheck implements RuleCheck {
  private static final String FUNCTION = "functionDeclaration";
  private static final String NAME = "simpleIdentifier";
  private static final String IF = "ifExpression";
  private static final String BODY = "controlStructureBody";
  private static final String UNARY = "postfixUnaryExpression";
  private static final String OPERATION = "postfixUnaryOperation";
  private static final String CALL = "callSuffix";
  private static final String LAMBDA = "annotatedLambda";
  private static final Set<String> NESTING =
      Set.of(
          "whenExpression",
          "tryExpression",
          "forExpression",
          "whileExpression",
          "doWhileExpression"
      );
  private static final Set<String> BODY_OWNERS =
      Set.of(IF, "forExpression", "whileExpression", "doWhileExpression");
  private static final Set<String> NESTING_CALLS =
      Set.of("run", "let", "apply", "with", "use", "forEach");
  private static final Set<String> SKIP =
      Set.of(
          "modifierList",
          "functionModifierList",
          "annotation",
          "typeParameters",
          "receiverType",
          "type",
          "contextParameters"
      );

  private final int max;
  private final String message;

  /**
   * Creates the check.
   *
   * @param max the largest allowed depth
   * @param message the message; {@code {value}} is the depth and {@code {max}} the limit
   */
  public KotlinNestingDepthCheck(final int max, final String message) {
    this.max = CheckSupport.nonNegative(max, "max");
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    final List<RuleMatch> found = new ArrayList<>();
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, Set.of(FUNCTION))) {
      final Optional<SyntaxNode> name = SyntaxWalk.firstDescendant(visit.node(), NAME, SKIP);
      final int depth = deepest(visit.node(), 0, false);
      if (name.isPresent() && depth > max) {
        found.add(
            CheckSupport.at(
                name.get().span(),
                CheckSupport.fill(message, String.valueOf(depth), String.valueOf(max))
            )
        );
      }
    }
    return List.copyOf(found);
  }

  /**
   * Returns the deepest level reached below {@code node}. {@code unbraced} tells that the node is
   * the whole unbraced body of an {@code if} or a loop.
   */
  private static int deepest(final SyntaxNode node, final int depth, final boolean unbraced) {
    if (UNARY.equals(node.kind())) {
      return unary(node, depth, unbraced);
    }
    final int own = depth + (opens(node, unbraced) ? 1 : 0);
    int deepest = own;
    for (final SyntaxNode child : node.children()) {
      deepest = Math.max(deepest, deepest(child, own, isUnbracedBody(node, child, unbraced)));
    }
    return deepest;
  }

  private static boolean opens(final SyntaxNode node, final boolean unbraced) {
    return NESTING.contains(node.kind()) || IF.equals(node.kind()) && !unbraced;
  }

  private static boolean isUnbracedBody(
      final SyntaxNode parent,
      final SyntaxNode child,
      final boolean unbraced
  ) {
    if (BODY.equals(child.kind())) {
      return BODY_OWNERS.contains(parent.kind());
    }
    return unbraced && parent.children().size() == 1;
  }

  /** A chain of calls and member accesses: a call to a function that does not nest is skipped. */
  private static int unary(final SyntaxNode node, final int depth, final boolean unbraced) {
    final List<SyntaxNode> parts = node.children();
    final boolean call = isCall(parts);
    int deepest = depth;
    for (int index = 0; index < parts.size(); index++) {
      final SyntaxNode part = parts.get(index);
      deepest =
          Math.max(
              deepest,
              call && index == 1
                  ? call(node, part, depth)
                  : deepest(part, depth, unbraced && parts.size() == 1)
          );
    }
    return deepest;
  }

  private static boolean isCall(final List<SyntaxNode> parts) {
    return parts.size() > 1
        && calleeName(parts.get(0)).isPresent()
        && OPERATION.equals(parts.get(1).kind())
        && parts.get(1).children().stream().anyMatch(part -> CALL.equals(part.kind()));
  }

  private static int call(final SyntaxNode node, final SyntaxNode operation, final int depth) {
    final String name = calleeName(node.children().get(0)).orElse("");
    if (!NESTING_CALLS.contains(name)) {
      return depth;
    }
    final boolean lambda = SyntaxWalk.descendants(operation).stream()
        .anyMatch(part -> LAMBDA.equals(part.kind()));
    final int inside = depth + (lambda ? 1 : 0);
    return Math.max(inside, deepest(operation, inside, false));
  }

  private static Optional<String> calleeName(final SyntaxNode head) {
    SyntaxNode current = head;
    while (!NAME.equals(current.kind()) && current.children().size() == 1) {
      current = current.children().get(0);
    }
    return NAME.equals(current.kind()) ? Optional.of(SyntaxWalk.text(current)) : Optional.empty();
  }
}
