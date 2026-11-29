package dev.ward.analysis.domain.swift;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import dev.ward.analysis.domain.rule.check.RuleCheck;
import java.util.ArrayList;
import java.util.List;

/**
 * Reports a {@code switch} case whose statements start on the line where its label ends, like
 * SwiftLint's {@code switch_case_on_newline}. A label that spans several lines is judged by the
 * line of its colon, and a comment after the colon is ignored.
 */
public final class SwiftSwitchCaseOnNewlineCheck implements RuleCheck {
  private static final String SWITCH_CASE = "switch_case";
  private static final String LABEL_SUFFIX = "_label";
  private static final String STATEMENTS = "statements";

  private final String message;

  /**
   * Creates the check.
   *
   * @param message the message of each finding
   */
  public SwiftSwitchCaseOnNewlineCheck(final String message) {
    this.message = message;
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    final List<RuleMatch> matches = new ArrayList<>();
    for (final SyntaxNode node : SwiftTrees.descendants(root, SWITCH_CASE)) {
      if (sameLine(node)) {
        matches.add(SwiftTrees.at(node, message));
      }
    }
    return List.copyOf(matches);
  }

  /** Whether the first statement token sits on the line of the last label token. */
  private static boolean sameLine(final SyntaxNode node) {
    final List<SyntaxNode> label = new ArrayList<>();
    final List<SyntaxNode> body = new ArrayList<>();
    for (final SyntaxNode child : node.children()) {
      if (child.kind().endsWith(LABEL_SUFFIX)) {
        label.addAll(SwiftTrees.leaves(child));
      } else if (STATEMENTS.equals(child.kind())) {
        body.addAll(SwiftTrees.leaves(child));
      }
    }
    return !label.isEmpty()
        && !body.isEmpty()
        && label.get(label.size() - 1).span().endLine() == body.get(0).span().startLine();
  }
}
