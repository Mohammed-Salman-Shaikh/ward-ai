package dev.ward.analysis.domain.node;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.function.Predicate;

/**
 * The flow-site finders of one body, which share the body's declared types.
 *
 * @param flow finds the sites of a statement
 * @param parameters finds the decorated parameters of a function
 */
record NodeSiteFinders(NodeFlowSites flow, NodeParameterSites parameters) {
  /** The finders of a body in a file with the given imports. */
  static NodeSiteFinders of(final NodeImports imports, final Predicate<SyntaxNode> skipped) {
    final NodeTypes types = new NodeTypes(imports);
    return new NodeSiteFinders(new NodeFlowSites(types, skipped), new NodeParameterSites(types));
  }
}
