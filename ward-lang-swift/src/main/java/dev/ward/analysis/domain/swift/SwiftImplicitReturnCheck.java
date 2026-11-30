package dev.ward.analysis.domain.swift;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import dev.ward.analysis.domain.rule.check.RuleCheck;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Reports the {@code return} keyword of a closure, function, initializer, getter or subscript whose
 * body is a single {@code return} statement, like SwiftLint's {@code implicit_return} with every
 * kind included, its default. Protocol requirements have no body and are never reported.
 */
public final class SwiftImplicitReturnCheck implements RuleCheck {
  private static final String STATEMENTS = "statements";
  private static final String STATEMENT_LIST = "statements_impl";
  private static final String NEXT_STATEMENT = "statements_impl";
  private static final String CODE_BLOCK = "code_block";
  private static final String RETURN = "return_statement";
  private static final Set<String> BLOCK_OWNERS =
      Set.of(
          "function_body",
          "initializer_body",
          "getter_clause",
          "variable_declaration",
          "subscript_declaration"
      );
  private static final String CLOSURE = "closure_expression";

  private final String message;

  /**
   * Creates the check.
   *
   * @param message the message of each finding
   */
  public SwiftImplicitReturnCheck(final String message) {
    this.message = message;
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    final List<RuleMatch> matches = new ArrayList<>();
    collect(root, matches);
    return List.copyOf(matches);
  }

  private void collect(final SyntaxNode node, final List<RuleMatch> matches) {
    statements(node)
        .flatMap(SwiftImplicitReturnCheck::soleReturn)
        .flatMap(statement -> SwiftTrees.leaves(statement).stream().findFirst())
        .ifPresent(keyword -> matches.add(SwiftTrees.at(keyword, message)));
    node.children().forEach(child -> collect(child, matches));
  }

  /** The statement list of the body that {@code node} owns, if it owns one. */
  private static Optional<SyntaxNode> statements(final SyntaxNode node) {
    if (CLOSURE.equals(node.kind())) {
      return SwiftTrees.child(node, STATEMENTS);
    }
    if (BLOCK_OWNERS.contains(node.kind())) {
      return SwiftTrees.child(node, CODE_BLOCK)
          .flatMap(block -> SwiftTrees.child(block, STATEMENTS));
    }
    return Optional.empty();
  }

  /** The {@code return} statement when it is the only statement of the list. */
  private static Optional<SyntaxNode> soleReturn(final SyntaxNode statements) {
    return SwiftTrees.child(statements, STATEMENT_LIST)
        .filter(list -> SwiftTrees.child(list, NEXT_STATEMENT).isEmpty())
        .flatMap(list -> SwiftTrees.child(list, "statement"))
        .flatMap(statement -> SwiftTrees.child(statement, "control_transfer_statement"))
        .flatMap(transfer -> SwiftTrees.child(transfer, RETURN));
  }
}
