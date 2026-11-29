package dev.ward.analysis.domain.swift;

import dev.ward.analysis.domain.ir.Span;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import dev.ward.analysis.domain.rule.check.RuleCheck;
import java.util.ArrayList;
import java.util.List;

/**
 * Reports a closure whose signature (capture list, parameters and {@code in}) starts on a later
 * line than the opening brace. The finding is at the start of the signature's line.
 */
public final class SwiftClosureParameterPositionCheck implements RuleCheck {
  private final String message;

  /**
   * Creates the check.
   *
   * @param message the message of each finding
   */
  public SwiftClosureParameterPositionCheck(final String message) {
    this.message = message;
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    final List<RuleMatch> matches = new ArrayList<>();
    for (final SyntaxNode closure : SwiftTrees.descendants(root, "closure_expression")) {
      SwiftTrees.child(closure, "closure_signature")
          .filter(signature -> startsLater(closure, signature))
          .ifPresent(signature -> matches.add(atLineStart(signature.span())));
    }
    matches.sort((a, b) -> Integer.compare(a.span().startOffset(), b.span().startOffset()));
    return List.copyOf(matches);
  }

  private static boolean startsLater(final SyntaxNode closure, final SyntaxNode signature) {
    return signature.span().startLine() > closure.span().startLine();
  }

  private RuleMatch atLineStart(final Span start) {
    final int offset = start.startOffset() - (start.startColumn() - 1);
    return new RuleMatch(
        new Span(start.startLine(), 1, start.startLine(), 1, offset, offset),
        message
    );
  }
}
