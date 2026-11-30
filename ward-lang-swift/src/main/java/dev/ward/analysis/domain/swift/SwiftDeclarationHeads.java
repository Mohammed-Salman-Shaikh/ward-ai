package dev.ward.analysis.domain.swift;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.Optional;
import java.util.Set;

/** Reads the head of a Swift declaration: its attributes and the tokens before its name. */
final class SwiftDeclarationHeads {
  private static final String ATTRIBUTES = "attributes";
  private static final String ATTRIBUTE = "attribute";
  private static final String ATTRIBUTE_NAME = "attribute_name";
  private static final String HEAD_SUFFIX = "_head";
  private static final String TEXT = "text";

  private SwiftDeclarationHeads() {}

  /** Returns the head child of a declaration, or the declaration when its modifiers are direct. */
  static SyntaxNode head(final SyntaxNode declaration) {
    return declaration.children().stream()
        .filter(child -> child.kind().endsWith(HEAD_SUFFIX))
        .findFirst()
        .orElse(declaration);
  }

  /** Whether the head carries the attribute {@code @name}. */
  static boolean hasAttribute(final SyntaxNode head, final String name) {
    return SwiftTrees.child(head, ATTRIBUTES)
        .map(
            attributes ->
                attributes.children().stream()
                    .filter(child -> ATTRIBUTE.equals(child.kind()))
                    .anyMatch(attribute -> named(attribute, name))
        )
        .orElse(false);
  }

  private static boolean named(final SyntaxNode attribute, final String name) {
    return SwiftTrees.child(attribute, ATTRIBUTE_NAME)
        .map(found -> name.equals(SwiftTrees.compact(found)))
        .orElse(false);
  }

  /** Returns the first token of {@code node} in {@code wanted}, if no {@code stop} token is first. */
  static Optional<SyntaxNode> firstToken(
      final SyntaxNode node,
      final Set<String> wanted,
      final Set<String> stop
  ) {
    if (node.children().isEmpty()) {
      final Object text = node.fields().get(TEXT);
      return wanted.contains(text) ? Optional.of(node) : Optional.empty();
    }
    for (final SyntaxNode child : node.children()) {
      if (ATTRIBUTES.equals(child.kind())) {
        continue;
      }
      if (stops(child, stop)) {
        return Optional.empty();
      }
      final Optional<SyntaxNode> found = firstToken(child, wanted, stop);
      if (found.isPresent()) {
        return found;
      }
    }
    return Optional.empty();
  }

  private static boolean stops(final SyntaxNode child, final Set<String> stop) {
    return child.children().isEmpty() && stop.contains(child.fields().get(TEXT));
  }
}
