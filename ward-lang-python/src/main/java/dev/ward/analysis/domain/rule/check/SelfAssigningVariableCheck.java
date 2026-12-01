package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Reports a statement that assigns a name or attribute to itself, like pylint {@code
 * self-assigning-variable}. In a class body the right side reads the enclosing scope, so {@code X =
 * X} there copies a name into the class and is not reported.
 */
public final class SelfAssigningVariableCheck implements RuleCheck {
  private static final Pattern SELF_ASSIGNMENT = Pattern.compile(
      "^([A-Za-z_][\\w.]*)\\s*=\\s*\\1$"
  );
  private static final Set<String> STATEMENTS = Set.of("expr_stmt");

  private final String message;

  /**
   * Creates the check.
   *
   * @param message the message of each finding
   */
  public SelfAssigningVariableCheck(final String message) {
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    final List<RuleMatch> found = new ArrayList<>();
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, STATEMENTS)) {
      if (SELF_ASSIGNMENT.matcher(SyntaxWalk.text(visit.node())).matches()
          && ClassIndex.nearestScopeClass(visit.ancestors()).isEmpty()) {
        found.add(new RuleMatch(visit.node().span(), message));
      }
    }
    return List.copyOf(found);
  }
}
