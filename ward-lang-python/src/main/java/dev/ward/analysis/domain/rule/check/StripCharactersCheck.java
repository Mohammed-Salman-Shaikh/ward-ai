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
 * Reports {@code strip}, {@code lstrip} and {@code rstrip} called with one string literal that
 * repeats a character, like Bugbear {@code B005} and pylint {@code bad-str-strip-call}: the
 * argument is a set of characters, so a repeated one shows that a prefix or suffix was meant. Only
 * a single plain literal is judged; an f-string, a literal with an escape, a concatenation and any
 * other argument are not.
 */
public final class StripCharactersCheck implements RuleCheck {
  private static final Set<String> STRIPS = Set.of("strip", "lstrip", "rstrip");
  private static final Pattern LITERAL =
      Pattern.compile("^[rRbBuU]{0,2}(\"\"\"|'''|\"|')(.*)\\1$", Pattern.DOTALL);
  private static final int ARGUMENT_LEAVES = 3;
  private final String message;

  /**
   * Creates the check.
   *
   * @param message the message of each finding
   */
  public StripCharactersCheck(final String message) {
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    final List<RuleMatch> found = new ArrayList<>();
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, Set.of("atom_expr"))) {
      if (repeatsCharacter(visit.node().children())) {
        found.add(new RuleMatch(visit.node().span(), message));
      }
    }
    return List.copyOf(found);
  }

  private static boolean repeatsCharacter(final List<SyntaxNode> parts) {
    for (int index = 1; index + 1 < parts.size(); index++) {
      if (isStripAccess(parts.get(index)) && repeats(parts.get(index + 1))) {
        return true;
      }
    }
    return false;
  }

  private static boolean isStripAccess(final SyntaxNode trailer) {
    final List<SyntaxNode> leaves = SyntaxWalk.leaves(trailer);
    return "trailer".equals(trailer.kind())
        && leaves.size() == 2
        && ".".equals(SyntaxWalk.text(leaves.get(0)))
        && STRIPS.contains(SyntaxWalk.text(leaves.get(1)));
  }

  /** True when the call trailer is {@code ( "literal" )} and the literal repeats a character. */
  private static boolean repeats(final SyntaxNode call) {
    final List<SyntaxNode> leaves = SyntaxWalk.leaves(call);
    if (leaves.size() != ARGUMENT_LEAVES || !"STRING".equals(leaves.get(1).kind())) {
      return false;
    }
    final Matcher literal = LITERAL.matcher(SyntaxWalk.text(leaves.get(1)));
    if (!literal.matches() || literal.group(2).indexOf('\\') >= 0) {
      return false;
    }
    final String body = literal.group(2);
    return body.codePoints().distinct().count() != body.codePoints().count();
  }
}
