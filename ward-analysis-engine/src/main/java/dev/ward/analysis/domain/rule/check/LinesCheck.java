package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Fails each node of the given kinds that spans more lines than the limit. */
public final class LinesCheck implements RuleCheck {
  /** The fewest leaves a body has with code between its braces. */
  private static final int MIN_BODY_LEAVES = 2;

  private final Set<String> kinds;
  private final int max;
  private final String message;
  private final boolean countEmpty;
  private final String bodyKind;

  /**
   * Creates the check, which counts every line the node spans.
   *
   * @param kinds the node kinds to measure
   * @param max the largest allowed line count
   * @param message the message; {@code {value}} and {@code {max}} are filled in
   * @throws IllegalArgumentException if {@code max} is negative
   */
  public LinesCheck(final Set<String> kinds, final int max, final String message) {
    this(kinds, max, message, true);
  }

  /**
   * Creates the check.
   *
   * @param kinds the node kinds to measure
   * @param max the largest allowed line count
   * @param message the message; {@code {value}} and {@code {max}} are filled in
   * @param countEmpty whether blank and comment-only lines count; when not, only lines with code do
   * @throws IllegalArgumentException if {@code max} is negative
   */
  public LinesCheck(
      final Set<String> kinds,
      final int max,
      final String message,
      final boolean countEmpty
  ) {
    this(kinds, max, message, countEmpty, "");
  }

  /**
   * Creates the check.
   *
   * @param kinds the node kinds to measure
   * @param max the largest allowed line count
   * @param message the message; {@code {value}} and {@code {max}} are filled in
   * @param countEmpty whether blank and comment-only lines count; when not, only lines with code do
   * @param bodyKind when not empty, the kind of the child block to measure instead of the node, and
   *     counted as a text, line by line, without its braces
   * @throws IllegalArgumentException if {@code max} is negative
   */
  public LinesCheck(
      final Set<String> kinds,
      final int max,
      final String message,
      final boolean countEmpty,
      final String bodyKind
  ) {
    this.kinds = Set.copyOf(kinds);
    this.max = CheckSupport.nonNegative(max, "max");
    this.message = Objects.requireNonNull(message, "message");
    this.countEmpty = countEmpty;
    this.bodyKind = Objects.requireNonNull(bodyKind, "bodyKind");
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    final List<RuleMatch> matches = new ArrayList<>();
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, kinds)) {
      final SyntaxNode node = visit.node();
      final int lines = lines(node);
      if (lines > max) {
        matches.add(
            new RuleMatch(
                node.span(),
                CheckSupport.fill(message, String.valueOf(lines), String.valueOf(max))
            )
        );
      }
    }
    return List.copyOf(matches);
  }

  private int lines(final SyntaxNode node) {
    if (!bodyKind.isEmpty()) {
      return bodyCodeLines(node);
    }
    return countEmpty ? spanLines(node) : codeLines(node);
  }

  /**
   * Counts the non-blank text lines of the child block, braces excluded. A multi-line token such
   * as a raw string counts each of its non-blank lines; comments do not count.
   */
  private int bodyCodeLines(final SyntaxNode node) {
    final List<SyntaxNode> leaves =
        node.children().stream()
            .filter(child -> bodyKind.equals(child.kind()))
            .findFirst()
            .map(SyntaxWalk::leaves)
            .orElse(List.of());
    if (leaves.size() < MIN_BODY_LEAVES) {
      return 0;
    }
    final Set<Integer> codeLines = new HashSet<>();
    for (final SyntaxNode leaf : leaves.subList(1, leaves.size() - 1)) {
      final String[] parts = String.valueOf(leaf.fields().get("text")).split("\\R", -1);
      for (int i = 0; i < parts.length; i++) {
        if (!parts[i].isBlank()) {
          codeLines.add(leaf.span().startLine() + i);
        }
      }
    }
    return codeLines.size();
  }

  private static int spanLines(final SyntaxNode node) {
    return node.span().endLine() - node.span().startLine() + 1;
  }

  /** Counts the distinct lines that start a token of code; comments do not count. */
  private static int codeLines(final SyntaxNode node) {
    return (int)
        SyntaxWalk.leaves(node).stream()
            .mapToInt(leaf -> leaf.span().startLine())
            .distinct()
            .count();
  }
}
