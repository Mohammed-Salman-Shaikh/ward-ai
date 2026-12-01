package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The names of a method that are checked, tested or assigned, so that nullness checks skip them. */
final class NullGuards {
  private static final Set<String> CHECKS = Set.of("requireNonNull", "nonNull", "isNull");
  private static final Set<String> EMPTINESS =
      Set.of(
          "CollectionUtils.isEmpty",
          "CollectionUtils.isNotEmpty",
          "ObjectUtils.isEmpty",
          "ObjectUtils.isNotEmpty",
          "StringUtils.hasText",
          "StringUtils.hasLength",
          "StringUtils.isEmpty",
          "StringUtils.isNotEmpty",
          "StringUtils.isBlank",
          "StringUtils.isNotBlank",
          "MapUtils.isEmpty",
          "MapUtils.isNotEmpty",
          "ArrayUtils.isEmpty",
          "ArrayUtils.isNotEmpty"
      );
  private NullGuards() {}

  /** Returns the names that a method checks against null, tests with instanceof or assigns. */
  static Set<String> guarded(final NullModel.Method method) {
    final Set<String> names = new HashSet<>();
    for (final SyntaxNode expression : NullSyntax.expressions(method.body())) {
      final List<SyntaxNode> parts = expression.children();
      final String operator = NullSyntax.operator(expression);
      if ("==".equals(operator) || "!=".equals(operator)) {
        names.add(NullSyntax.name(NullSyntax.isNull(parts.get(2)) ? parts.get(0) : parts.get(2)));
      } else if (NullFlow.ASSIGN.equals(operator)) {
        names.add(NullSyntax.name(parts.get(0)));
      } else if (parts.size() > 1 && "instanceof".equals(SyntaxWalk.text(parts.get(1)))) {
        names.add(NullSyntax.name(parts.get(0)));
      }
      NullFlow.call(expression)
          .filter(call -> checks(call) && !call.args().isEmpty())
          .ifPresent(call -> names.add(NullSyntax.name(call.args().get(0))));
    }
    return names;
  }

  /** Tells whether a call tests its first argument for null or for emptiness (which implies it). */
  private static boolean checks(final NullFlow.Call call) {
    final String receiver = call.receiver().substring(call.receiver().lastIndexOf('.') + 1);
    return CHECKS.contains(call.name()) || EMPTINESS.contains(receiver + "." + call.name());
  }

  /** Returns the names the body declares as locals, loop variables or lambda parameters. */
  static Set<String> declared(final NullModel.Method method) {
    final Set<String> names = new HashSet<>();
    if (method.body() != null) {
      SyntaxWalk.visits(method.body(), Set.of("variableDeclaratorId"))
          .forEach(visit -> names.add(SyntaxWalk.text(visit.node())));
    }
    return names;
  }
}
