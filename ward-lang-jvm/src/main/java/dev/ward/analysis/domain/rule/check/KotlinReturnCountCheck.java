package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Reports a Kotlin function with more {@code return} statements than the limit, as detekt's {@code
 * ReturnCount} does. Nested functions, anonymous functions, object literals and classes own their
 * returns; a labeled return inside a lambda leaves the lambda and is not counted. A function named
 * {@code equals} is exempt, as it is in detekt.
 */
public final class KotlinReturnCountCheck implements RuleCheck {
  private static final String FUNCTION = "functionDeclaration";
  private static final String JUMP = "jumpExpression";
  private static final String LAMBDA = "functionLiteral";
  private static final String RETURN = "return";
  private static final String LABELED_RETURN = "return@";
  private static final String EQUALS = "equals";
  private static final Set<String> OWN_BODIES =
      Set.of(FUNCTION, "anonymousFunction", "objectLiteral", "classDeclaration");

  private final String message;
  private final int max;

  /**
   * Creates the check.
   *
   * @param message the message of each finding; {@code {value}} is the count and {@code {max}} the
   *     limit
   * @param max the largest allowed count of returns in one function
   */
  public KotlinReturnCountCheck(final String message, final int max) {
    this.message = Objects.requireNonNull(message, "message");
    this.max = CheckSupport.nonNegative(max, "max");
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    final List<RuleMatch> found = new ArrayList<>();
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, Set.of(FUNCTION))) {
      final SyntaxNode function = visit.node();
      final int count = countReturns(function, false);
      if (count > max && !isEquals(function)) {
        found.add(
            CheckSupport.at(
                function.span(),
                CheckSupport.fill(message, String.valueOf(count), String.valueOf(max))
            )
        );
      }
    }
    return List.copyOf(found);
  }

  private static int countReturns(final SyntaxNode node, final boolean inLambda) {
    int total = 0;
    for (final SyntaxNode child : node.children()) {
      if (OWN_BODIES.contains(child.kind())) {
        continue;
      }
      if (JUMP.equals(child.kind()) && countsAsReturn(child, inLambda)) {
        total++;
      }
      total += countReturns(child, inLambda || LAMBDA.equals(child.kind()));
    }
    return total;
  }

  private static boolean countsAsReturn(final SyntaxNode jump, final boolean inLambda) {
    final String text = SyntaxWalk.text(jump);
    return text.startsWith(RETURN) && !(inLambda && text.startsWith(LABELED_RETURN));
  }

  private static boolean isEquals(final SyntaxNode function) {
    return function.children().stream()
        .anyMatch(c -> "identifier".equals(c.kind()) && EQUALS.equals(SyntaxWalk.text(c)));
  }
}
