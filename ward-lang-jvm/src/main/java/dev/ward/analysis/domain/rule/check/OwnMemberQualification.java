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
    final boolean member =
        IDENTIFIER.equals(parts.get(2).kind()) || METHOD_CALL.equals(parts.get(2).kind());
    if (!member || qualifier.isEmpty() || !enclosedBy(visit.ancestors(), qualifier.get())) {
      return Optional.empty();
    }
    return Optional.of(SyntaxWalk.text(visit.node()));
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

  private static boolean enclosedBy(final List<SyntaxNode> ancestors, final String name) {
    return ancestors.stream()
        .filter(ancestor -> TYPES.contains(ancestor.kind()))
        .anyMatch(type -> name.equals(typeName(type)));
  }

  private static String typeName(final SyntaxNode type) {
    return type.children().stream()
        .filter(child -> IDENTIFIER.equals(child.kind()))
        .findFirst()
        .map(SyntaxWalk::text)
        .orElse("");
  }
}
