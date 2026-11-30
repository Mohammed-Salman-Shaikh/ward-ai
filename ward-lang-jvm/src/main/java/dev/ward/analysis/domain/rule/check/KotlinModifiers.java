package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.Set;

/** Reads the modifier keywords of a Kotlin declaration. */
final class KotlinModifiers {
  private static final Set<String> NOT_PUBLIC = Set.of("private", "protected", "internal");
  private static final Set<String> MODIFIERS = Set.of("modifierList", "functionModifierList");

  private KotlinModifiers() {}

  /** Returns whether no modifier of {@code declaration} narrows its visibility. */
  static boolean isPublic(final SyntaxNode declaration) {
    return hasNoModifier(declaration, NOT_PUBLIC);
  }

  /** Returns whether {@code declaration} has none of the modifier keywords in {@code words}. */
  static boolean hasNoModifier(final SyntaxNode declaration, final Set<String> words) {
    return declaration.children().stream()
        .filter(child -> MODIFIERS.contains(child.kind()))
        .flatMap(modifiers -> SyntaxWalk.leaves(modifiers).stream())
        .map(KotlinDocs::text)
        .noneMatch(words::contains);
  }
}
