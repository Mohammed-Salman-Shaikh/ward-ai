package dev.ward.analysis.frontend.antlr.rust;

import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import org.antlr.v4.runtime.atn.ATNState;
import org.antlr.v4.runtime.atn.AtomTransition;
import org.antlr.v4.runtime.atn.DecisionState;
import org.antlr.v4.runtime.atn.RuleTransition;
import org.antlr.v4.runtime.atn.Transition;

/**
 * Reads what the alternatives of a decision of the Rust ATN start with, so that {@link
 * RustQuickPrediction} finds its decisions by their shape and not by their numbers.
 */
final class RustAtnShapes {
  /** An alternative that starts with no rule call or no single token. */
  static final int NONE = -1;

  /** The alternatives of a two-way decision are 1 and 2. */
  static final int TWO_WAY = 2;

  /** The sum of the two alternatives of a two-way decision, which gives one from the other. */
  static final int TWO_WAY_SUM = TWO_WAY + 1;

  private RustAtnShapes() {}

  /**
   * Returns what each alternative of a decision starts with, in the order of the alternatives.
   *
   * @param state the decision state
   * @param reading what to read from the first state of an alternative
   * @return one value per alternative
   */
  static List<Integer> alternatives(
      final DecisionState state,
      final Function<ATNState,
      Integer> reading
  ) {
    return Arrays.stream(state.getTransitions())
        .map(transition -> reading.apply(transition.target))
        .toList();
  }

  /**
   * Returns the rule that {@code start} calls before it reads a token or makes a choice.
   *
   * @param start the first state of an alternative
   * @return the rule index, or {@link #NONE}
   */
  static int firstCall(final ATNState start) {
    final Transition first = firstNonEpsilon(start);
    return first instanceof RuleTransition call ? call.ruleIndex : NONE;
  }

  /**
   * Returns the token that {@code start} reads first, when it reads one token.
   *
   * @param start the first state of an alternative
   * @return the token type, or {@link #NONE}
   */
  static int firstToken(final ATNState start) {
    final Transition first = firstNonEpsilon(start);
    return first instanceof AtomTransition atom ? atom.label : NONE;
  }

  /**
   * Returns the rule called right after a {@code .} that {@code start} reads first.
   *
   * @param start the first state of an alternative
   * @return the rule index, or {@link #NONE}
   */
  static int callAfterDot(final ATNState start) {
    final Transition first = firstNonEpsilon(start);
    final boolean dot = first instanceof AtomTransition atom && atom.label == RustParser.DOT;
    return dot ? firstCall(first.target) : NONE;
  }

  /**
   * Follows the single epsilon transitions from {@code start} and returns the first rule call or
   * token, or {@code null} at a choice.
   */
  private static Transition firstNonEpsilon(final ATNState start) {
    ATNState state = start;
    while (state.getNumberOfTransitions() == 1) {
      final Transition only = state.transition(0);
      if (only instanceof RuleTransition || !only.isEpsilon()) {
        return only;
      }
      state = only.target;
    }
    return null;
  }
}
