package dev.ward.analysis.frontend.antlr.rust;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;
import org.antlr.v4.runtime.BufferedTokenStream;
import org.antlr.v4.runtime.TokenStream;
import org.antlr.v4.runtime.atn.ATN;
import org.antlr.v4.runtime.atn.DecisionState;

/**
 * Decides some decisions of the Rust grammar by scanning balanced tokens, where the adaptive
 * prediction of ANTLR reads on to the end of the statement, of the block or of the file, and falls
 * back to its full-context prediction (#919). Whether a statement ends at a {@code ;} or is the
 * expression that ends the block, whether a block-like expression ends its statement, whether an
 * arm is the last of its {@code match}, and whether {@code .name(} is a method call are all
 * ambiguous to the grammar until the end of the construct, so the adaptive prediction reads every
 * statement twice and every nested block once more for each block around it. {@link
 * RustDecisions}, {@link RustBranchDecisions} and {@link RustTypeDecisions} hold the answers; every
 * other decision, and every shape a quick scan does not settle, is left to the adaptive prediction.
 */
final class RustQuickPrediction {
  private static final Logger LOG = Logger.getLogger(RustQuickPrediction.class.getName());

  /** Reads the quick decision of a decision state, from what its alternatives start with. */
  private static final Map<Integer, Reader> READERS =
      Map.of(
          RustParser.RULE_statements,
          (state, calls) -> RustDecisions.statementOrTail(calls),
          RustParser.RULE_statement,
          (state, calls) -> RustDecisions.statementKind(calls),
          RustParser.RULE_expressionStatement,
          (state, calls) -> RustDecisions.expressionStatementKind(calls),
          RustParser.RULE_expression,
          RustDecisions::expressionDecision,
          RustParser.RULE_matchArms,
          (state, calls) -> RustBranchDecisions.matchArmContinues(state),
          RustParser.RULE_matchArmExpression,
          (state, calls) -> RustBranchDecisions.matchArmBody(calls),
          RustParser.RULE_ifExpression,
          (state, calls) -> RustBranchDecisions.elseBranch(state),
          RustParser.RULE_typePathSegment,
          (state, calls) -> RustTypeDecisions.genericArguments(calls),
          RustParser.RULE_typeNoBounds,
          (state, calls) -> RustTypeDecisions.pathWithoutBounds(calls),
          RustParser.RULE_type_,
          (state, calls) -> RustTypeDecisions.pathType(calls)
      );

  /** The number of kinds of decision this class answers. */
  private static final int KINDS = 11;

  private final Map<Integer, RustDecisions.Decision> decisions;

  /**
   * Reads the decisions from the ATN of the Rust parser, so a change to the grammar cannot shift
   * them.
   *
   * @param atn the ATN of the Rust parser
   */
  RustQuickPrediction(final ATN atn) {
    final Map<Integer, RustDecisions.Decision> found = new HashMap<>();
    for (final DecisionState state : atn.decisionToState) {
      decisionOf(state).ifPresent(decision -> found.put(state.decision, decision));
    }
    this.decisions = Map.copyOf(found);
    LOG.fine(() -> "quick Rust decisions: " + decisions.size());
  }

  /** Tells whether every kind of decision this class answers was found in the ATN. */
  boolean complete() {
    return decisions.values().stream().map(Object::getClass).distinct().count() == KINDS;
  }

  /**
   * Answers a decision when a scan of the next tokens settles it.
   *
   * @param decision the decision number
   * @param input the tokens, positioned at the decision
   * @return the alternative, or {@link RustDecisions#UNDECIDED}
   */
  int predict(final int decision, final TokenStream input) {
    final RustDecisions.Decision quick = decisions.get(decision);
    if (quick == null || !(input instanceof BufferedTokenStream buffered)) {
      return RustDecisions.UNDECIDED;
    }
    return quick.predict(new RustTokenCursor(buffered));
  }

  private static Optional<RustDecisions.Decision> decisionOf(final DecisionState state) {
    final Reader reader = READERS.get(state.ruleIndex);
    return reader == null
        ? Optional.empty()
        : reader.read(state, RustAtnShapes.alternatives(state, RustAtnShapes::firstCall));
  }

  /** Reads the quick decision of a decision state of one rule. */
  @FunctionalInterface
  private interface Reader {
    /**
     * Reads the decision.
     *
     * @param state the decision state
     * @param calls the rule that each alternative calls first, or {@link RustAtnShapes#NONE}
     * @return the quick decision, or empty when the state is not one this class answers
     */
    Optional<RustDecisions.Decision> read(DecisionState state, List<Integer> calls);
  }
}
