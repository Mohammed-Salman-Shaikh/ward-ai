package dev.ward.analysis.domain.python;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.function.Consumer;

/** Handles the names of the patterns of a {@code match} statement. */
final class PythonPatterns {
  private final PythonBindings bindings;
  private final Consumer<SyntaxNode> visit;

  PythonPatterns(final PythonBindings bindings, final Consumer<SyntaxNode> visit) {
    this.bindings = bindings;
    this.visit = visit;
  }

  /** A capture pattern ({@code case other:}, {@code as name}, {@code *rest}) binds its name. */
  void patternCapture(final SyntaxNode node) {
    bindings.assign(node.children().get(0), false);
  }

  /** In a dotted value pattern ({@code case Kind.PUBLIC:}) only the first name is read. */
  void attribute(final SyntaxNode node) {
    visit.accept(node.children().get(0));
  }

  /** In a keyword pattern ({@code Point(x=a)}) the keyword is an attribute, not a read. */
  void keywordPattern(final SyntaxNode node) {
    visit.accept(node.children().get(2));
  }
}
