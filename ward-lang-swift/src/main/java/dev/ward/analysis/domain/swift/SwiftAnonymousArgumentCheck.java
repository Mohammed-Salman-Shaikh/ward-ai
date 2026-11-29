package dev.ward.analysis.domain.swift;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import dev.ward.analysis.domain.rule.check.RuleCheck;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Reports an anonymous closure argument ({@code $0}, {@code $1}) whose innermost closure spans more
 * than one line.
 */
public final class SwiftAnonymousArgumentCheck implements RuleCheck {
  private static final Pattern ANONYMOUS = Pattern.compile("\\$\\d+");
  private static final String CLOSURE = "closure_expression";
  private static final String TEXT = "text";
  private final String message;

  /**
   * Creates the check.
   *
   * @param message the message of each finding
   */
  public SwiftAnonymousArgumentCheck(final String message) {
    this.message = message;
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    final List<RuleMatch> matches = new ArrayList<>();
    visit(root, null, matches);
    return List.copyOf(matches);
  }

  private void visit(final SyntaxNode node, final SyntaxNode owner, final List<RuleMatch> out) {
    final SyntaxNode scope = CLOSURE.equals(node.kind()) ? node : owner;
    if (isAnonymous(node) && scope != null && isMultiline(scope)) {
      out.add(SwiftTrees.at(node, message));
    }
    node.children().forEach(child -> visit(child, scope, out));
  }

  private static boolean isAnonymous(final SyntaxNode node) {
    final Object text = node.fields().get(TEXT);
    return node.children().isEmpty()
        && text != null
        && ANONYMOUS.matcher(text.toString()).matches();
  }

  private static boolean isMultiline(final SyntaxNode closure) {
    return closure.span().endLine() > closure.span().startLine();
  }
}
