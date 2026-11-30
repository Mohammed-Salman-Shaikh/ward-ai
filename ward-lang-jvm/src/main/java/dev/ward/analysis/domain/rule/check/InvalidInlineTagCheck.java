package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reports each inline tag, written {@code {@name ...}}, in a Javadoc comment whose name is not a
 * standard inline tag, as Error Prone's InvalidInlineTag does. A block tag such as {@code @param}
 * written inline is one of them.
 */
public final class InvalidInlineTagCheck implements UnitCheck {
  private static final Pattern INLINE = Pattern.compile("\\{@(\\w+)");
  private static final Set<String> STANDARD =
      Set.of(
          "code",
          "docRoot",
          "index",
          "inheritDoc",
          "link",
          "linkplain",
          "literal",
          "return",
          "snippet",
          "summary",
          "systemProperty",
          "value"
      );

  private final String message;

  /**
   * Creates the check.
   *
   * @param message the message; {@code {value}} is the name of the tag
   */
  public InvalidInlineTagCheck(final String message) {
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  public List<RuleMatch> check(final SyntaxNode root, final SourceFile file) {
    final List<RuleMatch> matches = new ArrayList<>();
    comments(root, matches);
    SyntaxWalk.descendants(root).forEach(node -> comments(node, matches));
    return List.copyOf(matches);
  }

  private void comments(final SyntaxNode parent, final List<RuleMatch> matches) {
    parent.children().stream()
        .filter(JavadocTags::isJavadoc)
        .forEach(comment -> rows(comment, matches));
  }

  private void rows(final SyntaxNode comment, final List<RuleMatch> matches) {
    for (final JavadocRows.Row row : JavadocRows.of(comment)) {
      final Matcher found = INLINE.matcher(row.text());
      while (found.find()) {
        if (!STANDARD.contains(found.group(1))) {
          matches.add(
              CheckSupport.at(row.at(found.start()), CheckSupport.fill(message, found.group(1), ""))
          );
        }
      }
    }
  }
}
