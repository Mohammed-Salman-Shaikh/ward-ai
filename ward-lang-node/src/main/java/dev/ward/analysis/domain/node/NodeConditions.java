package dev.ward.analysis.domain.node;

import dev.ward.analysis.domain.ir.ControlFlowBuilder;
import java.util.Set;

/**
 * What a body learns from its conditions.
 *
 * @param guards the checks that prove a value safe
 * @param nullChecks the checks that prove a value present or absent
 */
record NodeConditions(NodeGuards guards, NodeNullChecks nullChecks) {
  /** The conditions of a body that records into {@code flow}. */
  static NodeConditions of(
      final ControlFlowBuilder flow,
      final NodeAccesses accesses,
      final Set<String> tables
  ) {
    final NodeNullChecks nullChecks = new NodeNullChecks(flow);
    return new NodeConditions(new NodeGuards(flow, accesses, tables, nullChecks), nullChecks);
  }
}
