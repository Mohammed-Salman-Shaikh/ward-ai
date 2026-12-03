package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.List;
import java.util.Set;

/** Tells whether the statement after a change leaves the loop that the change sits in. */
final class LoopExits {
  private static final Set<String> SEQUENCES = Set.of("block", "simple_stmts");
  private static final Set<String> STATEMENTS = Set.of("stmt", "simple_stmt");
  private static final Set<String> LOOPS = Set.of("for_stmt", "while_stmt");
  private static final Set<String> LEAVES_FUNCTION = Set.of("return", "raise");
  private static final String BREAK = "break";

  private LoopExits() {}

  /**
   * True when, after {@code node}, the next statement at the first level that has one is a {@code
   * break} of the loop whose body starts the path, a {@code return} or a {@code raise}. A {@code
   * break} does not count while the position is inside an inner loop, which it would end instead.
   *
   * @param path the nodes from the loop body down to the parent of {@code node}
   * @param node the node that changes the collection
   */
  static boolean follows(final List<SyntaxNode> path, final SyntaxNode node) {
    long innerLoops = path.stream().filter(step -> LOOPS.contains(step.kind())).count();
    SyntaxNode current = node;
    for (int index = path.size() - 1; index >= 0; index--) {
      final SyntaxNode parent = path.get(index);
      if (LOOPS.contains(current.kind())) {
        innerLoops--;
      }
      final SyntaxNode next = SEQUENCES.contains(parent.kind()) ? after(parent, current) : null;
      if (next != null) {
        return exits(next, innerLoops > 0);
      }
      current = parent;
    }
    return false;
  }

  /** The statement that follows {@code child} in {@code sequence}, or null when it is last. */
  private static SyntaxNode after(final SyntaxNode sequence, final SyntaxNode child) {
    final List<SyntaxNode> statements =
        sequence.children().stream().filter(node -> STATEMENTS.contains(node.kind())).toList();
    final int index = statements.indexOf(child);
    return index >= 0 && index + 1 < statements.size() ? statements.get(index + 1) : null;
  }

  private static boolean exits(final SyntaxNode statement, final boolean innerLoop) {
    final String first = SyntaxWalk.firstLeaf(statement).map(SyntaxWalk::text).orElse("");
    return LEAVES_FUNCTION.contains(first) || (BREAK.equals(first) && !innerLoop);
  }
}
