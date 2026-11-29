package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Reports each public property of a file or of a type that has no KDoc comment. A property counts
 * when it is a member or top-level, not {@code override}, and every enclosing type is public too.
 * Properties declared in a primary constructor are not reported.
 */
public final class KotlinUndocumentedPropertyCheck implements UnitCheck {
  private static final Set<String> TYPES = Set.of("classDeclaration", "objectDeclaration");
  private static final Set<String> OVERRIDE = Set.of("override");
  private static final Set<String> MEMBER_PARENTS =
      Set.of("classMemberDeclaration", "topLevelObject");
  private static final Set<String> PROPERTY = Set.of("propertyDeclaration");

  private final String message;

  /**
   * Creates the check.
   *
   * @param message the message reported at each undocumented property
   */
  public KotlinUndocumentedPropertyCheck(final String message) {
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  public List<RuleMatch> check(final SyntaxNode root, final SourceFile file) {
    final KotlinDocs docs = new KotlinDocs(root);
    final List<RuleMatch> matches = new ArrayList<>();
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, PROPERTY)) {
      final SyntaxNode property = visit.node();
      if (isPublicMember(visit) && docs.documenting(property).isEmpty()) {
        matches.add(CheckSupport.at(property.span(), message));
      }
    }
    return List.copyOf(matches);
  }

  private static boolean isPublicMember(final SyntaxWalk.Visit visit) {
    final List<SyntaxNode> ancestors = visit.ancestors();
    return !ancestors.isEmpty()
        && MEMBER_PARENTS.contains(ancestors.get(ancestors.size() - 1).kind())
        && KotlinDocs.isPublic(visit.node())
        && KotlinDocs.hasNoModifier(visit.node(), OVERRIDE)
        && ancestors.stream()
            .filter(ancestor -> TYPES.contains(ancestor.kind()))
            .allMatch(KotlinDocs::isPublic);
  }
}
