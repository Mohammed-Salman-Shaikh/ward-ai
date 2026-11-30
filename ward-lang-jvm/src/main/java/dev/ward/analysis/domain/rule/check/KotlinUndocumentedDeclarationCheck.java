package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Reports each public declaration of one kind (a property or a function) of a file or of a type
 * that has no KDoc comment. A declaration counts when it is a member or top-level, not {@code
 * override}, and every enclosing type is public too. Properties declared in a primary constructor
 * are not reported. A file of a test source set is not checked, as detekt's default configuration
 * excludes those sets from its documentation rules.
 */
public final class KotlinUndocumentedDeclarationCheck implements UnitCheck {
  private static final Set<String> TYPES = Set.of("classDeclaration", "objectDeclaration");
  private static final Set<String> OVERRIDE = Set.of("override");
  private static final Set<String> MEMBER_PARENTS =
      Set.of("classMemberDeclaration", "topLevelObject");
  private static final Set<String> TEST_SOURCE_SETS =
      Set.of(
          "test",
          "androidTest",
          "commonTest",
          "jvmTest",
          "androidUnitTest",
          "androidInstrumentedTest",
          "jsTest",
          "iosTest"
      );

  private final Set<String> kind;
  private final String message;

  /**
   * Creates the check.
   *
   * @param kind the syntax kind of the declarations to check
   * @param message the message reported at each undocumented declaration
   */
  public KotlinUndocumentedDeclarationCheck(final String kind, final String message) {
    this.kind = Set.of(Objects.requireNonNull(kind, "kind"));
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  public List<RuleMatch> check(final SyntaxNode root, final SourceFile file) {
    if (isTestSource(file.path())) {
      return List.of();
    }
    final KotlinDocs docs = new KotlinDocs(root);
    final List<RuleMatch> matches = new ArrayList<>();
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, kind)) {
      final SyntaxNode declaration = visit.node();
      if (isPublicMember(visit) && docs.documenting(declaration).isEmpty()) {
        matches.add(CheckSupport.at(declaration.span(), message));
      }
    }
    return List.copyOf(matches);
  }

  /** A source set directory sits right under {@code src}, as in {@code src/test/kotlin}. */
  private static boolean isTestSource(final String path) {
    final String[] segments = path.replace('\\', '/').split("/");
    for (int i = 0; i + 1 < segments.length; i++) {
      if ("src".equals(segments[i]) && TEST_SOURCE_SETS.contains(segments[i + 1])) {
        return true;
      }
    }
    return false;
  }

  private static boolean isPublicMember(final SyntaxWalk.Visit visit) {
    final List<SyntaxNode> ancestors = visit.ancestors();
    return !ancestors.isEmpty()
        && MEMBER_PARENTS.contains(ancestors.get(ancestors.size() - 1).kind())
        && KotlinModifiers.isPublic(visit.node())
        && KotlinModifiers.hasNoModifier(visit.node(), OVERRIDE)
        && ancestors.stream()
            .filter(ancestor -> TYPES.contains(ancestor.kind()))
            .allMatch(KotlinModifiers::isPublic);
  }
}
