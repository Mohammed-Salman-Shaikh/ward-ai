package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Tells the container kind that a value written as a literal or a constructor call has. */
final class ContainerLiterals {
  private static final String ATOM = "atom";
  private static final Map<String, ModifiedIterationCheck.Kind> CONSTRUCTORS =
      Map.of(
          "dict",
          ModifiedIterationCheck.Kind.DICT,
          "list",
          ModifiedIterationCheck.Kind.LIST,
          "set",
          ModifiedIterationCheck.Kind.SET
      );

  private ContainerLiterals() {}

  static Optional<ModifiedIterationCheck.Kind> kindOf(final SyntaxNode value) {
    final SyntaxNode node = UnassignedCallExpressionCheck.unwrap(value);
    if (ATOM.equals(node.kind())) {
      return literalKind(node);
    }
    final List<SyntaxNode> parts = node.children();
    if (ModifiedIterationCheck.ATOM_EXPR.equals(
        node.kind()
    ) && parts.size() == 2 && ModifiedIterationCheck.startsWith(
        parts.get(1),
        ModifiedIterationCheck.OPEN_CALL
    )) {
      return Optional.ofNullable(CONSTRUCTORS.get(SyntaxWalk.text(parts.get(0))));
    }
    return Optional.empty();
  }

  private static Optional<ModifiedIterationCheck.Kind> literalKind(final SyntaxNode atom) {
    final List<SyntaxNode> parts = atom.children();
    if (NameBindings.token(parts.get(0), ModifiedIterationCheck.OPEN_INDEX)) {
      return Optional.of(ModifiedIterationCheck.Kind.LIST);
    }
    if (!NameBindings.token(parts.get(0), "{")) {
      return Optional.empty();
    }
    final boolean pairs =
        parts.size() == 2
            || parts.get(1).children().stream()
                .anyMatch(part -> NameBindings.token(part, ":") || NameBindings.token(part, "**"));
    return Optional.of(pairs ? ModifiedIterationCheck.Kind.DICT : ModifiedIterationCheck.Kind.SET);
  }
}
