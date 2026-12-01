package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Reads the modifiers and names of the Kotlin functions that {@code suspend} is checked on. */
final class KotlinSuspendModifiers {
  private static final String FUNCTION = "functionDeclaration";
  private static final String MODIFIER = "functionModifier";
  private static final String IDENTIFIER = "identifier";
  private static final String SUSPEND = "suspend";
  private static final String MODIFIER_LIST = "functionModifierList";
  private static final Set<String> OVERRIDABLE =
      Set.of("override", "open", "abstract", "actual", "expect");
  private static final String CLASS_BODY = "classBody";
  private static final String STATEMENTS = "statements";
  private static final String CLASS = "classDeclaration";
  private static final String INTERFACE = "'interface'";
  private static final String VISIBILITY = "visibilityModifier";
  private static final String PRIVATE = "private";
  private static final String ATOMIC = "atomicExpression";
  private static final String OPERATION = "postfixUnaryOperation";
  private static final String COROUTINE_CONTEXT = "coroutineContext";
  private static final Set<String> OVERRIDABLE_KINDS =
      Set.of("memberModifier", "inheritanceModifier", "platformModifier");

  private KotlinSuspendModifiers() {}

  /** The {@code suspend} modifier written on the function itself, not on one nested in it. */
  static Optional<SyntaxNode> suspendModifier(final SyntaxNode function) {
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
  static boolean isOverridable(final SyntaxNode function) {
    return modifierList(function).stream()
        .flatMap(list -> SyntaxWalk.visits(list, OVERRIDABLE_KINDS).stream())
        .anyMatch(visit -> OVERRIDABLE.contains(SyntaxWalk.text(visit.node())));
  }

  /**
   * Returns whether the function is a member of an interface, not a local function: such a member
   * is open without the {@code open} keyword unless it is {@code private}.
   */
  static boolean isInterfaceMember(final SyntaxNode function, final List<SyntaxNode> ancestors) {
    if (isPrivate(function)) {
      return false;
    }
    for (int index = ancestors.size() - 1; index > 0; index--) {
      final String kind = ancestors.get(index).kind();
      if (STATEMENTS.equals(kind)) {
        return false;
      }
      if (CLASS_BODY.equals(kind)) {
        return isInterface(ancestors.get(index - 1));
      }
    }
    return false;
  }

  private static boolean isInterface(final SyntaxNode declaration) {
    return CLASS.equals(declaration.kind())
        && declaration.children().stream().anyMatch(child -> INTERFACE.equals(child.kind()));
  }

  private static boolean isPrivate(final SyntaxNode function) {
    return modifierList(function).stream()
        .flatMap(list -> SyntaxWalk.visits(list, Set.of(VISIBILITY)).stream())
        .anyMatch(visit -> PRIVATE.equals(SyntaxWalk.text(visit.node())));
  }

  /**
   * Returns whether {@code body} reads {@code coroutineContext} without a receiver, the top-level
   * property that only a suspend function can read. {@code scope.coroutineContext} is a plain
   * member and does not count; a member read of the enclosing scope is not told apart.
   */
  static boolean readsCoroutineContext(final SyntaxNode body) {
    return SyntaxWalk.visits(body, Set.of(ATOMIC)).stream()
        .filter(visit -> COROUTINE_CONTEXT.equals(SyntaxWalk.text(visit.node())))
        .anyMatch(visit -> !isQualified(visit.ancestors()));
  }

  /** The expression holding the name is the right side of a member access. */
  private static boolean isQualified(final List<SyntaxNode> ancestors) {
    final int size = ancestors.size();
    return size >= 2 && OPERATION.equals(ancestors.get(size - 2).kind());
  }

  /** Returns the names of the functions of the unit that are declared {@code suspend}. */
  static Set<String> suspendingNames(final SyntaxNode root) {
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
}
