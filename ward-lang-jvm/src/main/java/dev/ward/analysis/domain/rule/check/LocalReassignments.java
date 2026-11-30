package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.List;
import java.util.Set;

/** Finds where a statement assigns a local variable again, for {@link FinalLocalVariableCheck}. */
final class LocalReassignments {
  private static final int OPERAND_COUNT = 2;
  private static final Set<String> INCREMENTS = Set.of("'++'", "'--'");

  private LocalReassignments() {}

  /** True when no later statement assigns the name. */
  static boolean neverReassigned(final List<SyntaxNode> later, final String name) {
    return later.stream().noneMatch(statement -> reassigns(statement, name));
  }

  /** True when exactly one later statement assigns the name, once, as a plain expression. */
  static boolean assignedOnce(final List<SyntaxNode> later, final String name) {
    final List<SyntaxNode> assigning =
        later.stream().filter(statement -> reassigns(statement, name)).toList();
    return assigning.size() == 1
        && countAssignments(assigning.get(0), name) == 1
        && SyntaxWalk.descendants(assigning.get(0)).stream()
            .filter(node -> "expression".equals(node.kind()))
            .findFirst()
            .filter(node -> assigns(node, name))
            .isPresent();
  }

  private static long countAssignments(final SyntaxNode statement, final String name) {
    return SyntaxWalk.descendants(statement).stream()
        .filter(node -> "expression".equals(node.kind()))
        .filter(node -> assigns(node, name) || increments(node, name))
        .count();
  }

  /** True when the statement assigns, increments or decrements the name. */
  static boolean reassigns(final SyntaxNode statement, final String name) {
    return SyntaxWalk.descendants(statement).stream()
        .filter(node -> "expression".equals(node.kind()))
        .anyMatch(node -> assigns(node, name) || increments(node, name));
  }

  private static boolean assigns(final SyntaxNode node, final String name) {
    return Assignments.isAssignment(node) && name.equals(Assignments.target(node));
  }

  private static boolean increments(final SyntaxNode node, final String name) {
    if (node.children().size() != OPERAND_COUNT) {
      return false;
    }
    final SyntaxNode first = node.children().get(0);
    final SyntaxNode second = node.children().get(1);
    return (INCREMENTS.contains(first.kind()) && name.equals(SyntaxWalk.text(second)))
        || (INCREMENTS.contains(second.kind()) && name.equals(SyntaxWalk.text(first)));
  }
}
