package dev.ward.analysis.domain.rust;

import dev.ward.analysis.domain.ir.SyntaxNode;

/** Reads the outer attributes of a Rust item or statement. */
final class RustAttributes {
  private RustAttributes() {}

  /** Whether {@code node} has a {@code #[cfg(..)]} attribute, so another build may drop it. */
  static boolean configured(final SyntaxNode node) {
    return RustTrees.children(node, "outerAttribute").stream()
        .anyMatch(attribute -> RustTrees.text(attribute).startsWith("#[cfg("));
  }

  /**
   * Whether {@code node} has a {@code #[cfg(..)]} attribute, so that another configuration may be
   * the one that uses it, or an {@code allow} of an unused or dead-code lint.
   */
  static boolean silencesUnused(final SyntaxNode node) {
    return RustTrees.children(node, "outerAttribute").stream()
        .map(RustTrees::text)
        .anyMatch(
            text ->
                text.startsWith("#[cfg(")
                    || (text.startsWith("#[allow(") || text.startsWith("#[expect("))
                    && (text.contains("unused") || text.contains("dead_code"))
        );
  }
}
