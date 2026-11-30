package dev.ward.analysis.domain.swift;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.ArrayList;
import java.util.List;

/** The nodes from the root down to the node a tree walk is reading, last one innermost. */
final class SwiftScanPath {
  private final List<SyntaxNode> nodes = new ArrayList<>();

  void enter(final SyntaxNode node) {
    nodes.add(node);
  }

  void leave() {
    nodes.remove(nodes.size() - 1);
  }

  /** The ancestor {@code up} levels above the node being read; 0 is that node. */
  SyntaxNode ancestor(final int up) {
    final int index = nodes.size() - 1 - up;
    return index >= 0 ? nodes.get(index) : nodes.get(0);
  }

  /** Whether the ancestor {@code up} levels above the node being read is of {@code kind}. */
  boolean isKind(final int up, final String kind) {
    return nodes.size() > up && kind.equals(nodes.get(nodes.size() - 1 - up).kind());
  }
}
