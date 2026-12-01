package dev.ward.analysis.domain.node;

import dev.ward.analysis.domain.ir.ControlFlowBuilder;
import dev.ward.analysis.domain.ir.FlowEdgeKind;
import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.List;

/** Lowers a TypeScript or JavaScript {@code if} statement, with or without an {@code else}. */
final class NodeIfs {
  private static final int CONDITION_INDEX = 2;
  private static final int BODY_INDEX = 4;
  private static final int ELSE_BODY_INDEX = 6;
  private static final int PARTS_WITHOUT_ELSE = 5;

  private final ControlFlowBuilder flow;
  private final NodeBranches branches;
  private final NodeGuards guards;
  private final NodeReturnMarks marks;
  private final NodeNullChecks nullChecks;
  private final NodeStatements statements;

  NodeIfs(
      final ControlFlowBuilder flow,
      final NodeBranches branches,
      final NodeGuards guards,
      final NodeReturnMarks marks,
      final NodeNullChecks nullChecks,
      final NodeStatements statements
  ) {
    this.flow = flow;
    this.branches = branches;
    this.guards = guards;
    this.marks = marks;
    this.nullChecks = nullChecks;
    this.statements = statements;
  }

  boolean ifStatement(final List<SyntaxNode> parts) {
    final int thenBlock = flow.newBlock();
    final int after = flow.newBlock();
    final boolean hasElse = parts.size() > PARTS_WITHOUT_ELSE;
    final int elseBlock = hasElse ? flow.newBlock() : after;
    branches.condition(parts.get(CONDITION_INDEX), thenBlock, elseBlock);
    flow.moveTo(thenBlock);
    guards.inside(parts.get(CONDITION_INDEX));
    marks.enter(parts.get(CONDITION_INDEX));
    statements.statement(parts.get(BODY_INDEX), null);
    marks.leave();
    flow.edge(flow.current(), after, FlowEdgeKind.NORMAL);
    if (hasElse) {
      flow.moveTo(elseBlock);
      nullChecks.otherwise(parts.get(CONDITION_INDEX));
      statements.statement(parts.get(ELSE_BODY_INDEX), null);
      flow.edge(flow.current(), after, FlowEdgeKind.NORMAL);
    }
    flow.moveTo(after);
    if (!hasElse) {
      guards.past(parts.get(CONDITION_INDEX), parts.get(BODY_INDEX));
    }
    return true;
  }
}
