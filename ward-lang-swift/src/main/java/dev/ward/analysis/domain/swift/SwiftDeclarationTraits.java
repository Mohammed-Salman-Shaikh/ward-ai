package dev.ward.analysis.domain.swift;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** What a Swift declaration says about itself: its modifiers, its supertypes and its doc comment. */
final class SwiftDeclarationTraits {
  private static final String COMMENT = "comment";
  private static final String TILDE = "~";
  private static final String INHERITANCE = "type_inheritance_clause";

  private SwiftDeclarationTraits() {}

  /** The tokens of the declaration before its keyword: attributes and modifiers. */
  static List<String> modifiers(final SyntaxNode node, final Set<String> keywords) {
    final List<String> tokens = new ArrayList<>();
    collectUntilKeyword(node, keywords, tokens);
    return tokens;
  }

  /** Adds the tokens in order and returns true once it reaches a keyword. */
  private static boolean collectUntilKeyword(
      final SyntaxNode node,
      final Set<String> keywords,
      final List<String> tokens
  ) {
    if (node.children().isEmpty()) {
      final String text = node.fields().get("text");
      if (text == null || COMMENT.equals(node.kind())) {
        return false;
      }
      if (keywords.contains(text)) {
        return true;
      }
      tokens.add(text);
      return false;
    }
    return node.children().stream().anyMatch(child -> collectUntilKeyword(child, keywords, tokens));
  }

  /** Whether the type or extension names a supertype other than a suppressed one like ~Copyable. */
  static boolean inherits(final SyntaxNode node) {
    return node.children().stream()
        .filter(child -> !isBodyOrGeneric(child))
        .anyMatch(
            child -> INHERITANCE.equals(child.kind())
                ? namesSupertype(child)
                : inherits(child)
        );
  }

  private static boolean isBodyOrGeneric(final SyntaxNode node) {
    final String kind = node.kind();
    return kind.endsWith("body") || kind.endsWith("members") || kind.startsWith("generic_");
  }

  private static boolean namesSupertype(final SyntaxNode clause) {
    return SwiftTrees.descendants(clause, "type_inheritance_item").stream()
        .anyMatch(item -> !TILDE.equals(SwiftTrees.leaves(item).getFirst().fields().get("text")));
  }

  /** Whether the item just before the declaration is a doc comment. */
  static boolean documented(final SyntaxNode node, final List<SyntaxNode> items) {
    final int start = node.span().startOffset();
    int low = 0;
    int high = items.size();
    while (low < high) {
      final int middle = (low + high) >>> 1;
      if (items.get(middle).span().startOffset() < start) {
        low = middle + 1;
      } else {
        high = middle;
      }
    }
    return low > 0 && SwiftOrphanedDocCommentCheck.isDoc(items.get(low - 1));
  }
}
