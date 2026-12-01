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
import java.util.stream.Collectors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reports a {@code suspend} function whose body has no suspension point: every call in it resolves
 * to a function without a {@code Continuation} parameter. A body with a call that is unresolved, or
 * that resolves to a suspend function, is never reported, because the call may suspend.
 */
public final class KotlinRedundantSuspendCheck implements RuleCheck {
  private static final String FUNCTION = "functionDeclaration";
  private static final String BODY = "functionBody";
  private static final String MODIFIER = "functionModifier";
  private static final String IDENTIFIER = "identifier";
  private static final String SUSPEND = "suspend";
  private static final String MODIFIER_LIST = "functionModifierList";
  private static final Set<String> OVERRIDABLE =
      Set.of("override", "open", "abstract", "actual", "expect");
  private static final Set<String> OVERRIDABLE_KINDS =
      Set.of("memberModifier", "inheritanceModifier", "platformModifier");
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
    final Set<String> suspending = suspendingNames(root);
    return SyntaxWalk.visits(root, Set.of(FUNCTION)).stream()
        .map(SyntaxWalk.Visit::node)
        .flatMap(function -> redundant(function, types, suspending).stream())
        .map(modifier -> CheckSupport.at(modifier.span(), message))
        .toList();
  }

  /** Returns the {@code suspend} modifier of {@code function} when its body cannot suspend. */
  private static Optional<SyntaxNode> redundant(
      final SyntaxNode function,
      final UnitTypeFacts types,
      final Set<String> suspending
  ) {
    final Optional<SyntaxNode> body =
        function.children().stream().filter(child -> BODY.equals(child.kind())).findFirst();
    return suspendModifier(function)
        .filter(modifier -> !isOverridable(function))
        .filter(modifier -> body.isPresent() && !maySuspend(body.get(), types, suspending));
  }

  /** The {@code suspend} modifier written on the function itself, not on one nested in it. */
  private static Optional<SyntaxNode> suspendModifier(final SyntaxNode function) {
    return modifierList(function).stream()
        .flatMap(list -> SyntaxWalk.visits(list, Set.of(MODIFIER)).stream())
        .map(SyntaxWalk.Visit::node)
        .filter(modifier -> SUSPEND.equals(SyntaxWalk.text(modifier)))
        .findFirst();
  }

  private static Optional<SyntaxNode> modifierList(final SyntaxNode function) {
    return function.children().stream()
        .filter(child -> MODIFIER_LIST.equals(child.kind()))
        .findFirst();
  }

  /**
   * Returns whether another declaration may override, implement or supply the function: its
   * {@code suspend} is then part of a contract that the body does not decide.
   */
  private static boolean isOverridable(final SyntaxNode function) {
    return modifierList(function).stream()
        .flatMap(list -> SyntaxWalk.visits(list, OVERRIDABLE_KINDS).stream())
        .anyMatch(visit -> OVERRIDABLE.contains(SyntaxWalk.text(visit.node())));
  }

  /** Returns the names of the functions of the unit that are declared {@code suspend}. */
  private static Set<String> suspendingNames(final SyntaxNode root) {
    return SyntaxWalk.visits(root, Set.of(FUNCTION)).stream()
        .map(SyntaxWalk.Visit::node)
        .filter(function -> suspendModifier(function).isPresent())
        .flatMap(function -> declaredName(function).stream())
        .collect(Collectors.toSet());
  }

  private static Optional<String> declaredName(final SyntaxNode function) {
    return function.children().stream()
        .filter(child -> IDENTIFIER.equals(child.kind()))
        .map(SyntaxWalk::text)
        .findFirst();
  }

  private static boolean maySuspend(
      final SyntaxNode body,
      final UnitTypeFacts types,
      final Set<String> suspending
  ) {
    return SyntaxWalk.visits(body, Set.of(POSTFIX)).stream()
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
