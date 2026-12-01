package dev.ward.analysis.domain.node;

import dev.ward.analysis.domain.ir.ControlFlowBuilder;
import dev.ward.analysis.domain.ir.FlowEdgeKind;
import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.List;

/** Lowers a labelled TypeScript or JavaScript statement. */
final class NodeLabels {
  private static final String ITERATION = "iterationStatement";
  private static final int INNER_INDEX = 2;

  private final ControlFlowBuilder flow;
  private final NodeStatements statements;

  NodeLabels(final ControlFlowBuilder flow, final NodeStatements statements) {
    this.flow = flow;
    this.statements = statements;
  }

  boolean labelled(final SyntaxNode part) {
    final List<SyntaxNode> parts = NodeFlowSyntax.parts(part);
    final String name = NodeFlowSyntax.text(parts.get(0));
    final SyntaxNode inner = parts.get(INNER_INDEX);
    if (ITERATION.equals(NodeFlowSyntax.parts(inner).get(0).kind())) {
      statements.statement(inner, name);
      return true;
    }
    final int after = flow.newBlock();
    flow.jumps().pushLabel(name, after);
    statements.statement(inner, null);
    flow.jumps().popFrame();
    flow.edge(flow.current(), after, FlowEdgeKind.NORMAL);
    flow.moveTo(after);
    return true;
  }
}
