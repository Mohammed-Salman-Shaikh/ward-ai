package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Reports an assignment to the first parameter of a method, like pylint {@code
 * self-cls-assignment}: the method is defined directly in a class and is not a static method, and
 * the target is that parameter as a plain name in the method's own scope. A nested function is not a
 * method, so its parameters are free to change.
 */
public final class SelfClsAssignmentCheck implements RuleCheck {
  private static final Set<String> SCOPES = Set.of("funcdef", "classdef", "lambdef");
  private final String message;

  /**
   * Creates the check.
   *
   * @param message the message of each finding
   */
  public SelfClsAssignmentCheck(final String message) {
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    final List<RuleMatch> found = new ArrayList<>();
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, Set.of("funcdef"))) {
      if (isInstanceOrClassMethod(visit.ancestors())) {
        MethodSignature.of(visit.node())
            .filter(signature -> !signature.positional().isEmpty())
            .ifPresent(signature -> addAssignments(visit.node(), signature, found));
      }
    }
    return List.copyOf(found);
  }

  private void addAssignments(
      final SyntaxNode method,
      final MethodSignature signature,
      final List<RuleMatch> found
  ) {
    final String first = signature.positional().get(0).name();
    for (final SyntaxNode statement : FunctionBodies.ownScope(method, Set.of("expr_stmt"))) {
      for (final SyntaxNode target : NameBindings.targets(statement)) {
        if (NameBindings.bareName(target).filter(first::equals).isPresent()) {
          found.add(new RuleMatch(target.span(), message));
        }
      }
    }
  }

  private static boolean isInstanceOrClassMethod(final List<SyntaxNode> ancestors) {
    for (int index = ancestors.size() - 1; index >= 0; index--) {
      if (SCOPES.contains(ancestors.get(index).kind())) {
        return SyntaxKinds.CLASSDEF.equals(ancestors.get(index).kind())
            && !FunctionDecorators.decoratedWith(ancestors, "staticmethod");
      }
    }
    return false;
  }
}
