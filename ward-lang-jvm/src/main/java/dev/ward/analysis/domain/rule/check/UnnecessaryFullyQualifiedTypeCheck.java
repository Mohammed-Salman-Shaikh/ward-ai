package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Reports each type reference written with its package when the simple name would resolve to the
 * same type: the type is imported, lies in {@code java.lang}, or lies in the unit's own package.
 * Also reports a member read through the name of a type that encloses it, such as {@code Req.MAX}
 * inside {@code Req}.
 */
public final class UnnecessaryFullyQualifiedTypeCheck implements RuleCheck {
  private static final String TYPE_KIND = "classType";
  private static final String EXPRESSION_KIND = "expression";
  private static final String PACKAGE_KIND = "packageName";
  private static final String TYPE_NAME_KIND = "typeIdentifier";
  private static final String JAVA_LANG = "java.lang";

  private final String message;
  private final Optional<String> memberMessage;

  /**
   * Creates the check.
   *
   * @param message the message; {@code {value}} is the qualified name
   */
  public UnnecessaryFullyQualifiedTypeCheck(final String message) {
    this(message, Optional.empty());
  }

  /**
   * Creates the check, also reporting a member read through the name of its enclosing type.
   *
   * @param message the message for a qualified type; {@code {value}} is the qualified name
   * @param memberMessage the message for a qualified member, or empty to leave those unreported
   */
  public UnnecessaryFullyQualifiedTypeCheck(
      final String message,
      final Optional<String> memberMessage
  ) {
    this.message = Objects.requireNonNull(message, "message");
    this.memberMessage = Objects.requireNonNull(memberMessage, "memberMessage");
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    final Optional<String> unitPackage = ImportDeclaration.packageOf(root);
    final Set<String> imported = importedClasses(root);
    final List<RuleMatch> matches = new ArrayList<>();
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, Set.of(TYPE_KIND))) {
      final Optional<String> qualified = qualifiedName(visit.node());
      if (qualified.isPresent() && unnecessary(qualified.get(), imported, unitPackage)) {
        matches.add(
            CheckSupport.at(visit.node().span(), CheckSupport.fill(message, qualified.get(), ""))
        );
      }
    }
    memberMessage.ifPresent(text -> matches.addAll(ownMemberAccesses(root, text)));
    return List.copyOf(matches);
  }

  private List<RuleMatch> ownMemberAccesses(final SyntaxNode root, final String text) {
    final List<RuleMatch> matches = new ArrayList<>();
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, Set.of(EXPRESSION_KIND))) {
      OwnMemberQualification.qualifiedAccess(visit)
          .ifPresent(
              access ->
                  matches.add(
                      CheckSupport.at(visit.node().span(), CheckSupport.fill(text, access, ""))
                  )
          );
    }
    return matches;
  }

  private static Set<String> importedClasses(final SyntaxNode root) {
    final Set<String> imported = new HashSet<>();
    for (final ImportDeclaration declaration : ImportDeclaration.declarations(root)) {
      if (!declaration.isStatic() && !declaration.star()) {
        imported.add(declaration.name());
      }
    }
    return imported;
  }

  /**
   * Returns the package and first type name of a type reference, such as {@code java.util.List}.
   */
  private static Optional<String> qualifiedName(final SyntaxNode type) {
    final Optional<SyntaxNode> pkg = child(type, PACKAGE_KIND);
    final Optional<SyntaxNode> simple = child(type, TYPE_NAME_KIND);
    if (pkg.isEmpty() || simple.isEmpty()) {
      return Optional.empty();
    }
    return Optional.of(SyntaxWalk.text(pkg.get()) + "." + SyntaxWalk.text(simple.get()));
  }

  private static boolean unnecessary(
      final String qualified,
      final Set<String> imported,
      final Optional<String> unitPackage
  ) {
    final int dot = qualified.lastIndexOf('.');
    final String pkg = qualified.substring(0, dot);
    return imported.contains(qualified)
        || JAVA_LANG.equals(pkg)
        || unitPackage.map(pkg::equals).orElse(false);
  }

  private static Optional<SyntaxNode> child(final SyntaxNode node, final String kind) {
    return node.children().stream().filter(child -> kind.equals(child.kind())).findFirst();
  }
}
