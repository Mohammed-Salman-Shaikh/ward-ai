package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.List;

/** Where a call stands among the statements around it. */
final class CallPlacement {
  private static final String STATEMENT = "statement";
  private static final String RESOURCE = "resource";
  private static final String BLOCK_STATEMENT = "blockStatement";
  private static final String SWITCH_OUTCOME = "switchRuleOutcome";
  private static final String SWITCH_RULE = "switchLabeledRule";
  private static final String SWITCH_EXPRESSION = "switchExpression";
  private static final String RETURN = "'return'";
  private static final String SEMICOLON = "';'";
  private static final int STATEMENT_PARTS = 2;

  private CallPlacement() {}

  static boolean isStatement(final SyntaxNode call, final SyntaxWalk.Visit visit) {
    final List<SyntaxNode> up = visit.ancestors();
    if (up.isEmpty()) {
      return false;
    }
    final SyntaxNode parent = up.get(up.size() - 1);
    final List<SyntaxNode> parts = parent.children();
    return STATEMENT.equals(parent.kind())
        && parts.size() == STATEMENT_PARTS
        && parts.get(0).span().equals(call.span())
        && SEMICOLON.equals(parts.get(1).kind())
        && !yieldsSwitchValue(up);
  }

  /** Tells whether the statement is the value of a switch expression's {@code case X -> value;}. */
  private static boolean yieldsSwitchValue(final List<SyntaxNode> up) {
    int at = up.size() - 2;
    while (at >= 0 && BLOCK_STATEMENT.equals(up.get(at).kind())) {
      at--;
    }
    return at >= 2
        && SWITCH_OUTCOME.equals(up.get(at).kind())
        && SWITCH_RULE.equals(up.get(at - 1).kind())
        && SWITCH_EXPRESSION.equals(up.get(at - 2).kind());
  }

  static boolean outsideResource(final SyntaxWalk.Visit visit) {
    final List<SyntaxNode> up = visit.ancestors();
    final boolean inResource = up.stream().anyMatch(node -> RESOURCE.equals(node.kind()));
    final boolean returned =
        !up.isEmpty()
            && STATEMENT.equals(up.get(up.size() - 1).kind())
            && up.get(up.size() - 1).children().stream()
                .anyMatch(child -> RETURN.equals(child.kind()));
    return !inResource && !returned;
  }
}
