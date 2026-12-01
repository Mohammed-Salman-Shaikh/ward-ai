package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Reports a method named {@code equals} with parameters that are not exactly one {@code Object},
 * since it overloads {@code Object.equals} instead of overriding it. The parameter's type node decides:
 * {@code final}, annotations such as {@code @Nullable}, and the package {@code java.lang} do not
 * change that a parameter is an {@code Object}. A method with no parameter is not read as an
 * attempt to override {@code equals(Object)}.
 */
public final class SuspiciousEqualsNameCheck implements UnitCheck {
  private static final String METHOD = "methodDeclaration";
  private static final String EQUALS = "equals";

  private final String message;

  /**
   * Creates the check.
   *
   * @param message the message reported at the method
   */
  public SuspiciousEqualsNameCheck(final String message) {
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  public List<RuleMatch> check(final SyntaxNode root, final SourceFile file) {
    return SyntaxWalk.visits(root, Set.of(METHOD)).stream()
        .map(SyntaxWalk.Visit::node)
        .filter(method -> EQUALS.equals(TypeMethods.name(method)))
        .filter(SuspiciousEqualsNameCheck::overloadsObject)
        .map(method -> CheckSupport.at(method.span(), message))
        .toList();
  }

  private static boolean overloadsObject(final SyntaxNode method) {
    final List<String> types = TypeMethods.parameterTypes(method);
    return !types.isEmpty() && !(types.size() == 1 && TypeMethods.isObject(types.get(0)));
  }
}
