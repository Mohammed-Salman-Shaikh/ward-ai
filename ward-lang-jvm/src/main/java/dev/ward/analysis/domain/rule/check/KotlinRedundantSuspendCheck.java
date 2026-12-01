package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.FactNeed;
import dev.ward.analysis.domain.rule.FlowView;
import dev.ward.analysis.domain.rule.RuleMatch;
import dev.ward.analysis.domain.rule.ScopeView;
import dev.ward.analysis.domain.types.CallTarget;
import dev.ward.analysis.domain.types.FactKind;
import dev.ward.analysis.domain.types.TypeRef;
import dev.ward.analysis.domain.types.UnitTypeFacts;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reports a {@code suspend} function whose body has no suspension point: every call in it resolves
 * to a function without a {@code Continuation} parameter. A body with a call that is unresolved, or
 * that resolves to a suspend function, is never reported, because the call may suspend. Nor is a
 * body that reads the {@code coroutineContext} property, which only a suspend function can read, or
 * a member that another declaration may override: {@code override}, {@code open}, {@code abstract},
 * {@code actual}, {@code expect}, and a non-private member of an interface, which is open without a
 * keyword.
 */
public final class KotlinRedundantSuspendCheck implements RuleCheck {
  private static final String FUNCTION = "functionDeclaration";
  private static final String BODY = "functionBody";
  private static final Pattern CALLEE = Pattern.compile("(\\w+)$");
  private static final String POSTFIX = "postfixUnaryExpression";
  private static final String OPERATION = "postfixUnaryOperation";
  private static final String CALL_SUFFIX = "callSuffix";
  private static final String CONTINUATION = "kotlin.coroutines.Continuation";
  private static final FactNeed NEED = new FactNeed(Set.of(POSTFIX), Set.of(FactKind.CALL));

  private final String message;

  /**
   * Creates the check.
   *
   * @param message the message reported at the {@code suspend} modifier
   */
  public KotlinRedundantSuspendCheck(final String message) {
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
    final Set<String> suspending = KotlinSuspendModifiers.suspendingNames(root);
    return SyntaxWalk.visits(root, Set.of(FUNCTION)).stream()
        .flatMap(visit -> redundant(visit, types, suspending).stream())
        .map(modifier -> CheckSupport.at(modifier.span(), message))
        .toList();
  }

  /** Returns the {@code suspend} modifier of {@code function} when its body cannot suspend. */
  private static Optional<SyntaxNode> redundant(
      final SyntaxWalk.Visit visit,
      final UnitTypeFacts types,
      final Set<String> suspending
  ) {
    final SyntaxNode function = visit.node();
    final Optional<SyntaxNode> body =
        function.children().stream().filter(child -> BODY.equals(child.kind())).findFirst();
    return KotlinSuspendModifiers.suspendModifier(function)
        .filter(modifier -> !KotlinSuspendModifiers.isOverridable(function))
        .filter(modifier -> !KotlinSuspendModifiers.isInterfaceMember(function, visit.ancestors()))
        .filter(modifier -> body.isPresent() && !maySuspend(body.get(), types, suspending));
  }

  private static boolean maySuspend(
      final SyntaxNode body,
      final UnitTypeFacts types,
      final Set<String> suspending
  ) {
    return KotlinSuspendModifiers.readsCoroutineContext(body)
        || SyntaxWalk.visits(body, Set.of(POSTFIX)).stream()
            .map(SyntaxWalk.Visit::node)
            .filter(KotlinRedundantSuspendCheck::isCall)
            .anyMatch(call -> callsSuspending(call, suspending) || mayBeSuspending(call, types));
  }

  /** Returns whether the call names a {@code suspend} function declared in the same unit. */
  private static boolean callsSuspending(final SyntaxNode call, final Set<String> suspending) {
    final String text = SyntaxWalk.text(call);
    final int open = text.indexOf('(');
    final Matcher callee = CALLEE.matcher(open < 0 ? text : text.substring(0, open));
    return callee.find() && suspending.contains(callee.group(1));
  }

  private static boolean isCall(final SyntaxNode postfix) {
    return postfix.children().stream()
        .filter(child -> OPERATION.equals(child.kind()))
        .anyMatch(
            child -> child.children().stream().anyMatch(part -> CALL_SUFFIX.equals(part.kind()))
        );
  }

  private static boolean mayBeSuspending(final SyntaxNode call, final UnitTypeFacts types) {
    final Optional<CallTarget> target = types.callTarget(call.span());
    return target.isEmpty()
        || target.get().parameters().stream().anyMatch(KotlinRedundantSuspendCheck::isContinuation);
  }

  private static boolean isContinuation(final TypeRef type) {
    return CONTINUATION.equals(type.name());
  }
}
