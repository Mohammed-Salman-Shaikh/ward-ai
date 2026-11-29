package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Finds a member read through the name of a type that encloses it, such as {@code Req.MAX} inside
 * {@code Req}: the type name adds nothing.
 */
final class OwnMemberQualification {
  private static final String EXPRESSION = "expression";
  private static final String PRIMARY = "primary";
  private static final String IDENTIFIER = "identifier";
  private static final String METHOD_CALL = "methodCall";
  private static final String DOT = ".";
  private static final int QUALIFIED_PARTS = 3;
  /** Wrappers whose members belong to the type itself, so they never shadow it. */
  private static final Set<String> BODIES =
      Set.of(
          "classBody",
          "recordBody",
          "enumBodyDeclarations",
          "interfaceBody",
          "classBodyDeclaration",
          "interfaceBodyDeclaration",
          "memberDeclaration",
          "interfaceMemberDeclaration"
      );
  private static final Set<String> DECLARING =
      Set.of(
          "variableDeclaratorId",
          "methodDeclaration",
          "classDeclaration",
          "recordDeclaration",
          "enumDeclaration",
          "interfaceDeclaration"
      );
  private static final Set<String> TYPES =
      Set.of(
          "classDeclaration",
          "recordDeclaration",
          "enumDeclaration",
          "interfaceDeclaration",
          "annotationTypeDeclaration"
      );

  private OwnMemberQualification() {}

  /** Returns the text of the access, such as {@code Req.MAX}, when the visit is one. */
  static Optional<String> qualifiedAccess(final SyntaxWalk.Visit visit) {
    final List<SyntaxNode> parts = visit.node().children();
    if (parts.size() != QUALIFIED_PARTS || !DOT.equals(SyntaxWalk.text(parts.get(1)))) {
      return Optional.empty();
    }
    final Optional<String> qualifier = simpleName(parts.get(0));
    final Optional<String> member = memberName(parts.get(2));
    if (member.isEmpty() || qualifier.isEmpty() || shadowed(
        visit.ancestors(),
        qualifier.get(),
        member.get()
    )) {
      return Optional.empty();
    }
    return Optional.of(SyntaxWalk.text(visit.node()));
  }

  private static Optional<String> memberName(final SyntaxNode node) {
    if (IDENTIFIER.equals(node.kind())) {
      return Optional.of(SyntaxWalk.text(node));
    }
    return METHOD_CALL.equals(node.kind()) ? firstIdentifier(node) : Optional.empty();
  }

  private static Optional<String> firstIdentifier(final SyntaxNode node) {
    return node.children().stream()
        .filter(child -> IDENTIFIER.equals(child.kind()))
        .findFirst()
        .map(SyntaxWalk::text);
  }

  private static Optional<String> simpleName(final SyntaxNode expression) {
    if (!EXPRESSION.equals(expression.kind()) || expression.children().size() != 1) {
      return Optional.empty();
    }
    final SyntaxNode primary = expression.children().get(0);
    if (!PRIMARY.equals(primary.kind()) || primary.children().size() != 1) {
      return Optional.empty();
    }
    final SyntaxNode name = primary.children().get(0);
    return IDENTIFIER.equals(name.kind())
        ? Optional.of(SyntaxWalk.text(name))
        : Optional.empty();
  }

  /**
   * Tells whether the qualifier is needed: no enclosing type has that name, or something between the
   * access and that type declares the member's name or the qualifier's name.
   */
  private static boolean shadowed(
      final List<SyntaxNode> ancestors,
      final String qualifier,
      final String member
  ) {
    int owner = -1;
    for (int index = 0; index < ancestors.size(); index++) {
      final SyntaxNode ancestor = ancestors.get(index);
      if (TYPES.contains(ancestor.kind()) && qualifier.equals(typeName(ancestor))) {
        owner = index;
      }
    }
    if (owner < 0) {
      return true;
    }
    return ancestors.subList(owner + 1, ancestors.size()).stream()
        .filter(inner -> !BODIES.contains(inner.kind()))
        .anyMatch(inner -> declares(inner, qualifier) || declares(inner, member));
  }

  private static boolean declares(final SyntaxNode scope, final String name) {
    return SyntaxWalk.descendants(scope).stream()
        .filter(node -> DECLARING.contains(node.kind()))
        .anyMatch(node -> firstIdentifier(node).filter(name::equals).isPresent());
  }

  private static String typeName(final SyntaxNode type) {
    return type.children().stream()
        .filter(child -> IDENTIFIER.equals(child.kind()))
        .findFirst()
        .map(SyntaxWalk::text)
        .orElse("");
  }
}
