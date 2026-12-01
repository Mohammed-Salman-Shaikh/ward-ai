package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Reports an {@code if} without an {@code else} whose body does nothing: a lone {@code ;}, or a
 * block with no statement. The body is the statement node after the parenthesised condition, so a
 * condition or a body that holds parentheses of its own does not change the result.
 */
public final class EmptyIfCheck implements UnitCheck {
  private static final String STATEMENT = "statement";
  private static final String IF = "'if'";
  private static final String SEMICOLON = "';'";
  private static final String BLOCK = "block";
  private static final String BLOCK_STATEMENT = "blockStatement";
  private static final int BODY = 4;
  private static final int WITHOUT_ELSE = 5;
  private static final int SINGLE = 1;

  private final String message;

  /**
   * Creates the check.
   *
   * @param message the message reported at the {@code if}
   */
  public EmptyIfCheck(final String message) {
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  public List<RuleMatch> check(final SyntaxNode root, final SourceFile file) {
    return SyntaxWalk.visits(root, Set.of(STATEMENT)).stream()
        .map(SyntaxWalk.Visit::node)
        .filter(EmptyIfCheck::isEmptyIf)
        .map(statement -> CheckSupport.at(statement.span(), message))
        .toList();
  }

  private static boolean isEmptyIf(final SyntaxNode statement) {
    final List<SyntaxNode> parts = statement.children();
    return parts.size() == WITHOUT_ELSE
        && IF.equals(parts.get(0).kind())
        && isEmpty(parts.get(BODY));
  }

  private static boolean isEmpty(final SyntaxNode body) {
    final List<SyntaxNode> parts = body.children();
    if (parts.size() != SINGLE) {
      return false;
    }
    final SyntaxNode only = parts.get(0);
    return SEMICOLON.equals(only.kind())
        || BLOCK.equals(only.kind())
        && only.children().stream().noneMatch(part -> BLOCK_STATEMENT.equals(part.kind()));
  }
}
