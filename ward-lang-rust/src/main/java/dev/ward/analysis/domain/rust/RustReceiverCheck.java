package dev.ward.analysis.domain.rust;

import dev.ward.analysis.domain.ir.Span;
import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reports an expression whose text matches one of the {@code patterns}, group 1 the receiver name
 * and group 2 its field path, when the receiver is typed as {@code accepts} wants. A receiver of a
 * type the file does not state is left alone.
 */
class RustReceiverCheck extends RustTypedCheck {
  private final List<Pattern> patterns;
  private final Predicate<Receiver> accepts;

  RustReceiverCheck(
      final String message,
      final List<Pattern> patterns,
      final Predicate<Receiver> accepts
  ) {
    super(message);
    this.patterns = List.copyOf(patterns);
    this.accepts = accepts;
  }

  @Override
  Span target(final SyntaxNode node, final Scope scope) {
    if (!RustKinds.EXPRESSION.equals(node.kind())) {
      return null;
    }
    final String text = RustTrees.text(node);
    for (final Pattern pattern : patterns) {
      final Matcher call = pattern.matcher(text);
      if (call.matches() && accepts.test(scope.receiver(call.group(1), call.group(2)))) {
        return node.span();
      }
    }
    return null;
  }
}
