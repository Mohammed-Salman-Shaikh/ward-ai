package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.FactNeed;
import dev.ward.analysis.domain.rule.RuleMatch;
import dev.ward.analysis.domain.types.FactKind;
import dev.ward.analysis.domain.types.SpanFacts;
import dev.ward.analysis.domain.types.UnitTypeFacts;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Reports a method that carries one of the given annotations while none of the annotations of its
 * enclosing types is one of the scope annotations. Annotations are compared by qualified name, as
 * the type facts resolve them, so an annotation of another library with the same simple name is not
 * reported. A method whose annotations are unknown is never reported.
 */
public final class MethodOutsideScopeCheck extends FactsCheck {
  private static final String MEMBER = "classBodyDeclaration";
  private static final FactNeed NEED = new FactNeed(Set.of(MEMBER), Set.of(FactKind.ANNOTATIONS));

  private final Set<String> annotations;
  private final Set<String> scopes;
  private final String message;

  /**
   * Creates the check.
   *
   * @param annotations qualified names of the annotations a reported method carries (any of them)
   * @param scopes qualified names of the annotations that make an enclosing type a valid home
   * @param message the message reported at the method
   */
  public MethodOutsideScopeCheck(
      final Set<String> annotations,
      final Set<String> scopes,
      final String message
  ) {
    super(NEED);
    this.annotations = Set.copyOf(annotations);
    this.scopes = Set.copyOf(scopes);
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  List<RuleMatch> check(final SyntaxNode root, final UnitTypeFacts types) {
    final List<RuleMatch> matches = new ArrayList<>();
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, Set.of(MEMBER))) {
      final SyntaxNode member = visit.node();
      final SpanFacts facts = types.at(member.span());
      if (MemberDeclarations.METHOD.equals(ClassMembers.declarationOf(member).kind())
          && facts.annotations().stream().anyMatch(annotations::contains)
          && facts.scopes().stream().noneMatch(scopes::contains)) {
        matches.add(CheckSupport.at(member.span(), message));
      }
    }
    return List.copyOf(matches);
  }
}
