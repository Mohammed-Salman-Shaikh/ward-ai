package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

/**
 * Fails each declaration that passes the filter when no comment sits immediately before its
 * wrapper. A declaration carrying the exempt annotation is never checked.
 */
public final class PrecedingCommentCheck implements RuleCheck {
  private static final String AT = "@";
  private static final String PUBLIC = "public";
  private static final Set<String> IMPLICITLY_PUBLIC_PARENTS =
      Set.of("interfaceDeclaration", "annotationTypeDeclaration");

  private final DeclarationFilter filter;
  private final Optional<String> exemptAnnotation;
  private final String message;

  /**
   * Creates the check.
   *
   * @param filter the declarations to check
   * @param exemptAnnotation an annotation name whose declarations are never checked, if any
   * @param message the message reported for an undocumented declaration
   */
  public PrecedingCommentCheck(
      final DeclarationFilter filter,
      final Optional<String> exemptAnnotation,
      final String message
  ) {
    this.filter = Objects.requireNonNull(filter, "filter");
    this.exemptAnnotation = Objects.requireNonNull(exemptAnnotation, "exemptAnnotation");
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    final List<RuleMatch> matches = new ArrayList<>();
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, filter.kinds())) {
      final Declaration declaration = Declaration.of(visit, filter.modifierKinds());
      final List<String> modifiers = declaration.modifiers();
      if (CheckSupport.admits(effective(visit, modifiers), filter.required(), filter.excluded())
          && !hasExemptAnnotation(modifiers)
          && !enclosedByHidden(visit)
          && !documented(declaration)) {
        matches.add(new RuleMatch(visit.node().span(), CheckSupport.fill(message, "", "")));
      }
    }
    return List.copyOf(matches);
  }

  /**
   * Tells whether an enclosing type lacks the required modifier. Checkstyle's scope follows the
   * enclosing types, so a public class inside a package-private one is not public API.
   */
  private boolean enclosedByHidden(final SyntaxWalk.Visit visit) {
    final List<SyntaxNode> ancestors = visit.ancestors();
    return IntStream.range(0, ancestors.size())
        .filter(i -> filter.kinds().contains(ancestors.get(i).kind()))
        .anyMatch(
            i -> lacksRequired(new SyntaxWalk.Visit(ancestors.get(i), ancestors.subList(0, i)))
        );
  }

  private boolean lacksRequired(final SyntaxWalk.Visit ancestor) {
    final List<String> modifiers =
        effective(ancestor, Declaration.of(ancestor, filter.modifierKinds()).modifiers());
    return filter.required().map(required -> !modifiers.contains(required)).orElse(false);
  }

  /** A type declared in an interface or annotation is implicitly public. */
  private List<String> effective(final SyntaxWalk.Visit visit, final List<String> modifiers) {
    final List<SyntaxNode> ancestors = visit.ancestors();
    final boolean inInterface =
        ancestors.reversed().stream()
            .filter(ancestor -> filter.kinds().contains(ancestor.kind()))
            .findFirst()
            .map(parent -> IMPLICITLY_PUBLIC_PARENTS.contains(parent.kind()))
            .orElse(false);
    if (!inInterface) {
      return modifiers;
    }
    final List<String> result = new ArrayList<>(modifiers);
    result.add(PUBLIC);
    return List.copyOf(result);
  }

  private boolean hasExemptAnnotation(final List<String> modifiers) {
    return exemptAnnotation.isPresent()
        && indexOfAnnotation(modifiers, exemptAnnotation.get()) >= 0;
  }

  /** Finds {@code @name} as two consecutive tokens; returns its index or -1. */
  private static int indexOfAnnotation(final List<String> modifiers, final String name) {
    for (int index = 0; index + 1 < modifiers.size(); index++) {
      if (AT.equals(modifiers.get(index)) && name.equals(modifiers.get(index + 1))) {
        return index;
      }
    }
    return -1;
  }

  private static boolean documented(final Declaration declaration) {
    return declaration
        .previousSibling()
        .map(sibling -> SyntaxWalk.COMMENT_KIND.equals(sibling.kind()))
        .orElse(false);
  }
}
