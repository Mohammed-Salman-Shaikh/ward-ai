package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fails each import whose last name is never used by its simple name in the unit. In Java a name
 * after a dot (as in {@code Outer.Inner}) is not a use, and a plain comment is not a reference;
 * only a Javadoc {@code {@link}}, {@code @see} or {@code @throws} names a type. In Kotlin a name
 * after a dot is a use (an imported extension is called that way), an alias is the imported name,
 * a KDoc {@code [Name]} link is a reference, and an import of a name that the language calls by
 * convention (operators, {@code getValue}, {@code componentN}) is not checked. A star import is
 * not checked.
 */
public final class UnreferencedNameCheck implements RuleCheck {
  private static final String JAVA = "java";
  private static final String KOTLIN = "kotlin";
  private static final String STAR = "*";
  private static final String WORD_SEPARATOR = "\\W+";
  private static final String DOT = ".";
  private static final String AT = "@";
  private static final String JAVADOC_START = "/**";
  private static final Pattern JAVADOC_REFERENCE =
      Pattern.compile("(?:\\{@(?:link|linkplain|value)|@see|@throws|@exception)\\s+([\\w.$]+)");

  private static final Pattern KDOC_REFERENCE = Pattern.compile("\\[([\\w.$]+)]");
  private static final Pattern CONVENTION_NAME =
      Pattern.compile(
          "getValue|setValue|provideDelegate|component\\d+|plus|minus|times|div|rem|mod|rangeTo"
              + "|rangeUntil|unaryPlus|unaryMinus|not|inc|dec|get|set|contains|invoke|iterator"
              + "|hasNext|next|compareTo|equals|plusAssign|minusAssign|timesAssign|divAssign"
              + "|remAssign"
      );

  private final String message;
  private final boolean kotlin;

  /**
   * Creates the check for Java.
   *
   * @param message the message; {@code {value}} is the unused name
   */
  public UnreferencedNameCheck(final String message) {
    this(message, JAVA);
  }

  /**
   * Creates the check.
   *
   * @param message the message; {@code {value}} is the unused name
   * @param dialect {@code java} or {@code kotlin}
   */
  public UnreferencedNameCheck(final String message, final String dialect) {
    this.message = Objects.requireNonNull(message, "message");
    this.kotlin = KOTLIN.equals(dialect);
  }

  private String importKind() {
    return kotlin ? "importHeader" : "importDeclaration";
  }

  private String nameKind() {
    return kotlin ? "simpleIdentifier" : "identifier";
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    final Set<String> used = new HashSet<>();
    collectUsed(root, used);
    final List<RuleMatch> matches = new ArrayList<>();
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, Set.of(importKind()))) {
      final SyntaxNode node = visit.node();
      final Optional<String> name = lastName(node);
      if (name.isPresent() && !used.contains(name.get()) && !isStar(node) && !isConvention(name)) {
        matches.add(new RuleMatch(node.span(), CheckSupport.fill(message, name.get(), "")));
      }
    }
    return List.copyOf(matches);
  }

  private boolean isConvention(final Optional<String> name) {
    return kotlin && CONVENTION_NAME.matcher(name.orElse("")).matches();
  }

  private Optional<String> lastName(final SyntaxNode importNode) {
    final List<SyntaxNode> names = new ArrayList<>();
    SyntaxWalk.descendants(importNode).stream()
        .filter(d -> nameKind().equals(d.kind()))
        .forEach(names::add);
    if (names.isEmpty()) {
      return Optional.empty();
    }
    return Optional.of(SyntaxWalk.text(names.get(names.size() - 1)));
  }

  private static boolean isStar(final SyntaxNode importNode) {
    return SyntaxWalk.leaves(importNode).stream()
        .anyMatch(leaf -> STAR.equals(leaf.fields().get("text")));
  }

  /**
   * Collects the names used outside import declarations: identifier tokens that do not follow a
   * dot (a qualified name only uses its first part) and the names in Javadoc references.
   */
  private void collectUsed(final SyntaxNode root, final Set<String> used) {
    boolean afterDot = false;
    for (final SyntaxNode node : tokens(root)) {
      final String text = node.fields().getOrDefault("text", "");
      if (SyntaxWalk.COMMENT_KIND.equals(node.kind())) {
        collectJavadocNames(text, used);
        continue;
      }
      if (kotlin || !afterDot) {
        // Kotlin's lexer reads an annotation such as @Test as one token.
        used.add(text.startsWith(AT) ? text.substring(1) : text);
      }
      afterDot = DOT.equals(text);
    }
  }

  private void collectJavadocNames(final String comment, final Set<String> used) {
    if (!comment.startsWith(JAVADOC_START)) {
      return;
    }
    addReferences(JAVADOC_REFERENCE.matcher(comment), used);
    if (kotlin) {
      addReferences(KDOC_REFERENCE.matcher(comment), used);
    }
  }

  private static void addReferences(final Matcher matcher, final Set<String> used) {
    while (matcher.find()) {
      used.addAll(List.of(matcher.group(1).split(WORD_SEPARATOR)));
    }
  }

  /** The leaves and comments below {@code node} in source order, import names left out. */
  private List<SyntaxNode> tokens(final SyntaxNode node) {
    final List<SyntaxNode> out = new ArrayList<>();
    collectTokens(node, out);
    return out;
  }

  private void collectTokens(final SyntaxNode node, final List<SyntaxNode> out) {
    if (importKind().equals(node.kind())) {
      // A comment after the last import can sit inside it; the import's own names are no use.
      SyntaxWalk.descendants(node).stream()
          .filter(d -> SyntaxWalk.COMMENT_KIND.equals(d.kind()))
          .forEach(out::add);
      return;
    }
    if (node.children().isEmpty()) {
      out.add(node);
      return;
    }
    node.children().forEach(child -> collectTokens(child, out));
  }
}
