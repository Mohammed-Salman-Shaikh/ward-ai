package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.FactNeed;
import dev.ward.analysis.domain.rule.FlowView;
import dev.ward.analysis.domain.rule.RuleMatch;
import dev.ward.analysis.domain.rule.ScopeView;
import dev.ward.analysis.domain.types.CallTarget;
import dev.ward.analysis.domain.types.FactKind;
import dev.ward.analysis.domain.types.TypeMembers;
import dev.ward.analysis.domain.types.TypeRef;
import dev.ward.analysis.domain.types.UnitTypeFacts;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Reports each call by what the resolved target and the receiver's type declare: the annotations of
 * the called method or of its type, and the supertypes of the receiver. A call whose facts are
 * unknown is never reported.
 */
public final class CallFactsCheck implements RuleCheck {
  private static final String EXPRESSION = "expression";
  private static final FactNeed NEED =
      new FactNeed(Set.of(EXPRESSION), Set.of(FactKind.CALL, FactKind.TYPE, FactKind.MEMBERS));

  private final Criteria criteria;
  private final String message;

  /**
   * What a reported call meets; an empty set or pattern places no limit.
   *
   * @param declaringTypes qualified names of the type that declares the called method
   * @param names names of the called method
   * @param parameterLists the declaring type and declared parameter types of the called method as
   *     {@code type#int,byte[]} (comma-joined, with array brackets), one of which it has
   * @param methodAnnotations qualified names of annotations of the called method, one of which it
   *     has
   * @param declaringAnnotations qualified names of annotations of the declaring type, one of which
   *     it has
   * @param receiverAncestors qualified names of types the receiver's type is or extends, one of
   *     which it is
   * @param text a pattern found in the compact text of the call, empty for any text
   * @param ignored whether the call must be a statement, so that its result is dropped
   * @param outsideResource whether the call must be neither a try resource nor returned
   */
  public record Criteria(
      Set<String> declaringTypes,
      Set<String> names,
      Set<String> parameterLists,
      Set<String> methodAnnotations,
      Set<String> declaringAnnotations,
      Set<String> receiverAncestors,
      Pattern text,
      boolean ignored,
      boolean outsideResource
  ) {
    /** Copies the sets. */
    public Criteria {
      declaringTypes = Set.copyOf(declaringTypes);
      names = Set.copyOf(names);
      parameterLists = Set.copyOf(parameterLists);
      methodAnnotations = Set.copyOf(methodAnnotations);
      declaringAnnotations = Set.copyOf(declaringAnnotations);
      receiverAncestors = Set.copyOf(receiverAncestors);
      Objects.requireNonNull(text, "text");
    }
  }

  /**
   * Creates the check.
   *
   * @param criteria what a reported call meets
   * @param message the message reported at the call
   */
  public CallFactsCheck(final Criteria criteria, final String message) {
    this.criteria = Objects.requireNonNull(criteria, "criteria");
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  public FactNeed needs() {
    return NEED;
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    return List.of();
  }

  @Override
  public List<RuleMatch> matches(
      final SyntaxNode root,
      final FlowView flow,
      final ScopeView scopes,
      final UnitTypeFacts types,
      final SourceUnit unit
  ) {
    final List<RuleMatch> matches = new ArrayList<>();
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, Set.of(EXPRESSION))) {
      final SyntaxNode call = visit.node();
      final Optional<CallTarget> target = types.callTarget(call.span());
      if (target.isPresent() && meets(call, visit, target.get(), types)) {
        matches.add(CheckSupport.at(call.span(), message));
      }
    }
    return List.copyOf(matches);
  }

  private boolean meets(
      final SyntaxNode call,
      final SyntaxWalk.Visit visit,
      final CallTarget target,
      final UnitTypeFacts types
  ) {
    return targetMeets(target)
        && receiverMeets(call, types)
        && criteria.text().matcher(SyntaxWalk.text(call)).find()
        && (!criteria.ignored() || CallPlacement.isStatement(call, visit))
        && (!criteria.outsideResource() || CallPlacement.outsideResource(visit));
  }

  private boolean targetMeets(final CallTarget target) {
    return (criteria.declaringTypes().isEmpty()
        || criteria.declaringTypes().contains(target.declaringType().name()))
        && (criteria.names().isEmpty() || criteria.names().contains(target.name()))
        && (criteria.parameterLists().isEmpty()
            || criteria.parameterLists().contains(parameterList(target)))
        && shares(criteria.methodAnnotations(), target.annotations())
        && shares(criteria.declaringAnnotations(), target.declaringAnnotations());
  }

  private static String parameterList(final CallTarget target) {
    return target.declaringType().name()
        + "#"
        + target.parameters().stream().map(TypeRef::display).collect(Collectors.joining(","));
  }

  private static boolean shares(final Set<String> wanted, final List<String> found) {
    return wanted.isEmpty() || !Collections.disjoint(wanted, found);
  }

  private boolean receiverMeets(final SyntaxNode call, final UnitTypeFacts types) {
    if (criteria.receiverAncestors().isEmpty()) {
      return true;
    }
    final List<SyntaxNode> parts = call.children();
    if (parts.isEmpty() || !EXPRESSION.equals(parts.get(0).kind())) {
      return false;
    }
    final Set<String> known = new HashSet<>();
    types.typeOf(parts.get(0).span()).map(TypeRef::name).ifPresent(known::add);
    types
        .membersOf(parts.get(0).span())
        .map(TypeMembers::ancestors)
        .ifPresent(ancestors -> ancestors.forEach(ancestor -> known.add(ancestor.name())));
    return !Collections.disjoint(known, criteria.receiverAncestors());
  }
}
