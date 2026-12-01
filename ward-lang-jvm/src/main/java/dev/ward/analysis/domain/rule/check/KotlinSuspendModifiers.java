package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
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
