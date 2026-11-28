package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fails each import whose last name is never used by its simple name in the unit. A name after a
 * dot (as in {@code Outer.Inner}) is not a use, and a plain comment is not a reference; only a
 * Javadoc {@code {@link}}, {@code @see} or {@code @throws} names a type. A star import is not
 * checked.
 */
public final class UnreferencedNameCheck implements RuleCheck {
  private static final String IMPORT_KIND = "importDeclaration";
  private static final String NAME_KIND = "identifier";
  private static final String STAR = "*";
  private static final String WORD_SEPARATOR = "\\W+";
  private static final String DOT = ".";
  private static final String JAVADOC_START = "/**";
  private static final Pattern JAVADOC_REFERENCE =
      Pattern.compile("(?:\\{@(?:link|linkplain|value)|@see|@throws|@exception)\\s+([\\w.$]+)");

  private final String message;

  /**
   * Creates the check.
   *
   * @param message the message; {@code {value}} is the unused name
   */
  public UnreferencedNameCheck(final String message) {
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    final Set<String> used = new HashSet<>();
    collectUsed(root, used);
    final List<RuleMatch> matches = new ArrayList<>();
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, Set.of(IMPORT_KIND))) {
      final SyntaxNode node = visit.node();
      final Optional<String> name = lastName(node);
      if (name.isPresent() && !used.contains(name.get()) && !isStar(node)) {
        matches.add(new RuleMatch(node.span(), CheckSupport.fill(message, name.get(), "")));
      }
    }
    return List.copyOf(matches);
  }

  private static Optional<String> lastName(final SyntaxNode importNode) {
    final List<SyntaxNode> names = new ArrayList<>();
    SyntaxWalk.descendants(importNode).stream()
        .filter(d -> NAME_KIND.equals(d.kind()))
        .forEach(names::add);
    if (names.isEmpty()) {
      return Optional.empty();
    }
    return Optional.of(SyntaxWalk.text(names.get(names.size() - 1)));
  }

  private static boolean isStar(final SyntaxNode importNode) {
    return SyntaxWalk.leaves(importNode).stream()
        .anyMatch(leaf -> STAR.equals(leaf.fields().get("text")));
  }

  /**
   * Collects the names used outside import declarations: identifier tokens that do not follow a
   * dot (a qualified name only uses its first part) and the names in Javadoc references.
   */
  private static void collectUsed(final SyntaxNode root, final Set<String> used) {
    boolean afterDot = false;
    for (final SyntaxNode node : tokens(root)) {
      final String text = node.fields().getOrDefault("text", "");
      if (SyntaxWalk.COMMENT_KIND.equals(node.kind())) {
        collectJavadocNames(text, used);
        continue;
      }
      if (!afterDot) {
        used.add(text);
      }
      afterDot = DOT.equals(text);
    }
  }

  private static void collectJavadocNames(final String comment, final Set<String> used) {
    if (!comment.startsWith(JAVADOC_START)) {
      return;
    }
    final Matcher matcher = JAVADOC_REFERENCE.matcher(comment);
    while (matcher.find()) {
      used.addAll(List.of(matcher.group(1).split(WORD_SEPARATOR)));
    }
  }

  /** The leaves and comments below {@code node} in source order, imports left out. */
  private static List<SyntaxNode> tokens(final SyntaxNode node) {
    final List<SyntaxNode> out = new ArrayList<>();
    collectTokens(node, out);
    return out;
  }

  private static void collectTokens(final SyntaxNode node, final List<SyntaxNode> out) {
    if (IMPORT_KIND.equals(node.kind())) {
      return;
    }
    if (node.children().isEmpty()) {
      out.add(node);
      return;
    }
    node.children().forEach(child -> collectTokens(child, out));
  }
}
