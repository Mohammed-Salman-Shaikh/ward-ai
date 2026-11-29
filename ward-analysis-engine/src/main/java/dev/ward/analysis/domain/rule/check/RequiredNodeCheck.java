package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Reports each node of the filter's kinds that lacks what the {@link Requirement} asks for. Every
 * non-empty part of the requirement must hold.
 */
public final class RequiredNodeCheck implements UnitCheck {
  private final NodeFilter filter;
  private final Requirement requirement;
  private final String message;

  /** Creates the check. */
  public RequiredNodeCheck(
      final NodeFilter filter,
      final Requirement requirement,
      final String message
  ) {
    this.filter = Objects.requireNonNull(filter, "filter");
    this.requirement = Objects.requireNonNull(requirement, "requirement");
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  public List<RuleMatch> check(final SyntaxNode root, final SourceFile file) {
    return filter.select(root, file).stream()
        .filter(v -> !requirement.met(v))
        .map(v -> CheckSupport.at(v.node().span(), message))
        .toList();
  }

  /**
   * What a node must have.
   *
   * @param child kinds of which a direct child must exist, if not empty
   * @param descendant kinds of which a descendant must exist, if not empty
   * @param skip kinds whose subtrees the descendant search does not enter
   * @param sibling kinds of which a sibling must exist, if not empty
   * @param emptyBody kind paths ({@code a>b}, from a descendant down) of body nodes that, when
   *     found without statements outside the skipped subtrees, exempt the node from the other parts
   */
  public record Requirement(
      Set<String> child,
      Set<String> descendant,
      Set<String> skip,
      Set<String> sibling,
      Set<String> emptyBody
  ) {
    /**
     * Copies the sets.
     *
     * @throws IllegalArgumentException if no part asks for anything
     */
    public Requirement {
      child = Set.copyOf(child);
      descendant = Set.copyOf(descendant);
      skip = Set.copyOf(skip);
      sibling = Set.copyOf(sibling);
      emptyBody = Set.copyOf(emptyBody);
      if (child.isEmpty() && descendant.isEmpty() && sibling.isEmpty()) {
        throw new IllegalArgumentException("a requirement needs a child, descendant or sibling");
      }
    }

    boolean met(final SyntaxWalk.Visit visit) {
      final SyntaxNode node = visit.node();
      return hasEmptyBody(node)
          || childMet(node) && descendantMet(node) && siblingMet(visit);
    }

    /** A body is empty when only punctuation tokens, written as 'x' kinds, remain in it. */
    private static boolean isEmpty(final SyntaxNode body) {
      return body.children().stream().allMatch(c -> c.kind().startsWith("'"));
    }

    private boolean hasEmptyBody(final SyntaxNode node) {
      return node.children().stream()
          .anyMatch(c -> isEmptyBodyAt(c) || !skip.contains(c.kind()) && hasEmptyBody(c));
    }

    private boolean isEmptyBodyAt(final SyntaxNode node) {
      return emptyBody.stream().anyMatch(path -> followsEmptyPath(node, path.split(">"), 0));
    }

    private static boolean followsEmptyPath(
        final SyntaxNode node,
        final String[] path,
        final int index
    ) {
      if (!node.kind().equals(path[index])) {
        return false;
      }
      return index == path.length - 1
          ? isEmpty(node)
          : node.children().stream().anyMatch(c -> followsEmptyPath(c, path, index + 1));
    }

    private boolean childMet(final SyntaxNode node) {
      return child.isEmpty() || hasChild(node, child);
    }

    private boolean descendantMet(final SyntaxNode node) {
      return descendant.isEmpty() || hasDescendant(node);
    }

    private boolean siblingMet(final SyntaxWalk.Visit visit) {
      return sibling.isEmpty() || hasSibling(visit);
    }

    private static boolean hasChild(final SyntaxNode node, final Set<String> kinds) {
      return node.children().stream().anyMatch(c -> kinds.contains(c.kind()));
    }

    private boolean hasDescendant(final SyntaxNode node) {
      return node.children().stream()
          .anyMatch(
              c -> descendant.contains(c.kind()) || !skip.contains(c.kind()) && hasDescendant(c)
          );
    }

    private boolean hasSibling(final SyntaxWalk.Visit visit) {
      final List<SyntaxNode> up = visit.ancestors();
      return !up.isEmpty()
          && up.get(up.size() - 1).children().stream()
              .anyMatch(c -> !c.equals(visit.node()) && sibling.contains(c.kind()));
    }
  }
}
