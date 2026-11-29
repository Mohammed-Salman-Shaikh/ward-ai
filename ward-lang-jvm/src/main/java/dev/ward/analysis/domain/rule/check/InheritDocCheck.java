package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Reports a {@code {@inheritDoc}} tag that has nothing to inherit from, as Error Prone's InheritDoc
 * does: one in the Javadoc of a field or constructor, of a type that extends and implements
 * nothing, or of a method that is not annotated {@code @Override} in such a type. Such a method
 * can only override a method of {@code Object}, so it is left alone when it has one of their names.
 * An anonymous class and its methods are not checked.
 */
public final class InheritDocCheck implements UnitCheck {
  private static final String TAG = "{@inheritDoc}";
  private static final Set<String> MODIFIER_KINDS =
      Set.of("modifier", "classOrInterfaceModifier", "variableModifier", "annotation");
  private static final Set<String> TYPES =
      Set.of("classDeclaration", "enumDeclaration", "recordDeclaration", "interfaceDeclaration");
  private static final Set<String> ALWAYS =
      Set.of("fieldDeclaration", "constructorDeclaration", "compactConstructorDeclaration");
  private static final Set<String> KINDS =
      Set.of(
          "classDeclaration",
          "enumDeclaration",
          "recordDeclaration",
          "interfaceDeclaration",
          "fieldDeclaration",
          "constructorDeclaration",
          "compactConstructorDeclaration",
          "methodDeclaration",
          "interfaceMethodDeclaration"
      );
  private static final Set<String> NAME_SKIPPED =
      Set.of("typeTypeOrVoid", "typeType", "typeParameters", "formalParameters", "annotation");
  private static final Set<String> OBJECT_METHODS =
      Set.of("toString", "equals", "hashCode", "clone", "finalize");
  private static final Set<String> SUPERTYPE_TOKENS = Set.of("'extends'", "'implements'");
  private static final Set<String> ANONYMOUS = Set.of("classCreatorRest", "enumConstant");
  private static final String OVERRIDE = "Override";

  private final String message;

  /**
   * Creates the check.
   *
   * @param message the message of each finding
   */
  public InheritDocCheck(final String message) {
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  public List<RuleMatch> check(final SyntaxNode root, final SourceFile file) {
    final List<RuleMatch> matches = new ArrayList<>();
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, KINDS)) {
      final Declaration declaration = Declaration.of(visit, MODIFIER_KINDS);
      declaration
          .previousSibling()
          .filter(JavadocTags::isJavadoc)
          .filter(comment -> comment.fields().getOrDefault("text", "").contains(TAG))
          .filter(comment -> lacksSource(visit, declaration))
          .ifPresent(comment -> report(comment, matches));
    }
    return List.copyOf(matches);
  }

  private static boolean lacksSource(final SyntaxWalk.Visit visit, final Declaration declaration) {
    final String kind = visit.node().kind();
    if (ALWAYS.contains(kind)) {
      return true;
    }
    if (TYPES.contains(kind)) {
      return !hasSupertype(visit.node());
    }
    return enclosingType(visit.ancestors()).filter(type -> !hasSupertype(type)).isPresent()
        && !declaration.modifiers().contains(OVERRIDE)
        && !OBJECT_METHODS.contains(nameOf(visit.node()));
  }

  /** Returns the type that directly holds the declaration, or nothing for an anonymous class. */
  private static Optional<SyntaxNode> enclosingType(final List<SyntaxNode> ancestors) {
    for (int index = ancestors.size() - 1; index >= 0; index--) {
      final String kind = ancestors.get(index).kind();
      if (ANONYMOUS.contains(kind)) {
        return Optional.empty();
      }
      if (TYPES.contains(kind)) {
        return Optional.of(ancestors.get(index));
      }
    }
    return Optional.empty();
  }

  private static boolean hasSupertype(final SyntaxNode type) {
    return type.children().stream().anyMatch(child -> SUPERTYPE_TOKENS.contains(child.kind()));
  }

  private static String nameOf(final SyntaxNode method) {
    return SyntaxWalk.firstDescendant(method, "identifier", NAME_SKIPPED)
        .map(SyntaxWalk::text)
        .orElse("");
  }

  private void report(final SyntaxNode comment, final List<RuleMatch> matches) {
    for (final JavadocRows.Row row : JavadocRows.of(comment)) {
      final int at = row.text().indexOf(TAG);
      if (at >= 0) {
        matches.add(CheckSupport.at(row.at(at), message));
        return;
      }
    }
  }
}
