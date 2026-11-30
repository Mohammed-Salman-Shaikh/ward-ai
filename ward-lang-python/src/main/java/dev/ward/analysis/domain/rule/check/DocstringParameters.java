package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Reads the parameter names of a Python function, for {@link PythonDocstringCheck}. */
final class DocstringParameters {
  private static final String BLOCK = "block";
  private static final String TYPED_PARAMETER = "tfpdef";
  private static final String IDENTIFIER = "\\w+";

  private DocstringParameters() {}

  /** The names of the parameters of {@code function}, from its signature before the body. */
  static List<String> of(final SyntaxNode function) {
    final List<String> names = new ArrayList<>();
    final int bodyStart = bodyStart(function);
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(function, Set.of(TYPED_PARAMETER))) {
      final SyntaxNode parameter = visit.node();
      if (parameter.span().startOffset() < bodyStart) {
        firstIdentifier(parameter).ifPresent(names::add);
      }
    }
    return names;
  }

  private static int bodyStart(final SyntaxNode function) {
    return function.children().stream()
        .filter(child -> BLOCK.equals(child.kind()))
        .findFirst()
        .map(child -> child.span().startOffset())
        .orElse(Integer.MAX_VALUE);
  }

  private static Optional<String> firstIdentifier(final SyntaxNode parameter) {
    return SyntaxWalk.leaves(parameter).stream()
        .map(SyntaxWalk::text)
        .filter(text -> text.matches(IDENTIFIER))
        .findFirst();
  }
}
