package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Checks the name of a property that is not in an object, as detekt's naming rules and ktlint do:
 * a constant and an {@code override} keep their name, a private property may be a conventional
 * {@code _backing} name, and a private top-level property may also start with a capital letter.
 */
public final class KotlinPropertyNameCheck implements RuleCheck {
  private static final Set<String> OBJECTS = Set.of("objectDeclaration", "companionObject");
  private static final Set<String> FILE_LEVEL = Set.of(
      "kotlinFile",
      "topLevelObject",
      "declaration"
  );
  private static final Pattern BACKING = Pattern.compile("_[a-z][a-zA-Z0-9]*");
  private static final Pattern CAPITALIZED = Pattern.compile("[A-Z][A-Za-z0-9_]*");
  private static final Set<String> SKIPPED = Set.of(
      "modifierList",
      "annotation",
      "type",
      "typeParameters",
      "typeConstraints",
      "getter",
      "setter"
  );

  private final Pattern pattern;
  private final String message;

  /**
   * Creates the check.
   *
   * @param pattern the regular expression the whole name must match
   * @param message the message; {@code {value}} is the name
   */
  public KotlinPropertyNameCheck(final String pattern, final String message) {
    this.pattern = Pattern.compile(Objects.requireNonNull(pattern, "pattern"));
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    final List<RuleMatch> matches = new ArrayList<>();
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, Set.of("propertyDeclaration"))) {
      if (visit.ancestors().stream().noneMatch(a -> OBJECTS.contains(a.kind()))) {
        check(visit, matches);
      }
    }
    return List.copyOf(matches);
  }

  private void check(final SyntaxWalk.Visit visit, final List<RuleMatch> matches) {
    final List<String> words = modifiers(visit.node());
    final Optional<SyntaxNode> name =
        SyntaxWalk.firstDescendant(visit.node(), "simpleIdentifier", SKIPPED);
    if (name.isEmpty() || words.contains("const") || words.contains("override")) {
      return;
    }
    final String text = SyntaxWalk.text(name.get());
    final boolean topLevel =
        visit.ancestors().stream().allMatch(a -> FILE_LEVEL.contains(a.kind()));
    if (!accepts(text, words.contains("private"), topLevel)) {
      matches.add(CheckSupport.at(name.get().span(), CheckSupport.fill(message, text, "")));
    }
  }

  private boolean accepts(final String name, final boolean isPrivate, final boolean topLevel) {
    if (pattern.matcher(name).matches()) {
      return true;
    }
    if (!isPrivate) {
      return false;
    }
    return topLevel ? CAPITALIZED.matcher(name).matches() : BACKING.matcher(name).matches();
  }

  private static List<String> modifiers(final SyntaxNode property) {
    return property.children().stream()
        .filter(c -> "modifierList".equals(c.kind()))
        .flatMap(c -> SyntaxWalk.leaves(c).stream())
        .map(leaf -> leaf.fields().get("text"))
        .toList();
  }
}
