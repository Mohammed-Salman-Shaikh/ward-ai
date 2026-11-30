package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.ArrayList;
import java.util.List;

/** The chain of a visit, its ancestors from the root down followed by the node itself. */
final class VisitChains {
  private VisitChains() {}

  /** Returns the ancestors of the visit followed by its node. */
  static List<SyntaxNode> chain(final SyntaxWalk.Visit visit) {
    final List<SyntaxNode> chain = new ArrayList<>(visit.ancestors());
    chain.add(visit.node());
    return chain;
  }

  /** Returns the index of the nearest node of {@code kind} in the chain, or -1. */
  static int indexOf(final List<SyntaxNode> chain, final String kind) {
    for (int i = chain.size() - 1; i >= 0; i--) {
      if (kind.equals(chain.get(i).kind())) {
        return i;
      }
    }
    return -1;
  }

  /** Returns the last child of {@code parent}. */
  static SyntaxNode lastChild(final SyntaxNode parent) {
    return parent.children().get(parent.children().size() - 1);
  }
}
